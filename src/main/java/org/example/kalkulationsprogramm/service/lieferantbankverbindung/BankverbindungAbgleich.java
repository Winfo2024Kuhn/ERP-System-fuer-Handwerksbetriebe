package org.example.kalkulationsprogramm.service.lieferantbankverbindung;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.GelesenesBankkonto;
import org.example.kalkulationsprogramm.domain.LieferantBankverbindung;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.LieferantBankverbindungRepository;
import org.example.kalkulationsprogramm.util.IbanPruefung;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Gleicht die IBAN einer eingelesenen Eingangsrechnung (ZUGFeRD, XRechnung, KI) mit den Bankverbindungen
 * ihres Lieferanten ab (Issue #546). Läuft in der Transaktion des Aufrufers, nachdem Lieferant und Belegtyp
 * feststehen; der Aufrufer speichert die Geschäftsdaten danach. Direkt ruft ihn nur Analyse/Neu-Auslesen auf. Wer
 * einen neuen Beleg anlegt (E-Mail-Anhang, Hochladen von Hand, Scan), meldet ihn über
 * {@link BankverbindungNachBelegSpeichern} an.
 *
 * <ul>
 * <li>ungültige IBAN (Prüfziffer) oder die eigene IBAN aus den Firmendaten → nichts;</li>
 * <li>bekannt → {@code zuletztGesehenAm = heute}, die Rechnung verweist auf die Verbindung;</li>
 * <li>neu → unbestätigt angelegt (nie still übernommen – Betrugsschutz), die Rechnung verweist darauf;</li>
 * <li>keine IBAN, Gutschrift oder kein Lieferant → nichts.</li>
 * </ul>
 * Vorher fällt ein Verweis auf die Verbindung eines anderen Lieferanten weg.
 * IBANs und Namen nie ins Log, nur Fehlerart und Dokument-ID.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BankverbindungAbgleich {

    private final LieferantBankverbindungRepository repository;
    private final FirmeninformationRepository firmeninformationRepository;
    private final Clock clock;

    public void gleicheAb(LieferantGeschaeftsdokument gd, LieferantDokument dokument, GelesenesBankkonto gelesen) {
        if (gd != null) {
            gd.entferneFremdeBankverbindung();
        }
        if (gelesen == null || dokument == null || dokument.getLieferant() == null
                || dokument.getTyp() == LieferantDokumentTyp.GUTSCHRIFT) {
            return;
        }
        String iban = IbanPruefung.gueltigOderNull(gelesen.iban());
        if (iban == null) {
            log.debug("Ungültige IBAN auf Dokument {} ignoriert", dokument.getId());
            return;
        }
        if (iban.equals(eigeneIban())) {
            return;
        }
        Long lieferantId = dokument.getLieferant().getId();
        LocalDate heute = LocalDate.now(clock);
        LieferantBankverbindung bekannt = repository.findByLieferantIdAndIban(lieferantId, iban).orElse(null);
        if (bekannt != null) {
            bekannt.setZuletztGesehenAm(heute);
            gd.setBankverbindung(bekannt);
            return;
        }
        if (repository.countByLieferantId(lieferantId) >= LieferantBankverbindungService.MAX_JE_LIEFERANT) {
            log.warn("Neue Bankverbindung auf Dokument {} nicht angelegt: Obergrenze erreicht", dokument.getId());
            return;
        }
        repository.legeUnbestaetigtAn(lieferantId, iban, LieferantBankverbindungEingabe.bicOderNull(gelesen.bic()),
                kontoinhaber(gelesen.kontoinhaber()), gelesen.quelle().name(), heute, LocalDateTime.now(clock));
        repository.findByLieferantIdAndIban(lieferantId, iban).ifPresent(gd::setBankverbindung);
        log.info("Neue, unbestätigte Bankverbindung aus Dokument {} angelegt", dokument.getId());
    }

    private String eigeneIban() {
        return firmeninformationRepository.findFirmeninformation().map(Firmeninformation::getIban)
                .map(IbanPruefung::normalisiere).orElse(null);
    }

    /** Ohne Steuerzeichen (PostgreSQL lehnt NUL ab) und auf die Spaltenlänge gekürzt. */
    private static String kontoinhaber(String roh) {
        String wert = roh == null ? "" : roh.replaceAll("\\p{Cntrl}", " ").strip();
        if (wert.isEmpty()) {
            return null;
        }
        return wert.length() > LieferantBankverbindungEingabe.MAX_TEXT
                ? wert.substring(0, LieferantBankverbindungEingabe.MAX_TEXT) : wert;
    }
}
