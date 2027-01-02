package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.BankkontoDto;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.service.LieferantVorauskasseAutoAssigner;
import org.example.kalkulationsprogramm.service.lieferantbankverbindung.BankverbindungNachBelegSpeichern;
import org.example.kalkulationsprogramm.service.wareneingang.LieferscheinPositionen;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Legt aus einem Beleg das Lieferanten-Dokument an, so wie der E-Mail-Import es täte. Datei und Vorschau bleiben am
 * Beleg, das Dokument verweist nur darauf ({@code belege/<Dateiname>}). Ob angelegt werden darf, entscheidet
 * {@link BelegKette}. Läuft in der Transaktion des Aufrufers.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ScanDokumentAnlage {

    private final LieferantDokumentRepository dokumente;
    private final LieferantGeschaeftsdokumentRepository geschaeftsdaten;
    private final LieferantVorauskasseAutoAssigner vorauskasse;
    private final BankverbindungNachBelegSpeichern bankverbindung;
    private final LieferscheinPositionen lieferscheinPositionen;
    private final ScanZahlstand zahlstand;

    /**
     * @param ki die KI-Auslesung; darf fehlen, dann zählen nur die Belegfelder
     */
    LieferantDokument legeAn(Beleg beleg, KettenStand stand, LieferantDokumentDto.AnalyzeResponse ki) {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setLieferant(stand.lieferant());
        dokument.setTyp(stand.typ());
        dokument.setOriginalDateiname(beleg.getOriginalDateiname());
        // Die Dateisuche der Lieferanten-Dokumente findet uploads/belege/<gespeicherterName> über diesen Verweis.
        dokument.setGespeicherterDateiname(beleg.getGespeicherterDateiname() != null
                ? "belege/" + beleg.getGespeicherterDateiname() : null);
        dokument.setUploadDatum(LocalDateTime.now());
        dokument.setUploadedBy(beleg.getUploadedBy());
        dokument.setBeleg(beleg);
        dokument = dokumente.save(dokument);

        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setDokument(dokument);
        daten.setDokumentNummer(stand.nummer());
        daten.setDokumentDatum(stand.datum());
        daten.setBetragNetto(stand.netto());
        daten.setBetragBrutto(stand.brutto());
        daten.setMwstSatz(stand.mwstAnteil());
        daten.setZahlungsart(stand.zahlungsart());
        if (ki != null) {
            uebernehmeKiAngaben(daten, ki);
            bankverbindung.meldeAn(dokument, BankkontoDto.alsGelesen(ki.getBankkonto()));
        }
        dokument.setGeschaeftsdaten(daten);
        if (KettenStand.istZahlbar(stand.typ())) {
            // Erst nach dem Skonto: Der gezahlte Betrag und „Betrag bestätigen“ hängen davon ab.
            daten.markiereAutomatischBezahltWenn(zahlstand.istSchonBezahlt(beleg, ki), LocalDate.now());
        }
        daten.setAnalysiertAm(LocalDateTime.now());
        if (stand.geprueft()) {
            daten.alsVonHandGeprueftMarkieren();
        }
        geschaeftsdaten.save(daten);
        lieferscheinPositionen.nachAnlage(beleg, dokument);
        vorauskasse.applyIfApplicable(dokument);
        log.info("Lieferanten-Dokument aus Beleg erzeugt: Beleg {} -> LieferantDokument {} ({})",
                beleg.getId(), dokument.getId(), stand.typ());
        return dokument;
    }

    /** Aus einem Lieferschein oder Angebot wird eine Rechnung: bezahlt nach denselben Regeln wie beim Anlegen. */
    void setzeZahlstand(Beleg beleg, LieferantDokument dokument) {
        LieferantGeschaeftsdokument daten = dokument.getGeschaeftsdaten();
        boolean imVoraus = dokument.getTyp() == LieferantDokumentTyp.RECHNUNG
                && Boolean.TRUE.equals(dokument.getLieferant().getVorauskasse());
        if (daten == null || !imVoraus && !zahlstand.istSchonBezahlt(beleg, zahlstand.gespeicherteKiAuslesung(beleg))) {
            return;
        }
        LocalDate heute = LocalDate.now();
        daten.bezahleVonHand(daten.vorschlagGezahlt(heute),
                daten.getDokumentDatum() != null ? daten.getDokumentDatum() : heute);
        daten.setBereitsGezahlt(true);
        daten.setGezahltBestaetigen(daten.hatSkonto() && !daten.istGutschrift());
    }

    /**
     * Lieferant oder Art hat gewechselt: Das beim Scannen gelesene Bankkonto gehört jetzt zum neuen Lieferanten
     * bzw. zählt wieder, wenn aus der Gutschrift eine Rechnung wurde.
     */
    void gleicheBankkontoErneutAb(Beleg beleg, LieferantDokument dokument) {
        LieferantDokumentDto.AnalyzeResponse ki = zahlstand.gespeicherteKiAuslesung(beleg);
        if (ki != null) {
            bankverbindung.meldeAn(dokument, BankkontoDto.alsGelesen(ki.getBankkonto()));
        }
    }

    private void uebernehmeKiAngaben(LieferantGeschaeftsdokument daten, LieferantDokumentDto.AnalyzeResponse ki) {
        daten.setSkontoTage(ki.getSkontoTage());
        daten.setSkontoProzent(ki.getSkontoProzent());
        daten.setNettoTage(ki.getNettoTage());
        daten.setZahlungsziel(ki.getZahlungsziel());
        daten.setLiefertermin(ki.getLiefertermin());
        daten.setReferenzNummer(KettenStand.nummer(ki.getReferenzNummer()));
        daten.setBestellnummer(KettenStand.nummer(ki.getBestellnummer()));
        if (ki.getAiConfidence() != null) {
            daten.setAiConfidence(ki.getAiConfidence());
        }
        daten.setAiRawJson(kiAntwort(ki));
    }

    /**
     * Die rohe KI-Antwort enthält weitere Referenzen, Kommission und Artikel, die braucht der Abgleich. Fehlt sie,
     * das DTO selbst.
     */
    private String kiAntwort(LieferantDokumentDto.AnalyzeResponse ki) {
        if (ki.getAiRawJson() != null && !ki.getAiRawJson().isBlank()) {
            return ki.getAiRawJson();
        }
        return zahlstand.alsText(ki);
    }
}
