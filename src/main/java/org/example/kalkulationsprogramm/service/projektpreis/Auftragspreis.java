package org.example.kalkulationsprogramm.service.projektpreis;

import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.service.dokumentbetrag.DokumentBetrag;
import org.example.kalkulationsprogramm.service.rechnung.GestellteRechnungen;

/**
 * Regeln für den Auftragspreis eines Projekts (rein, ohne Spring). Der Service lädt die Dokumente
 * und summiert die Rechnungen, hier wird entschieden, welcher Betrag gilt.
 *
 * <ol>
 * <li><b>Endabrechnung vorhanden</b> ({@link #hatEndabrechnung}, oder das Projekt wurde von Hand
 * beendet): Auftragspreis = Summe aller Rechnungen – höher oder niedriger als Angebot/AB.</li>
 * <li><b>Noch keine Endabrechnung</b> (nur Abschlags-/Teilrechnungen oder gar keine): der höhere
 * Betrag aus {@link #vorgangsPreis} und Rechnungssumme.</li>
 * <li><b>Kein Angebot, keine AB</b> (z. B. Reparatur mit direkter Rechnung): Rechnungssumme.</li>
 * </ol>
 */
public final class Auftragspreis {

    /** Rechnungstypen, die zur Rechnungssumme des Auftragspreises zählen (ohne Gutschrift und Storno). */
    private static final Set<AusgangsGeschaeftsDokumentTyp> RECHNUNGEN = Set.of(
            AusgangsGeschaeftsDokumentTyp.RECHNUNG, AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG,
            AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG);

    /** Rechnungstypen, die einen Vorgang abschließen: danach kommt keine Rechnung mehr. */
    private static final Set<AusgangsGeschaeftsDokumentTyp> ABSCHLIESSEND = Set.of(
            AusgangsGeschaeftsDokumentTyp.RECHNUNG, AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG);

    /** Schutz gegen Kreise in der Vorgänger-Kette. */
    private static final int MAX_KETTENTIEFE = 50;

    private Auftragspreis() {
    }

    /**
     * Preis aus Angebot, Nachtragsangebot und Auftragsbestätigung (aktive Dokumente, ohne Stornierte).
     *
     * <p>Je Vorgang zählt das <strong>Childobjekt</strong>: Eine AB ersetzt ihr Angebot. Parallele
     * Vorgänge (Angebot plus jedes Nachtragsangebot) werden aufsummiert. Fehlt einem Dokument der
     * gespeicherte Betrag, zählt der Betrag aus seinen eigenen Positionen ({@link DokumentBetrag}),
     * nicht 0.</p>
     */
    public static BigDecimal vorgangsPreis(List<AusgangsGeschaeftsDokument> aktive) {
        return vorgangsDokumente(aktive).stream().map(Auftragspreis::betrag).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Die Dokumente, aus denen {@link #vorgangsPreis} besteht: alle ABs und die Angebote ohne AB. */
    static List<AusgangsGeschaeftsDokument> vorgangsDokumente(List<AusgangsGeschaeftsDokument> aktive) {
        Set<Object> ersetzteBasis = new HashSet<>();
        for (AusgangsGeschaeftsDokument d : aktive) {
            if (istAuftragsbestaetigung(d) && d.getVorgaenger() != null) {
                ersetzteBasis.add(schluessel(d.getVorgaenger()));
            }
        }
        return aktive.stream()
                .filter(d -> istAuftragsbestaetigung(d) || istBasis(d) && !ersetzteBasis.contains(schluessel(d)))
                .toList();
    }

    /** Zählt das Dokument zur Rechnungssumme (ohne Gutschrift und Storno)? */
    static boolean istRechnung(AusgangsGeschaeftsDokument dokument) {
        return RECHNUNGEN.contains(dokument.getTyp());
    }

    /**
     * Ist das Projekt endabgerechnet? Mit Vorgängen (Angebot, Nachtragsangebot oder AB ohne Angebot)
     * nur, wenn <b>jeder</b> Vorgang über die Vorgänger-Kette eine gestellte, nicht stornierte Rechnung
     * oder Schlussrechnung hat. Eine solche Rechnung ohne Vorgänger zählt dann nur in die
     * Rechnungssumme, beendet aber keinen Vorgang. Ohne jeden Vorgang (z. B. Reparatur mit direkter
     * Rechnung) reicht eine gestellte Rechnung. Entwürfe zählen nicht
     * ({@link GestellteRechnungen#istGestellt}), sie können sich noch ändern.
     */
    public static boolean hatEndabrechnung(List<AusgangsGeschaeftsDokument> aktive) {
        Set<Object> vorgaenge = new HashSet<>();
        Set<Object> abgerechnet = new HashSet<>();
        boolean abschlussRechnung = false;
        for (AusgangsGeschaeftsDokument d : aktive) {
            if (istBasis(d) || istAuftragsbestaetigung(d)) {
                AusgangsGeschaeftsDokument wurzel = wurzel(d);
                vorgaenge.add(schluessel(wurzel != null ? wurzel : d));
            } else if (istAbschliessendeRechnung(d)) {
                abschlussRechnung = true;
                AusgangsGeschaeftsDokument wurzel = wurzel(d);
                if (wurzel != null) {
                    abgerechnet.add(schluessel(wurzel));
                }
            }
        }
        return vorgaenge.isEmpty() ? abschlussRechnung : abgerechnet.containsAll(vorgaenge);
    }

    /**
     * Wählt den Auftragspreis nach den drei Regeln der Klasse.
     *
     * @param endabrechnung {@link #hatEndabrechnung} oder von Hand beendet
     */
    public static BigDecimal waehle(BigDecimal vorgangsPreis, BigDecimal summeRechnungen, boolean endabrechnung) {
        if (endabrechnung || vorgangsPreis.signum() <= 0) {
            return summeRechnungen;
        }
        return vorgangsPreis.max(summeRechnungen);
    }

    private static boolean istBasis(AusgangsGeschaeftsDokument d) {
        return d.getTyp() == AusgangsGeschaeftsDokumentTyp.ANGEBOT
                || d.getTyp() == AusgangsGeschaeftsDokumentTyp.NACHTRAGSANGEBOT;
    }

    private static boolean istAuftragsbestaetigung(AusgangsGeschaeftsDokument d) {
        return d.getTyp() == AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG;
    }

    private static boolean istAbschliessendeRechnung(AusgangsGeschaeftsDokument d) {
        return ABSCHLIESSEND.contains(d.getTyp()) && !d.isStorniert() && GestellteRechnungen.istGestellt(d);
    }

    /**
     * Vorgang eines Dokuments: das erste Angebot/Nachtragsangebot in der Vorgänger-Kette (das
     * Dokument selbst eingeschlossen), sonst die oberste AB; ohne beides {@code null}.
     */
    private static AusgangsGeschaeftsDokument wurzel(AusgangsGeschaeftsDokument dokument) {
        AusgangsGeschaeftsDokument oberste = null;
        Set<Object> gesehen = new HashSet<>();
        AusgangsGeschaeftsDokument d = dokument;
        for (int i = 0; d != null && i < MAX_KETTENTIEFE && gesehen.add(schluessel(d)); i++) {
            if (istBasis(d)) {
                return d;
            }
            if (istAuftragsbestaetigung(d)) {
                oberste = d;
            }
            d = d.getVorgaenger();
        }
        return oberste;
    }

    /** ID, sonst das Objekt selbst – Hibernate-Proxys des Vorgängers sind andere Objekte als die Listeneinträge. */
    private static Object schluessel(AusgangsGeschaeftsDokument d) {
        return d.getId() != null ? d.getId() : d;
    }

    private static BigDecimal betrag(AusgangsGeschaeftsDokument d) {
        BigDecimal brutto = DokumentBetrag.brutto(d);
        return brutto != null ? brutto : BigDecimal.ZERO;
    }
}
