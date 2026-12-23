package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernFormat;
import org.example.kalkulationsprogramm.domain.NummernZaehlbereich;
import org.example.kalkulationsprogramm.domain.NummernZeitraum;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.service.nummern.NummernRegelWerte;
import org.example.kalkulationsprogramm.service.nummern.TestNummern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Prueft die generierte Verfahrensdokumentation: die beiden neuen
 * Kassen-Abschnitte muessen enthalten sein (TSE-Abgrenzung,
 * Steuerberater-Monatspaket), und ohne gepflegte Firmendaten darf keine
 * Exception fliegen, sondern ein Fallback-Text erscheinen.
 */
class VerfahrensdokumentationServiceTest {

    private FirmeninformationRepository repository;
    private final TestNummern nummern = new TestNummern();
    private VerfahrensdokumentationService service;

    @BeforeEach
    void setUp() {
        repository = mock(FirmeninformationRepository.class);
        service = new VerfahrensdokumentationService(repository, nummern.beschreibung);
    }

    @Test
    void enthaeltUeberschriftenDerBeidenNeuenAbschnitte() {
        when(repository.findFirmeninformation()).thenReturn(Optional.of(musterbetrieb()));

        String text = service.erzeugeText();

        assertTrue(text.contains("WARUM DIESE KASSE KEINE REGISTRIERKASSE IST"),
                "Abschnitt 'Warum diese Kasse keine Registrierkasse ist' fehlt");
        assertTrue(text.contains("WAS DER STEUERBERATER MONATLICH BEKOMMT"),
                "Abschnitt 'Was der Steuerberater monatlich bekommt' fehlt");
    }

    /** GoBD: Das Papier muss den tatsächlichen Nummernmuster beschreiben, nicht irgendeinen. */
    @Test
    void beschreibtDieAusgeliefertenNummern() {
        String text = einzeilig(service.erzeugeText());

        assertTrue(text.contains("11. WIE DOKUMENTE UND RECHNUNGEN IHRE NUMMER BEKOMMEN"));
        assertTrue(text.contains("Muster: {JJJJ}/{MM}/{NR:5}"), text);
        assertTrue(text.contains("Rechnung RE-"));
        assertTrue(text.contains("Zählt jeden Monat neu bei 1, gemeinsam für den ganzen Betrieb."));
        assertTrue(text.contains("Jedes Dokument bekommt eine eigene Zahl"));
        assertTrue(text.contains("Warum Zahlen fehlen können"));
        assertTrue(text.contains("nie ein zweites Mal"));
        assertTrue(text.contains("Alle Dokumente zählen gemeinsam"));
    }

    @Test
    void beschreibtDasEigeneFormatMitUebernahmeUndEndungen() {
        nummern.regel(new NummernRegelWerte(NummernBereich.DOKUMENT, NummernFormat.MUSTER, "{JJJJ}-{KN}-{NR}", "", "-BS",
                NummernZeitraum.JAHR, NummernZaehlbereich.KUNDE, 1, true,
                Map.of(AusgangsGeschaeftsDokumentTyp.RECHNUNG, "R")));

        String text = einzeilig(service.erzeugeText());

        assertTrue(text.contains("Muster: {JJJJ}-{KN}-{NR}"), text);
        assertTrue(text.contains("Text hinter der Nummer: -BS"));
        assertTrue(text.contains("Rechnung R,") || text.contains("Rechnung R "));
        assertTrue(text.contains("Zählt jedes Jahr neu bei 1, für jeden Kunden einzeln."));
        assertTrue(text.contains("übernehmen die Zahl"));
        assertTrue(text.contains("-2, -3"));
        assertFalse(text.contains("Muster: {JJJJ}/{MM}/{NR:5}"));
        assertFalse(text.contains("Jedes Dokument bekommt eine eigene Zahl"));
        // stimmt hier nicht: je Kunde gezählt, und Folgedokumente verbrauchen keine Zahl
        assertFalse(text.contains("zählen gemeinsam"), text);
        assertFalse(text.contains("Auftragsbestätigungen verbrauchen"), text);
        assertTrue(text.contains("Jeder Kunde hat seine eigene Zählung"), text);
        assertTrue(text.contains("gibt es keine Rechnung mit der Zahl 8"), text);
        assertTrue(text.contains("steht in dokumente.csv, wenn sein Datum in den Prüfungszeitraum fällt"), text);
    }

    private static String einzeilig(String text) {
        return text.replaceAll("\\s++", " ");
    }

    @Test
    void enthaeltSatzZurFehlendenTsePflicht() {
        when(repository.findFirmeninformation()).thenReturn(Optional.of(musterbetrieb()));

        String text = service.erzeugeText();

        assertTrue(text.contains("keine TSE, keine Kassenmeldung, keine Belegausgabepflicht"),
                "Der Satz zur fehlenden TSE-Pflicht fehlt");
        assertTrue(text.contains("§ 146a AO"), "Verweis auf § 146a AO fehlt");
    }

    @Test
    void enthaeltQuittungUndErsatzbeleg() {
        when(repository.findFirmeninformation()).thenReturn(Optional.of(musterbetrieb()));

        String text = service.erzeugeText();

        assertTrue(text.contains("Quittung"), "Begriff 'Quittung' fehlt");
        assertTrue(text.contains("Ersatzbeleg"), "Begriff 'Ersatzbeleg' fehlt");
    }

    @Test
    void ohneFirmendatenStehtFallbackStattException() {
        when(repository.findFirmeninformation()).thenReturn(Optional.empty());

        String text = assertDoesNotThrow(() -> service.erzeugeText());

        assertTrue(text.contains("(Firmenname nicht gepflegt)"),
                "Fallback-Text fuer fehlenden Firmennamen fehlt");
    }

    @Test
    void textIstLaengerAls3000Zeichen() {
        when(repository.findFirmeninformation()).thenReturn(Optional.of(musterbetrieb()));

        String text = service.erzeugeText();

        assertTrue(text.length() > 3000,
                "Text hat nur " + text.length() + " Zeichen - fehlt ein Abschnitt?");
    }

    private Firmeninformation musterbetrieb() {
        Firmeninformation f = new Firmeninformation();
        f.setFirmenname("Musterbetrieb GmbH");
        f.setSteuernummer("12/345/67890");
        f.setStrasse("Musterstraße 1");
        f.setPlz("12345");
        f.setOrt("Musterstadt");
        return f;
    }
}
