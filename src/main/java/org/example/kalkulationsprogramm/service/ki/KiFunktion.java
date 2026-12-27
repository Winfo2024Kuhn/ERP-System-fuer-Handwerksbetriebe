package org.example.kalkulationsprogramm.service.ki;

import java.util.EnumSet;
import java.util.Set;

/**
 * Die KI-Funktionen des Programms, so wie die Einstellungsseite sie zeigt.
 * Jede Funktion nennt, welche Fähigkeiten ein Anbieter dafür braucht; daraus
 * ergibt sich, über wen sie läuft ({@link KiDienst#zuordnung(KiFunktion)}).
 */
public enum KiFunktion {
    DOKUMENT_ANALYSE("Rechnungen, Lieferscheine und Belege auslesen",
            KiModellStufe.STANDARD, EnumSet.of(KiFaehigkeit.PDF, KiFaehigkeit.BILD)),
    EMAIL_ZUORDNUNG("E-Mails Projekten und Anfragen zuordnen",
            KiModellStufe.SCHNELL, EnumSet.of(KiFaehigkeit.TEXT)),
    /**
     * „Text verbessern“ beim E-Mail-Schreiben, nur auf Knopfdruck. An die KI gehen der eigene Text und beim Antworten die
     * zitierte Mail. Erkannte Namen, Adressen und Nummern ersetzt das Programm vorher durch Beispielwerte
     * ({@code service.emailki.pseudonym.Pseudonyme}); ein unbekannter Name mitten im Satz kann mitgehen. Braucht die Zustimmung
     * des Admins: Es sind Mailinhalte, auch fremde.
     */
    EMAIL_TEXT("E-Mail-Texte verbessern",
            KiModellStufe.SCHNELL, EnumSet.of(KiFaehigkeit.TEXT), EnumSet.noneOf(KiFaehigkeit.class),
            "Ausgeschaltet. Texte schreibst du dann ohne KI. Schaltest du das ein, geht auf Knopfdruck dein Text an die KI, "
                    + "beim Antworten auch die zitierte E-Mail. Namen, Adressen und Nummern, die das Programm erkennt, tauscht es "
                    + "vorher gegen Beispielwerte. Ein unbekannter Name mitten im Text kann mitgehen."),
    /**
     * Ändert das HTML der Firmen-Signatur nach einem Wunsch des Admins. An die KI gehen Wunsch, Verlauf und das
     * HTML mit Platzhaltern. Firmenangaben, Nummern und Adressen darin ersetzt das Programm, soweit es sie erkennt
     * ({@code SignaturKiMaskierung}); ein fest eingetippter Name und anderer freier Text gehen mit. Logo, Foto und Banner
     * nie, andere Bilder nur, wenn der Admin sie selbst als Muster mitgibt; ohne diese Fähigkeit läuft die Funktion ohne sie. Aus, bis ein
     * Admin sie einschaltet.
     */
    SIGNATUR_GESTALTEN("E-Mail-Signaturen gestalten",
            KiModellStufe.STANDARD, EnumSet.of(KiFaehigkeit.TEXT), EnumSet.of(KiFaehigkeit.BILD),
            "Ausgeschaltet. Signaturen gestaltest du dann ohne KI. Schaltest du das ein, gehen dein Wunsch, "
                    + "der Aufbau der Signatur und deine Musterbilder an die KI."),
    SCAN_BENENNUNG("Namen für gescannte Dokumente vorschlagen",
            KiModellStufe.STANDARD, EnumSet.of(KiFaehigkeit.BILD)),
    BEITRAG_ENTWURF("Beiträge für die Website entwerfen",
            KiModellStufe.GRUENDLICH, EnumSet.of(KiFaehigkeit.TEXT, KiFaehigkeit.BILD)),
    KOSTENKONTO_VORSCHLAG("Kostenkonto für Belege vorschlagen",
            KiModellStufe.STANDARD, EnumSet.of(KiFaehigkeit.WERKZEUGE, KiFaehigkeit.PDF, KiFaehigkeit.BILD)),
    /**
     * Die Internet-Suche ist ein Zusatz: Ohne sie beantwortet die Hilfe weiter Fragen zum
     * Programm. Ihr Programm-Wissen sucht sie nur über Gemini auch nach Bedeutung
     * ({@link KiDienst#geminiEinbettungsSchluessel(KiFunktion)}), sonst nach Wörtern.
     */
    PROGRAMM_HILFE("Programm-Hilfe (Fragen zum Programm)",
            KiModellStufe.STANDARD, EnumSet.of(KiFaehigkeit.WERKZEUGE), EnumSet.of(KiFaehigkeit.WEBSUCHE)),
    SPRACHEINGABE("Spracheingabe in der Handy-App",
            KiModellStufe.STANDARD, EnumSet.of(KiFaehigkeit.AUDIO)),
    /**
     * Liest Seiten und Bruttolohn aus Lohnabrechnungs-PDFs vom Steuerberater. Die PDF geht sofort an die
     * KI, sobald sie in einem der Dialoge „Lohnabrechnung nachtragen“, „Lohnabrechnung bearbeiten“ oder
     * „Sammel-PDF zuordnen“ abgelegt wird (kein eigener Knopf, nie ohne Dialog im Hintergrund). Eine
     * Sammel-PDF enthält Namen und Lohndaten aller darin genannten Mitarbeiter; die gehen dann alle an den
     * KI-Anbieter. PDFs ab 14 MB gehen nicht an die KI. Gespeichert wird aus der Antwort nichts, bis der
     * Nutzer selbst speichert. Ohne Zustimmungspflicht; Ersatz-Anbieter wie bei {@link #DOKUMENT_ANALYSE}.
     */
    LOHN_AUSLESEN("Lohnabrechnungen auslesen",
            KiModellStufe.STANDARD, EnumSet.of(KiFaehigkeit.PDF)),
    /**
     * Liest Kostenzeilen aus BWA-PDFs, wenn das lokale Lesen auf dem eigenen Server nichts findet.
     * Braucht die ausdrückliche Zustimmung des Admins: Die BWA enthält die Zahlen der Firma.
     */
    BWA_AUSLESEN("Steuerberater-Auswertungen (BWA) auslesen",
            KiModellStufe.STANDARD, EnumSet.of(KiFaehigkeit.PDF), EnumSet.noneOf(KiFaehigkeit.class),
            "Ausgeschaltet. Die BWA enthält Firmenzahlen. Sie geht nur an eine KI, wenn du das hier einschaltest."),
    /**
     * Prüft E-Mails, die nach den festen Spam-Regeln unklar sind (Issue #387): nur frisch importierte, nie
     * Altbestand, höchstens so viele am Tag, wie die Tagesgrenze erlaubt ({@code KiTagesgrenze}). An die
     * KI gehen nur Absender (Name und Adresse), Betreff und die ersten 1000 Zeichen des Textes – keine
     * Anhänge, keine Empfänger. Braucht die Zustimmung des Admins: Es sind fremde Mailinhalte.
     */
    SPAM_PRUEFUNG("Unklare E-Mails auf Spam prüfen",
            KiModellStufe.SCHNELL, EnumSet.of(KiFaehigkeit.TEXT), EnumSet.noneOf(KiFaehigkeit.class),
            "Ausgeschaltet. Unklare E-Mails bleiben mit dem Hinweis „Vielleicht Spam“ im Posteingang. "
                    + "Erst wenn du das hier einschaltest, gehen Absender, Betreff und Textanfang solcher E-Mails "
                    + "an die KI."),
    /**
     * „Antwort schreiben“: schlägt zwei bis drei Antworten auf eine E-Mail vor, nur auf Knopfdruck. An die KI gehen der Text der
     * zitierten Mail, Betreff und Stichworte. Erkannte Namen, Adressen und Nummern ersetzt das Programm vorher durch Beispielwerte
     * ({@code service.emailki.pseudonym.Pseudonyme}); ein unbekannter Name mitten im Satz kann mitgehen. Braucht die Zustimmung
     * des Admins: Es sind fremde Mailinhalte.
     */
    EMAIL_ANTWORT("E-Mail-Antworten vorschlagen",
            KiModellStufe.STANDARD, EnumSet.of(KiFaehigkeit.TEXT), EnumSet.noneOf(KiFaehigkeit.class),
            "Ausgeschaltet. Antworten schreibst du dann selbst. Schaltest du das ein, geht auf Knopfdruck der Text der "
                    + "Kunden-E-Mail an die KI. Namen, Adressen und Nummern, die das Programm erkennt, tauscht es vorher gegen "
                    + "Beispielwerte. Ein unbekannter Name mitten im Text kann mitgehen.");

    private final String bezeichnung;
    private final KiModellStufe stufe;
    private final Set<KiFaehigkeit> braucht;
    private final Set<KiFaehigkeit> nutztWennMoeglich;
    /** Hinweis, solange die Zustimmung fehlt; {@code null} = Funktion braucht keine Zustimmung. */
    private final String ohneZustimmungHinweis;

    KiFunktion(String bezeichnung, KiModellStufe stufe, Set<KiFaehigkeit> braucht) {
        this(bezeichnung, stufe, braucht, EnumSet.noneOf(KiFaehigkeit.class));
    }

    KiFunktion(String bezeichnung, KiModellStufe stufe, Set<KiFaehigkeit> braucht,
               Set<KiFaehigkeit> nutztWennMoeglich) {
        this(bezeichnung, stufe, braucht, nutztWennMoeglich, null);
    }

    KiFunktion(String bezeichnung, KiModellStufe stufe, Set<KiFaehigkeit> braucht,
               Set<KiFaehigkeit> nutztWennMoeglich, String ohneZustimmungHinweis) {
        this.bezeichnung = bezeichnung;
        this.stufe = stufe;
        this.braucht = braucht;
        this.nutztWennMoeglich = nutztWennMoeglich;
        this.ohneZustimmungHinweis = ohneZustimmungHinweis;
    }

    /**
     * Funktionen mit sensiblen Firmendaten sind aus, bis ein Admin sie ausdrücklich einschaltet
     * ({@link KiEinstellungen#zugestimmterAnbieter(KiFunktion)}) – auch wenn ein Anbieter bereitsteht. Für sie
     * springt nie ein Ersatz-Anbieter ein: Die Zustimmung gilt dem angezeigten Anbieter.
     */
    public boolean brauchtZustimmung() {
        return ohneZustimmungHinweis != null;
    }

    /** Satz für die Einstellungsseite, solange die Zustimmung fehlt; {@code null} ohne Zustimmungspflicht. */
    public String ohneZustimmungHinweis() {
        return ohneZustimmungHinweis;
    }

    public String bezeichnung() {
        return bezeichnung;
    }

    /** Modellstufe, die die Funktion ohne besonderen Grund nutzt. */
    public KiModellStufe stufe() {
        return stufe;
    }

    /** Ohne diese Fähigkeiten läuft die Funktion nicht über einen Anbieter. */
    public Set<KiFaehigkeit> braucht() {
        return EnumSet.copyOf(braucht);
    }

    /** Zusätze: kann der Anbieter sie nicht, läuft die Funktion ohne – mit Hinweis in den Einstellungen. */
    public Set<KiFaehigkeit> nutztWennMoeglich() {
        return nutztWennMoeglich.isEmpty() ? EnumSet.noneOf(KiFaehigkeit.class) : EnumSet.copyOf(nutztWennMoeglich);
    }
}
