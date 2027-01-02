package org.example.kalkulationsprogramm.service.kihilfe;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Welche Dateien gehören zu welcher Seite des PC-Frontends? Die Programm-Hilfe gibt der KI den Code
 * der Seite mit, auf der der Nutzer gerade ist. <b>Neue Seite im PC-Frontend → hier eintragen.</b>
 * Rein, ohne Spring.
 */
public final class ProgrammHilfeSeitenKarte {

    private ProgrammHilfeSeitenKarte() {
    }

    /**
     * Seite -> Dateiname(n) der Seite. Den Code der Seite, auf der der Nutzer gerade ist, bekommt
     * die KI immer mit. ":x" steht fuer einen beliebigen Pfadteil (z. B. eine ID).
     */
    private static final Map<String, List<String>> ROUTE_TO_FILE_KEYWORDS = Map.ofEntries(
            Map.entry("/projekte", List.of("ProjektEditor")),
            Map.entry("/anfragen", List.of("AnfrageEditor")),
            Map.entry("/kunden", List.of("Kundeneditor")),
            Map.entry("/lieferanten", List.of("LieferantenEditor")),
            Map.entry("/artikel", List.of("ArtikelEditor")),
            Map.entry("/artikel/:id", List.of("ArtikelDetail")),
            Map.entry("/bestellungen", List.of("BestellungenUebersicht")),
            Map.entry("/bestellungen/bedarf", List.of("BestellungEditor")),
            Map.entry("/ids/warenkorb-angekommen", List.of("IdsWarenkorbAngekommen", "ShopWarenkorbDialog")),
            Map.entry("/textbausteine", List.of("Textbausteine", "TextbausteinBearbeitenDialog", "PlatzhalterLeiste")),
            Map.entry("/leistungen", List.of("LeistungenUndKategorien", "OrdnerBaum", "AuswertungReiter")),
            Map.entry("/arbeitsgaenge", List.of("ArbeitsgangEditor")),
            Map.entry("/stundensatz-rechner", List.of("StundensatzRechner", "stundensatz", "Verrechnungslohn", "Bwa")),
            Map.entry("/firmendokumente", List.of("Firmendokumente", "FirmendokumentService")),
            Map.entry("/mitarbeiter", List.of("MitarbeiterEditor")),
            Map.entry("/arbeitszeitarten", List.of("ArbeitszeitartEditor")),
            Map.entry("/kalender", List.of("TerminKalender")),
            Map.entry("/emails", List.of("EmailCenter")),
            Map.entry("/email-textvorlagen", List.of("EmailTextvorlagenEditor")),
            Map.entry("/email-einstellungen", List.of("EmailEinstellungenPage", "AbwesenheitBereich",
                    "PersonAbwesenheitAnsicht", "AbwesenheitFormular", "FirmenurlaubAnsicht")),
            Map.entry("/telefon", List.of("TelefonPage")),
            Map.entry("/benachrichtigungen", List.of("BenachrichtigungenPage", "features/benachrichtigungen/")),
            Map.entry("/formulare", List.of("FormularwesenEditor")),
            Map.entry("/website", List.of("WebsiteEditor")),
            Map.entry("/offeneposten", List.of("OffenePostenEditor")),
            Map.entry("/rechnungsuebersicht", List.of("RechnungsuebersichtEditor")),
            Map.entry("/kasse", List.of("KasseSeite")),
            Map.entry("/belege", List.of("BelegeSeite")),
            Map.entry("/dokumentuebersicht", List.of("DokumentUebersichtEditor")),
            Map.entry("/analyse", List.of("ErfolgsanalyseEditor")),
            Map.entry("/kostenstellen", List.of("KostenstellenControllingEditor", "KostenstellenListe",
                    "KostenstelleKarte", "KostenstellenFilterLeiste", "KostenstellenKennzahlen")),
            Map.entry("/kostenstellen/:id", List.of("KostenstelleDetail", "MonatsDiagramm", "GroessteLieferanten",
                    "BuchungenBereich", "BuchungZeile", "BuchungenListe")),
            Map.entry("/miete", List.of("MietabrechnungEditor")),
            Map.entry("/benutzer", List.of("BenutzerEditor")),
            Map.entry("/firma", List.of("FirmaEditor")),
            Map.entry("/einstellungen", List.of("EinstellungenEditor", "SystemSetupConfigurator", "BerechtigungenSection",
                    "NummernSettingsSection")),
            Map.entry("/monatsabschluss", List.of("Monatsabschluss")),
            Map.entry("/zeitbuchungen", List.of("ZeiterfassungKalender", "features/zeitkalender/")),
            Map.entry("/auswertung", List.of("ZeiterfassungAuswertung")),
            Map.entry("/report-centre", List.of("ReportCentre", "report-centre", "SteuerberaterEmailModal")),
            Map.entry("/zeitkonten", List.of("ZeiterfassungZeitkonten")),
            Map.entry("/feiertage", List.of("ZeiterfassungFeiertage")),
            Map.entry("/urlaubsantraege", List.of("Urlaubsantraege", "features/urlaub/")),
            Map.entry("/langzeitkrankmeldungen", List.of("Langzeitkrankmeldungen")),
            Map.entry("/dokument-editor", List.of("DocumentEditorPage")),
            Map.entry("/organigramm-editor", List.of("OrganigrammEditor"))
    );

    /** Laengere Routen gibt es im ERP nicht - die Route kommt ungeprueft aus dem Chat-Request. */
    private static final int MAX_ROUTE = 200;

    /** Einmal zerlegt; feste Routen vor solchen mit Platzhalter, sonst alphabetisch. */
    private static final List<RoutenMuster> ROUTEN = ROUTE_TO_FILE_KEYWORDS.entrySet().stream()
            .map(e -> new RoutenMuster(e.getKey(), e.getKey().split("/"), e.getValue()))
            .sorted(Comparator.comparing(RoutenMuster::hatPlatzhalter).thenComparing(RoutenMuster::route))
            .toList();

    /**
     * Passende Seite zur Route. Ohne genauen Treffer wird hinten gekuerzt:
     * "/emails/inbox/42" -> "/emails/inbox" -> "/emails". Ohne regulaeren Ausdruck und mit
     * Laengengrenze: Die Route kommt ungeprueft aus dem Chat-Request (ReDoS).
     */
    public static List<String> dateienZurRoute(String route) {
        if (route == null || route.isBlank() || route.length() > MAX_ROUTE) return List.of();
        int ende = route.length();
        while (ende > 0 && route.charAt(ende - 1) == '/') ende--;
        String[] teile = route.substring(0, ende).split("/");
        for (int laenge = teile.length; laenge > 1; laenge--) {
            for (RoutenMuster muster : ROUTEN) {
                if (muster.passt(teile, laenge)) return muster.dateien();
            }
        }
        return List.of();
    }

    /** Eine Route aus {@link #ROUTE_TO_FILE_KEYWORDS}, vorab zerlegt. */
    private record RoutenMuster(String route, String[] teile, List<String> dateien) {

        boolean hatPlatzhalter() {
            return route.contains("/:");
        }

        boolean passt(String[] pfad, int laenge) {
            if (teile.length != laenge) return false;
            for (int i = 0; i < laenge; i++) {
                if (!teile[i].startsWith(":") && !teile[i].equals(pfad[i])) return false;
            }
            // Ein Platzhalter passt nur, wenn es auch einen Pfadteil gibt ("/artikel/" ist keine ID)
            return !teile[laenge - 1].startsWith(":") || !pfad[laenge - 1].isEmpty();
        }
    }
}
