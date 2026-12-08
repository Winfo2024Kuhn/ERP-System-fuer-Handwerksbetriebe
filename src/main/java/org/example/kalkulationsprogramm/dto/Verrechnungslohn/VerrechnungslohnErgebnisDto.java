package org.example.kalkulationsprogramm.dto.Verrechnungslohn;

import lombok.Getter;
import lombok.Setter;
import org.example.kalkulationsprogramm.domain.BwaLeseQuelle;
import org.example.kalkulationsprogramm.dto.bgbescheid.BgSatzHerkunft;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * Ergebnis des Stundensatz-Rechners für ein Jahr (docs/stundensatz-rechner-api.md):
 * Lohn, verkaufbare Stunden, laufende Kosten (aus BWA oder Belegen), Zusatzkosten,
 * Stellschrauben und der Verkaufspreis je Stunde.
 */
@Getter
@Setter
public class VerrechnungslohnErgebnisDto {

    public enum Modus {
        RUECKWIRKEND,
        HOCHRECHNUNG
    }

    public enum LohnQuelle {
        LOHNABRECHNUNG,
        /** Laufendes Jahr: Brutto der vorliegenden Lohnabrechnungen × 12 / Monate mit Abrechnung. */
        LOHNABRECHNUNG_HOCHGERECHNET,
        KALKULATORISCH,
        STUNDENLOHN_HOCHRECHNUNG,
        STAMMSTUNDENLOHN,
        /** Summe der zwölf festen Monatslöhne (Lohnart MONATSLOHN). */
        FESTER_MONATSLOHN,
        /** Summe der zwölf Minijob-Grenzen des Jahres (Lohnart MINIJOB_GRENZE). */
        MINIJOB_GRENZE
    }

    /** Woher die laufenden Kosten kommen (Fachregel 1). */
    public enum GemeinkostenQuelle {
        BWA,
        BELEGE
    }

    /** Herkunft einer Kostenzeile: BWA, Belege oder vom Nutzer überschrieben. */
    public enum ZeilenQuelle {
        BWA,
        /** Abschreibungen aus der Dezember- bzw. Jahres-BWA des Vorjahres (unterm Jahr noch nicht gebucht). */
        BWA_VORJAHR,
        BELEGE,
        EIGEN,
        /** Jahressumme der festen Kosten dieser Kostengruppe (weder BWA-Wert noch eigener Betrag). */
        FESTE_KOSTEN
    }

    /** Was fehlt – das Frontend baut daraus den „Beheben“-Link. */
    public enum LueckenArt {
        ARBEITSZEITEN_FEHLEN,
        LOHNABRECHNUNGEN_FEHLEN,
        LOHNABRECHNUNGEN_UNVOLLSTAENDIG,
        ZEITBUCHUNGEN_FEHLEN,
        /** Geschäftsführer ohne Angabe der produktiven Stunden pro Woche und ohne volles Zeitkonto (Fachregel 11). */
        PRODUKTIVE_STUNDEN_FEHLEN
    }

    /** Woher die internen Stunden einer Person kommen (Fachregel 12). */
    public enum InterneQuelle {
        /** Eigener Anteil aus den Zeitbuchungen (laufendes Jahr ab 20 gebuchten Stunden, rückwirkend immer). */
        ZEITBUCHUNGEN,
        /** Eingestellte interne Quote. */
        STANDARD,
        /** Keine internen Stunden: Geschäftsführer mit Wochenangabe oder „nur Büro“. */
        KEINE
    }

    private int jahr;
    private Modus modus;

    /**
     * BG-Satz, mit dem der BG-Beitrag dieses Jahres gerechnet wurde, samt Herkunft (Bescheid, eigener Satz,
     * Gewerk, keiner) – Regel in {@code BgSatzRegel}.
     */
    private BgSatzHerkunft bgSatz;

    private List<MitarbeiterLohnZeile> lohnzeilen = new ArrayList<>();
    private List<MitarbeiterStundenZeile> stundenzeilen = new ArrayList<>();
    private List<DatenLuecke> datenLuecken = new ArrayList<>();

    private GemeinkostenQuelle gemeinkostenQuelle = GemeinkostenQuelle.BELEGE;
    /** {@code null}, wenn die laufenden Kosten aus Belegen kommen. */
    private BwaStand bwaStand;
    private List<GemeinkostenZeile> gemeinkostenZeilen = new ArrayList<>();
    /**
     * Nur bei Quelle BWA: Die Zeile {@code BWA:ABSCHREIBUNG} hat weder automatisch (auch nicht
     * aus dem Vorjahr) noch als eigenen Betrag mehr als 0 € – der Stundensatz ist dann zu niedrig.
     */
    private boolean abschreibungFehlt;
    /** Summe aus Belegen, nur zur Info – bei Quelle BWA nie addiert. */
    private BigDecimal belegeVergleichSumme = BigDecimal.ZERO;
    private List<Zusatzkosten> zusatzkosten = new ArrayList<>();

    private BigDecimal lohnsummeGesamt = BigDecimal.ZERO;
    private BigDecimal verkaeuflicheStundenGesamt = BigDecimal.ZERO;
    private BigDecimal gemeinkostenGesamt = BigDecimal.ZERO;
    private BigDecimal zusatzkostenGesamt = BigDecimal.ZERO;
    private BigDecimal selbstkostenProStunde = BigDecimal.ZERO;

    private Einstellungen einstellungen = new Einstellungen();
    private List<AbteilungVorschlag> abteilungen = new ArrayList<>();

    private BigDecimal wagnisEuroProStunde = BigDecimal.ZERO;
    private BigDecimal gewinnEuroProStunde = BigDecimal.ZERO;
    private BigDecimal verkaufspreisProStunde = BigDecimal.ZERO;
    /** Fachregel 13: Satz je Arbeitsgang für das Jahr gegen den Vorschlag; leer ohne Verkaufspreis. */
    private List<SatzVergleich> satzVergleich = new ArrayList<>();
    private int anzahlZuNiedrig;

    @Getter
    @Setter
    public static class MitarbeiterLohnZeile {
        private Long mitarbeiterId;
        private String name;
        private boolean istGeschaeftsfuehrer;
        private String beschaeftigungsart;
        private BigDecimal bruttoJahr = BigDecimal.ZERO;
        private BigDecimal agAnteilSv = BigDecimal.ZERO;
        private BigDecimal bgBeitrag = BigDecimal.ZERO;
        private BigDecimal geldwerterVorteilJahr = BigDecimal.ZERO;
        private BigDecimal gesamtkosten = BigDecimal.ZERO;
        private LohnQuelle quelle;
        /** Monate mit Lohnabrechnung, aus denen hochgerechnet wurde; nur bei LOHNABRECHNUNG_HOCHGERECHNET, sonst 0. */
        private int lohnabrechnungenMonate;
        private boolean bruttoIstDefault;
        /**
         * Anzahl der Kalendertage im Jahr, die wegen einer Krankengeld- oder
         * Wiedereingliederungsphase aus den Lohnkosten ausgeklammert wurden
         * (Langzeitkrankmeldung, Task 13).
         */
        private int ausgeklammerteTage;
        /**
         * Anteil der Kalendertage, an denen der Mitarbeiter regulaer im
         * Lohn steht -- (Jahrestage - ausgeklammerteTage) / Jahrestage.
         * 1.0 ohne Langzeitkrankmeldung.
         */
        private BigDecimal anwesenheitsFaktor = BigDecimal.ONE;
    }

    @Getter
    @Setter
    public static class MitarbeiterStundenZeile {
        private Long mitarbeiterId;
        private String name;
        private boolean istGeschaeftsfuehrer;
        private BigDecimal sollstunden = BigDecimal.ZERO;
        private BigDecimal urlaubsstunden = BigDecimal.ZERO;
        private BigDecimal krankheitsstunden = BigDecimal.ZERO;
        private BigDecimal interneStunden = BigDecimal.ZERO;
        private BigDecimal feiertagsstunden = BigDecimal.ZERO;
        private BigDecimal verkaeuflicheStunden = BigDecimal.ZERO;
        private boolean urlaubIstDefault;
        private boolean krankheitIstDefault;
        private boolean interneIstDefault;
        /** true, wenn kein Zeitkonto hinterlegt ist und mit 8 h/Werktag gerechnet wurde. */
        private boolean sollIstDefault;
        /**
         * Anzahl der Kalendertage im Jahr, die wegen einer Krankengeld- oder
         * Wiedereingliederungsphase aus dem Jahressoll ausgeklammert wurden
         * (Langzeitkrankmeldung, Task 13). 0 ohne Langzeitkrankmeldung.
         */
        private int ausgeklammerteTage;
        /** Sollstunden, die wegen ausgeklammerteTage nicht im Jahressoll stecken. */
        private BigDecimal ausgeklammerteStunden = BigDecimal.ZERO;
        /**
         * Person arbeitet nur im Büro (Mitarbeiter-Schalter): verkäuflich immer 0, keine Hinweise
         * zu Zeitbuchungen oder Arbeitszeiten. Soll, Urlaub und Krankheit stehen trotzdem da.
         */
        private boolean keineVerkaufbarenStunden;
        /** Nur beim Geschäftsführer: angegebene produktive Stunden pro Woche, sonst {@code null}. */
        private BigDecimal produktiveStundenProWoche;
        /** {@code true}, wenn die verkaufbaren Stunden aus der Wochenangabe gerechnet wurden (Fachregel 11). */
        private boolean stundenAusWochenangabe;
        /** Fachregel 12: Herkunft der internen Stunden. */
        private InterneQuelle interneQuelle = InterneQuelle.STANDARD;
        /** Interner Anteil in Prozent (0–100, eine Nachkommastelle); bei {@code KEINE} 0. */
        private BigDecimal interneAnteilProzent = BigDecimal.ZERO;
    }

    /** Welche BWA die laufenden Kosten liefert und wie hochgerechnet wurde (Fachregel 2). */
    @Getter
    @Setter
    public static class BwaStand {
        private Long bwaId;
        private int jahr;
        /** Monat der maßgeblichen BWA; {@code null} bei Jahreswerten. */
        private Integer monat;
        private int anzahlMonate;
        private boolean hochgerechnet;
        /** 12 / anzahlMonate, auf 4 Stellen. */
        private BigDecimal faktor = BigDecimal.ONE;
        /** Überwiegende Quelle der Zeilen. */
        private BwaLeseQuelle leseQuelle;
    }

    @Getter
    @Setter
    public static class GemeinkostenZeile {
        /** {@code BWA:<KOSTENGRUPPE>} oder {@code KS:<kostenstelleId>}. */
        private String schluessel;
        private String bezeichnung;
        private BigDecimal betragAutomatisch = BigDecimal.ZERO;
        private BigDecimal betragEigen;
        private BigDecimal betrag = BigDecimal.ZERO;
        private ZeilenQuelle quelle;
        /** Nur bei Belegen: Betrag über mehrere Jahre verteilt. */
        private boolean gestreckt;
        /** Automatisch 0 und nichts Eigenes eingetragen – vermutlich fehlt hier etwas. */
        private boolean fehltVermutlich;
    }

    @Getter
    @Setter
    public static class Zusatzkosten {
        private Long id;
        private String bezeichnung;
        private BigDecimal betragJahr;
    }

    @Getter
    @Setter
    public static class Einstellungen {
        private int interneQuoteProzent;
        private BigDecimal gewinnProzent = BigDecimal.ZERO;
        private BigDecimal wagnisProzent = BigDecimal.ZERO;
        /** {@code false} = Standardwerte, für dieses Jahr noch nie gespeichert. */
        private boolean gespeichert;
    }

    @Getter
    @Setter
    public static class AbteilungVorschlag {
        private Long abteilungId;
        private String name;
        private BigDecimal aufschlagEuro = BigDecimal.ZERO;
    }

    /** Satz eines Arbeitsgangs gegen den Vorschlag (Fachregel 13). */
    @Getter
    @Setter
    public static class SatzVergleich {
        private Long arbeitsgangId;
        private String bezeichnung;
        private Long abteilungId;
        private String abteilungName;
        /**
         * Satz, der für das Jahr gilt (wie im übrigen Programm: Satz des Jahres, sonst jüngstes
         * früheres Jahr, sonst frühestes späteres); {@code null} = gar keiner.
         */
        private BigDecimal aktuellerSatz;
        /** Jahr, aus dem {@code aktuellerSatz} stammt; {@code null} ohne Satz. */
        private Integer satzAusJahr;
        /** Verkaufspreis je Stunde + Aufschlag der Abteilung, auf Cent gerundet. */
        private BigDecimal vorschlag;
        /** vorschlag − aktuellerSatz; {@code null} ohne aktuellen Satz. */
        private BigDecimal differenzEuro;
        /** Differenz bezogen auf den aktuellen Satz, eine Nachkommastelle; {@code null} ohne Satz. */
        private BigDecimal differenzProzent;
        /** Kein Satz oder Satz unter dem Vorschlag. */
        private boolean zuNiedrig;
    }

    @Getter
    @Setter
    public static class DatenLuecke {
        private Long mitarbeiterId;
        private String mitarbeiterName;
        private String problem;
        private LueckenArt art;
    }
}
