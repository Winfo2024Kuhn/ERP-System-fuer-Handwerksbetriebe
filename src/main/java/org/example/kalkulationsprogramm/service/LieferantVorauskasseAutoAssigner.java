package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Markiert eingehende Rechnungen von Vorauskasse-Lieferanten automatisch als
 * bezahlt (Haken "bezahlt" plus Hinweis "bereits gezahlt", siehe
 * {@link LieferantGeschaeftsdokument#markiereAutomatischBezahlt}).
 *
 * Bei manchen Lieferanten wird grundsaetzlich im Voraus bezahlt (Vorkasse,
 * Lastschrift, Kreditkarte im Shop). Deren Rechnungen sind beim Eintreffen
 * schon beglichen. Ohne diese Markierung landen sie in den Offenen Posten und
 * koennten versehentlich ein zweites Mal ueberwiesen werden.
 *
 * Aufgerufen wird das bei Rechnungen, die aus einem E-Mail-Anhang
 * ({@code EmailAttachmentProcessingService}) oder aus Belegen und Belegscanner
 * ({@code ScanDokumentAnlage}) entstehen.
 *
 * <p><b>Achtung:</b> Muss in derselben Transaktion laufen, in der die
 * Geschaeftsdaten angelegt werden – mit genau diesem Objekt. Nicht {@code @Async}
 * oder in {@code REQUIRES_NEW} mit neu geladenen Daten aufrufen: Dann gelten sie
 * als gespeichert ({@link LieferantGeschaeftsdokument#istNeuAngelegt()} ist
 * {@code false}), und die Automatik markiert nichts. Beim Hochladen von Hand
 * (am Lieferanten oder an einer Bestellung) entscheidet der Nutzer selbst ueber
 * das Haekchen "bereits gezahlt" - dort greift die Automatik bewusst nicht ein.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LieferantVorauskasseAutoAssigner {

    private final LieferantGeschaeftsdokumentRepository geschaeftsdokumentRepository;

    /**
     * Setzt bei Rechnungen eines Vorauskasse-Lieferanten {@code bezahlt} und
     * {@code bereitsGezahlt}. Wer den Haken spaeter herausnimmt, holt die
     * Rechnung zurueck in die Offenen Posten. Abschalten von "Vorauskasse" am
     * Lieferanten aendert bereits eingegangene Rechnungen nicht.
     * Idempotent: ist das Flag bereits gesetzt oder stammen die Geschaeftsdaten
     * aus der Datenbank (erneuter Lauf), passiert nichts.
     */
    @Transactional
    public void applyIfApplicable(LieferantDokument dokument) {
        if (dokument == null || dokument.getTyp() != LieferantDokumentTyp.RECHNUNG) {
            return;
        }
        Lieferanten lieferant = dokument.getLieferant();
        if (lieferant == null || !Boolean.TRUE.equals(lieferant.getVorauskasse())) {
            return;
        }
        LieferantGeschaeftsdokument gd = dokument.getGeschaeftsdaten();
        // Nur beim erstmaligen Anlegen: ein von Hand entfernter Haken bleibt draussen.
        if (gd == null || !gd.istNeuAngelegt() || Boolean.TRUE.equals(gd.getBereitsGezahlt())) {
            return;
        }

        gd.markiereAutomatischBezahlt(java.time.LocalDate.now());
        // Die Zahlungsart nur ergaenzen, wenn die KI keine konkretere erkannt hat
        // (z. B. SEPA_LASTSCHRIFT) - sonst wuerden wir Wissen ueberschreiben.
        if (gd.getZahlungsart() == null || gd.getZahlungsart().isBlank()) {
            gd.setZahlungsart("VORAUSKASSE");
        }
        geschaeftsdokumentRepository.save(gd);

        log.info("Vorauskasse: Dokument {} von Lieferant {} als bezahlt markiert", dokument.getId(), lieferant.getId());
    }
}
