package org.example.kalkulationsprogramm.service;

import static org.example.kalkulationsprogramm.domain.Dokumenttyp.ABSCHLAGSRECHNUNG;
import static org.example.kalkulationsprogramm.domain.Dokumenttyp.ANGEBOT;
import static org.example.kalkulationsprogramm.domain.Dokumenttyp.AUFTRAGSBESTAETIGUNG;
import static org.example.kalkulationsprogramm.domain.Dokumenttyp.ERSTE_MAHNUNG;
import static org.example.kalkulationsprogramm.domain.Dokumenttyp.GUTSCHRIFT;
import static org.example.kalkulationsprogramm.domain.Dokumenttyp.NACHTRAGSANGEBOT;
import static org.example.kalkulationsprogramm.domain.Dokumenttyp.RECHNUNG;
import static org.example.kalkulationsprogramm.domain.Dokumenttyp.SCHLUSSRECHNUNG;
import static org.example.kalkulationsprogramm.domain.Dokumenttyp.STORNORECHNUNG;
import static org.example.kalkulationsprogramm.domain.Dokumenttyp.TEILRECHNUNG;
import static org.example.kalkulationsprogramm.domain.Dokumenttyp.ZAHLUNGSERINNERUNG;
import static org.example.kalkulationsprogramm.domain.Dokumenttyp.ZWEITE_MAHNUNG;

import java.util.Arrays;
import java.util.List;
import org.example.kalkulationsprogramm.domain.Dokumenttyp;
import org.example.kalkulationsprogramm.dto.Textbaustein.DokumenttypGruppeDto;
import org.example.kalkulationsprogramm.dto.Textbaustein.TextbausteinPlatzhalterDto;
import org.springframework.stereotype.Service;

/**
 * Feste Auswahllisten der Textbaustein-Seite: welche Platzhalter es gibt (mit Beispielwert,
 * damit die Oberfläche ohne Vorschau auskommt) und wie die Dokumentarten gruppiert sind.
 * Einzige Quelle für beides, das Frontend pflegt keine eigene Liste.
 */
@Service
public class TextbausteinKatalogService {

    private static final String KUNDE = "Kunde";
    private static final String DOKUMENT = "Dokument";
    private static final String PROJEKT = "Projekt";
    private static final String ZAHLUNG = "Zahlung";
    private static final String VORGAENGER = "Vorgänger-Dokument";

    /** Reihenfolge = Anzeige-Reihenfolge in der Oberfläche. */
    private static final List<TextbausteinPlatzhalterDto> PLATZHALTER = List.of(
            p("{{Anrede}}", "Anrede", "Briefanrede passend zum Kunden. Direkt vor dem Ansprechpartner bzw. "
                    + "Kundennamen entsteht „Sehr geehrter Herr Müller“, bei Firmen oder ohne Namen "
                    + "„Sehr geehrte Damen und Herren“.", "Sehr geehrter Herr", KUNDE),
            p("{{KUNDENNAME}}", "Kundenname", "Name bzw. Firma des Kunden", "Max Mustermann", KUNDE),
            p("{{Ansprechpartner}}", "Ansprechpartner", "Ansprechpartner beim Kunden. Für die Briefanrede "
                    + "{{Anrede}} {{Ansprechpartner}} schreiben.", "Erika Musterfrau", KUNDE),
            p("{{KUNDENNUMMER}}", "Kundennummer", "Kundennummer aus den Kundendaten", "K-1001", KUNDE),
            p("{{KUNDENADRESSE}}", "Kundenadresse", "Straße, PLZ und Ort des Kunden",
                    "Musterstraße 1, 12345 Musterstadt", KUNDE),
            p("{{DOKUMENTTYP}}", "Dokumentart", "Art des Dokuments", "Rechnung", DOKUMENT),
            p("{{DOKUMENTNUMMER}}", "Dokumentnummer", "Nummer des Dokuments", "RE-2026-0108", DOKUMENT),
            p("{{DATUM}}", "Datum", "Datum des Dokuments", "15.03.2026", DOKUMENT),
            p("{{LEISTUNGSDATUM}}", "Leistungsdatum", "Tag oder Zeitraum, in dem die Arbeit ausgeführt wurde. "
                    + "Im Dokument anklicken und eintragen.", "15.03.2026", DOKUMENT),
            p("{{SEITENZAHL}}", "Seitenzahl", "Seitenangabe im Dokument", "Seite 1 von 2", DOKUMENT),
            p("{{PROJEKTNUMMER}}", "Projektnummer", "Nummer des Projekts", "P-2026-017", PROJEKT),
            p("{{BAUVORHABEN}}", "Bauvorhaben", "Name des Bauvorhabens bzw. Projekts", "Neubau Carport", PROJEKT),
            p("{{ZAHLUNGSZIEL}}", "Zahlungsziel (Datum)", "Datum, bis zu dem bezahlt werden soll",
                    "29.03.2026", ZAHLUNG),
            p("{{ZAHLUNGSZIEL_TAGE}}", "Zahlungsziel (Tage)", "Zahlungsfrist des Kunden in Tagen", "14", ZAHLUNG),
            p("{{SKONTO}}", "Skonto (ganzer Satz)", "Nur nötig, wenn das Skonto an einer anderen Stelle stehen soll: "
                    + "Ohne Platzhalter steht der Satz von selbst unter der Summe. Ohne Skonto verschwindet er. Auf "
                    + "Angeboten und Auftragsbestätigungen nennt er Prozent und Tage.",
                    "Bei Zahlung bis 25.03.2026 2 % Skonto (23,80 €): 1.166,20 €", ZAHLUNG),
            p("{{SKONTO_PROZENT}}", "Skonto in Prozent", "Zahl ohne %-Zeichen, leer ohne Skonto", "2", ZAHLUNG),
            p("{{SKONTO_TAGE}}", "Skonto (Tage)", "Tage ab Rechnungsdatum, leer ohne Skonto", "10", ZAHLUNG),
            p("{{SKONTO_DATUM}}", "Skonto bis (Datum)", "Letzter Tag mit Skonto. Nur auf Rechnungen, sonst leer",
                    "25.03.2026", ZAHLUNG),
            p("{{SKONTO_BETRAG}}", "Skonto in Euro", "Was der Kunde abziehen darf. Nur auf Rechnungen, sonst leer",
                    "23,80 €", ZAHLUNG),
            p("{{SKONTO_ZAHLBETRAG}}", "Betrag mit Skonto", "Was der Kunde mit Skonto zahlt. Nur auf Rechnungen, "
                    + "sonst leer", "1.166,20 €", ZAHLUNG),
            p("{{BEZUGSDOKUMENTTYP}}", "Art des Vorgängers", "Art des vorherigen Dokuments", "Angebot", VORGAENGER),
            p("{{BEZUGSDOKUMENTNUMMER}}", "Nummer des Vorgängers", "Nummer des vorherigen Dokuments",
                    "AN-2026-0042", VORGAENGER),
            p("{{BEZUGSDOKUMENTDATUM}}", "Datum des Vorgängers", "Datum des vorherigen Dokuments",
                    "01.03.2026", VORGAENGER));

    /** Jede Dokumentart steht in genau einer Gruppe (abgesichert im Test). */
    private static final List<DokumenttypGruppeDto> DOKUMENTTYP_GRUPPEN = List.of(
            g("Angebote & Aufträge", ANGEBOT, NACHTRAGSANGEBOT, AUFTRAGSBESTAETIGUNG),
            g("Rechnungen", RECHNUNG, TEILRECHNUNG, ABSCHLAGSRECHNUNG, SCHLUSSRECHNUNG),
            g("Mahnungen", ZAHLUNGSERINNERUNG, ERSTE_MAHNUNG, ZWEITE_MAHNUNG),
            g("Korrekturen", STORNORECHNUNG, GUTSCHRIFT));

    public List<TextbausteinPlatzhalterDto> platzhalter() {
        return PLATZHALTER;
    }

    public List<DokumenttypGruppeDto> dokumenttypGruppen() {
        return DOKUMENTTYP_GRUPPEN;
    }

    private static TextbausteinPlatzhalterDto p(String token, String label, String beschreibung,
            String beispiel, String gruppe) {
        return new TextbausteinPlatzhalterDto(token, label, beschreibung, beispiel, gruppe);
    }

    private static DokumenttypGruppeDto g(String gruppe, Dokumenttyp... typen) {
        return new DokumenttypGruppeDto(gruppe, Arrays.stream(typen).map(Dokumenttyp::getLabel).toList());
    }
}
