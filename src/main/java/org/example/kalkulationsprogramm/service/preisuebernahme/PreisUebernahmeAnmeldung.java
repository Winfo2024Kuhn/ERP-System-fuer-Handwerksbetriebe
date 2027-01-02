package org.example.kalkulationsprogramm.service.preisuebernahme;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.PreisQuelle;
import org.example.kalkulationsprogramm.dto.Zugferd.ZugferdArtikelPosition;
import org.example.kalkulationsprogramm.service.PreisUebernahmeEvent;
import org.example.kalkulationsprogramm.service.PreisUebernahmeService;
import org.example.kalkulationsprogramm.service.dokumentanalyse.KiAntwortFelder;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.Hibernate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Meldet die Preise eines ausgelesenen Belegs (KI oder E-Rechnung) zur Übernahme nach dem Commit an. */
@Slf4j
@Component
@RequiredArgsConstructor
public class PreisUebernahmeAnmeldung {

    private final ObjectMapper objectMapper;
    private final ApplicationEventPublisher eventPublisher;

    /**
     * Preise aus der KI-Auswertung vormerken. Erst beim Speichern liegen
     * Artikelpositionen und Lieferant gleichzeitig vor. Geschrieben
     * werden sie nach dem Commit der laufenden Transaktion.
     *
     * <p>Hat ein Mensch die Angaben des Belegs geprüft, zählen seine Art, sein Datum und seine Nummer: Ein falsch
     * gelesenes Datum würde den Preis sonst verwerfen oder falsch einsortieren.
     */
    public void meldeAusKiErgebnis(LieferantDokument dokument, LieferantGeschaeftsdokument geschaeftsdaten) {
        if (geschaeftsdaten != null && geschaeftsdaten.getAiRawJson() != null) {
            LieferantGeschaeftsdokument vorhandene = dokument.getGeschaeftsdaten();
            boolean geprueft = vorhandene != null && vorhandene.istVonHandGeprueft();
            LieferantGeschaeftsdokument kopf = geprueft ? vorhandene : geschaeftsdaten;
            try {
                verarbeiteArtikelPositionen(
                        objectMapper.readTree(geschaeftsdaten.getAiRawJson()),
                        dokument.getLieferant(),
                        geprueft ? dokument.getTyp() : geschaeftsdaten.getDetectedTyp(),
                        kopf.getDokumentDatum(),
                        kopf.getDokumentNummer());
            } catch (Exception e) {
                log.warn("Preisuebernahme aus KI-Analyse fehlgeschlagen für Dokument {}: {}",
                        dokument.getId(), e.getClass().getSimpleName());
            }
        }
    }

    /**
     * Uebergibt die von der KI ausgelesenen Artikelpositionen an die
     * Preisuebernahme.
     *
     * <p>Dieser Weg lag lange brach: Der Aufruf war auskommentiert mit dem
     * Vermerk, ohne Lieferant und DB gehe das hier nicht. Der Lieferant haengt
     * aber am Dokument und steht beim Speichern bereit - gescannte
     * Rechnungen haben deshalb nie einen Preis aktualisiert.
     */
    void verarbeiteArtikelPositionen(JsonNode json, Lieferanten lieferant, LieferantDokumentTyp typ,
            LocalDate dokumentDatum, String belegnummer) {
        if (lieferant == null || json == null || !json.has("artikelPositionen")) {
            return;
        }
        PreisQuelle quelle = PreisQuellen.fuer(typ);
        if (quelle == null) {
            return;
        }
        JsonNode positionen = json.get("artikelPositionen");
        if (positionen == null || !positionen.isArray()) {
            return;
        }

        List<PreisUebernahmeService.Position> ausgelesen = new ArrayList<>();
        for (JsonNode pos : positionen) {
            ausgelesen.add(new PreisUebernahmeService.Position(
                    KiAntwortFelder.textOderNull(pos, "externeArtikelnummer"),
                    betragOderNull(pos),
                    KiAntwortFelder.textOderNull(pos, "preiseinheit"),
                    KiAntwortFelder.textOderNull(pos, "mengeneinheit")));
        }

        meldePreisuebernahmeAn(lieferant, quelle, dokumentDatum, belegnummer, ausgelesen);
    }

    /**
     * Uebergibt Artikelpositionen aus strukturierten Rechnungsdaten (ZUGFeRD-PDF
     * oder XRechnung-XML) an die Preisuebernahme.
     */
    public void verarbeiteStrukturiertePositionen(
            List<ZugferdArtikelPosition> positionen,
            Lieferanten lieferant, LieferantDokumentTyp typ, LocalDate dokumentDatum, String belegnummer) {
        if (lieferant == null || positionen == null || positionen.isEmpty()) {
            return;
        }
        PreisQuelle quelle = PreisQuellen.fuer(typ);
        if (quelle == null) {
            return;
        }

        List<PreisUebernahmeService.Position> ausgelesen = positionen.stream()
                .map(pos -> new PreisUebernahmeService.Position(
                        pos.getExterneArtikelnummer(),
                        pos.getEinzelpreis(),
                        pos.getPreiseinheit(),
                        pos.getMengeneinheit()))
                .toList();

        meldePreisuebernahmeAn(lieferant, quelle, dokumentDatum, belegnummer, ausgelesen);
    }

    /**
     * Meldet die Preisuebernahme an - ausgefuehrt wird sie erst, wenn die Analyse
     * committet ist.
     *
     * <p>Frueher rief die Analyse den {@code PreisUebernahmeService} direkt auf,
     * der dafuer mit {@code REQUIRES_NEW} eine zweite Transaktion mitten in der
     * laufenden Analyse oeffnete. Rollte die Analyse anschliessend zurueck, blieb
     * ein Preisstand fuer einen Beleg stehen, den es in der Datenbank nie gab. Das
     * Event greift erst nach dem Commit, also nur fuer Belege, die tatsaechlich
     * gespeichert sind - und die zweite Verbindung wird erst gebraucht, wenn die
     * Analyse mit ihrer Arbeit fertig ist.
     *
     * <p><b>Zugestellt wird nur mit laufender Transaktion.</b> Ohne sie verwirft
     * Spring das Event stillschweigend ({@code fallbackExecution} bleibt aus - eine
     * Preisuebernahme ohne den zugehoerigen Beleg waere genau das, was dieser Umbau
     * abstellt). Beide Wege in die Analyse bringen eine mit:
     * {@code DokumentAnalyseService.analysiereDokument} ist transaktional, ebenso
     * {@code DokumentAnalyseService.reanalysiereDokumentById} fuer die Stapelverarbeitung.
     */
    private void meldePreisuebernahmeAn(Lieferanten lieferant, PreisQuelle quelle, LocalDate dokumentDatum,
            String belegnummer, List<PreisUebernahmeService.Position> positionen) {
        // Der Lieferant haengt als Lazy-Proxy am Dokument. Der Empfaenger arbeitet
        // nach dem Commit in einer neuen Transaktion - dort waere der Proxy
        // abgehaengt und der erste Zugriff auf den Namen wuerde abbrechen. Also
        // hier aufloesen, solange die Analyse-Transaktion noch laeuft.
        Hibernate.initialize(lieferant);
        eventPublisher.publishEvent(new PreisUebernahmeEvent(
                lieferant, quelle, alsDatum(dokumentDatum), belegnummer, positionen));
    }

    private Date alsDatum(LocalDate datum) {
        return datum == null ? null : Date.from(datum.atStartOfDay(ZoneId.systemDefault()).toInstant());
    }

    private BigDecimal betragOderNull(JsonNode pos) {
        String roh = KiAntwortFelder.textOderNull(pos, "einzelpreis");
        if (roh == null) {
            return null;
        }
        try {
            return new BigDecimal(roh.replace(',', '.'));
        } catch (NumberFormatException e) {
            log.debug("Einzelpreis aus KI-Antwort nicht lesbar: {}", roh);
            return null;
        }
    }
}
