package org.example.kalkulationsprogramm.service.rechnung;

import java.time.LocalDate;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.springframework.stereotype.Component;

/**
 * Die eine Definition „gestellte Rechnung“ für Rechnungsübersicht und Erfolgsanalyse: ein
 * Ausgangsdokument vom Typ Rechnung, Teil-, Abschlags-, Schlussrechnung, Gutschrift oder Storno, das
 * gebucht, versendet oder storniert ist. Entwürfe, Angebote und Auftragsbestätigungen zählen nie.
 *
 * <p>Beträge stehen so, wie sie gespeichert sind: Gutschriften und Stornos einer Rechnung negativ
 * (das Storno einer Gutschrift positiv), die Schlussrechnung nur mit dem Rest nach Abzug der übrigen
 * Rechnungen. Die Summe aller gestellten Rechnungen ist damit der Umsatz – eine stornierte Rechnung
 * und ihr Storno heben sich auf.
 *
 * <p>Quelle ist allein {@code ausgangs_geschaeftsdokument}, nie die alte Tabelle
 * {@code projekt_geschaeftsdokument} (dort können Rechnungen mit und ohne „RE-“ doppelt stehen).
 */
@Component
public class GestellteRechnungen {

    /** Ausgangsdokument-Typen, die Rechnungen sind. */
    public static final Set<AusgangsGeschaeftsDokumentTyp> TYPEN = Collections.unmodifiableSet(EnumSet.of(
            AusgangsGeschaeftsDokumentTyp.RECHNUNG, AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG,
            AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG,
            AusgangsGeschaeftsDokumentTyp.GUTSCHRIFT, AusgangsGeschaeftsDokumentTyp.STORNO));

    private final AusgangsGeschaeftsDokumentRepository repository;

    public GestellteRechnungen(AusgangsGeschaeftsDokumentRepository repository) {
        this.repository = repository;
    }

    /**
     * Gestellte Rechnungen mit Rechnungsdatum im Zeitraum, neueste zuerst. Gefiltert wird in der
     * Datenbank; Projekt, Kunde und Anfrage sind mitgeladen.
     *
     * @param von erster Tag (einschließlich), {@code null} = ohne Untergrenze
     * @param bis letzter Tag (einschließlich), {@code null} = ohne Obergrenze
     */
    public List<AusgangsGeschaeftsDokument> imZeitraum(LocalDate von, LocalDate bis) {
        return repository.findGestellteRechnungen(TYPEN, von, bis).stream()
                .filter(GestellteRechnungen::istGestellt)
                .toList();
    }

    /** Ist das Dokument eine gestellte Rechnung (Typ passt und gebucht, versendet oder storniert)? */
    public static boolean istGestellt(AusgangsGeschaeftsDokument dokument) {
        return dokument != null && TYPEN.contains(dokument.getTyp())
                && (dokument.isGebucht() || dokument.getVersandDatum() != null || dokument.isStorniert());
    }

    /** Projekt der Rechnung: direkt am Dokument, sonst über die Anfrage; ohne beides {@code null}. */
    public static Projekt projektVon(AusgangsGeschaeftsDokument dokument) {
        if (dokument.getProjekt() != null) {
            return dokument.getProjekt();
        }
        return dokument.getAnfrage() == null ? null : dokument.getAnfrage().getProjekt();
    }
}
