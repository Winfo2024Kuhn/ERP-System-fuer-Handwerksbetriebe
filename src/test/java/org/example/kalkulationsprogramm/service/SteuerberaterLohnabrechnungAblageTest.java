package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.Lohnabrechnung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.SteuerberaterKontakt;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungDateiablage;
import org.example.kalkulationsprogramm.service.lohn.LohnabrechnungFassungen;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

/**
 * Automatischer Import der Sammel-PDF vom Steuerberater: Der von der KI gelesene Name wird über
 * denselben strengen Abgleich wie beim Zuordnen von Hand ({@code LohnNamensAbgleich}) einem aktiven
 * Mitarbeiter zugeordnet. Dummy-Daten: Max Mustermann, Erika Musterfrau, Jürgen Müller-Lüdenscheidt.
 */
@ExtendWith(MockitoExtension.class)
class SteuerberaterLohnabrechnungAblageTest {

    private final ObjectMapper json = JsonMapper.builderWithJackson2Defaults().build();

    @Mock
    private MitarbeiterRepository mitarbeiterRepository;
    @Mock
    private LohnabrechnungRepository lohnabrechnungRepository;
    @Mock
    private LohnabrechnungDateiablage dateiablage;
    @Mock
    private LohnabrechnungFassungen fassungen;

    private SteuerberaterLohnabrechnungAblage ablage;
    private SteuerberaterAnhang quelle;

    private static Mitarbeiter person(long id, String vorname, String nachname) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(id);
        m.setVorname(vorname);
        m.setNachname(nachname);
        m.setAktiv(true);
        return m;
    }

    private final Mitarbeiter max = person(1L, "Max", "Mustermann");
    private final Mitarbeiter erika = person(2L, "Erika", "Musterfrau");
    private final Mitarbeiter juergen = person(3L, "Jürgen", "Müller-Lüdenscheidt");

    @BeforeEach
    void setUp() {
        ablage = new SteuerberaterLohnabrechnungAblage(mitarbeiterRepository, lohnabrechnungRepository,
                dateiablage, fassungen);
        EmailAttachment anhang = new EmailAttachment();
        anhang.setOriginalFilename("2026-05.pdf");
        SteuerberaterKontakt steuerberater = new SteuerberaterKontakt();
        steuerberater.setName("Steuerkanzlei Test");
        quelle = new SteuerberaterAnhang(anhang, new Email(), steuerberater);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Max Mustermann", "MUSTERMANN, MAX", "M. Mustermann", "Herr Max Mustermann",
            "Mustermann, M.", "Mustermann"})
    void ordnetMaxZu(String name) throws IOException {
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max, erika, juergen));
        when(dateiablage.speichere(any())).thenReturn("gespeichert.pdf");

        ablage.legeSammelPdfAb(abrechnung(name), "{}", pdfMitSeiten(2), quelle);

        assertThat(gespeicherteAbrechnung().getMitarbeiter()).isSameAs(max);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Juergen Mueller-Luedenscheidt", "Jurgen Muller Ludenscheidt",
            "MÜLLER-LÜDENSCHEIDT, JÜRGEN"})
    void umlautSchreibweisenPassen(String name) throws IOException {
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max, erika, juergen));
        when(dateiablage.speichere(any())).thenReturn("gespeichert.pdf");

        ablage.legeSammelPdfAb(abrechnung(name), "{}", pdfMitSeiten(2), quelle);

        assertThat(gespeicherteAbrechnung().getMitarbeiter()).isSameAs(juergen);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Anna Mustermann", "Maxi Mustermann", "Max Mustermannsen", "Unbekannte Person", "",
            "'; DROP TABLE mitarbeiter; --", "<script>alert(1)</script>"})
    void andererOderUnbekannterNameWirdNichtZugeordnet(String name) throws IOException {
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max, erika, juergen));

        ablage.legeSammelPdfAb(abrechnung(name), "{}", pdfMitSeiten(2), quelle);

        verify(lohnabrechnungRepository, never()).save(any());
        verify(dateiablage, never()).speichere(any());
    }

    @Test
    void doppelterNachnameTeiltNichtDemKuerzerenZu() throws IOException {
        Mitarbeiter mueller = person(4L, "Erika", "Müller");
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max, mueller));

        ablage.legeSammelPdfAb(abrechnung("Anna Müller-Lüdenscheidt"), "{}", pdfMitSeiten(2), quelle);

        verify(lohnabrechnungRepository, never()).save(any());
    }

    @Test
    void mehrdeutigerNameWirdNichtZugeordnet() throws IOException {
        Mitarbeiter zweiterMax = person(5L, "Max", "Mustermann");
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max, zweiterMax, erika));

        ablage.legeSammelPdfAb(abrechnung("Max Mustermann"), "{}", pdfMitSeiten(2), quelle);

        verify(lohnabrechnungRepository, never()).save(any());
    }

    @Test
    void fehlenderNameWirdNichtZugeordnet() throws IOException {
        ArrayNode abrechnungen = json.createArrayNode();
        ObjectNode ohneName = abrechnungen.addObject();
        ohneName.put("seiten", "1");
        ohneName.put("monat", 5);
        ohneName.put("jahr", 2026);
        ObjectNode nullName = abrechnungen.addObject();
        nullName.putNull("mitarbeiterName");
        nullName.put("seiten", "2");

        ablage.legeSammelPdfAb(abrechnungen, "{}", pdfMitSeiten(2), quelle);

        verify(lohnabrechnungRepository, never()).save(any());
        verify(mitarbeiterRepository, never()).findAktiveMenschen();
    }

    @Test
    void ordnetJedenAbschnittEinzelnZu() throws IOException {
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max, erika, juergen));
        when(dateiablage.speichere(any())).thenReturn("a.pdf", "b.pdf");
        ArrayNode abrechnungen = json.createArrayNode();
        abrechnungen.addObject().put("mitarbeiterName", "Mustermann, M.").put("seiten", "1")
                .put("monat", 5).put("jahr", 2026);
        abrechnungen.addObject().put("mitarbeiterName", "Anna Mustermann").put("seiten", "2")
                .put("monat", 5).put("jahr", 2026);
        abrechnungen.addObject().put("mitarbeiterName", "Frau Erika Musterfrau").put("seiten", "2")
                .put("monat", 5).put("jahr", 2026);

        ablage.legeSammelPdfAb(abrechnungen, "{}", pdfMitSeiten(2), quelle);

        ArgumentCaptor<Lohnabrechnung> captor = ArgumentCaptor.forClass(Lohnabrechnung.class);
        verify(lohnabrechnungRepository, times(2)).save(captor.capture());
        assertThat(captor.getAllValues()).extracting(Lohnabrechnung::getMitarbeiter).containsExactly(max, erika);
        assertThat(captor.getAllValues()).extracting(Lohnabrechnung::getJahr, Lohnabrechnung::getMonat)
                .containsOnly(tuple(2026, 5));
    }

    @Test
    void laedtAktiveMitarbeiterNurEinmalJePdf() throws IOException {
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max, erika, juergen));
        when(dateiablage.speichere(any())).thenReturn("a.pdf", "b.pdf", "c.pdf");
        ArrayNode abrechnungen = json.createArrayNode();
        abrechnungen.addObject().put("mitarbeiterName", "Max Mustermann").put("seiten", "1");
        abrechnungen.addObject().put("mitarbeiterName", "Erika Musterfrau").put("seiten", "2");
        abrechnungen.addObject().put("mitarbeiterName", "Jürgen Müller-Lüdenscheidt").put("seiten", "2");

        ablage.legeSammelPdfAb(abrechnungen, "{}", pdfMitSeiten(2), quelle);

        verify(mitarbeiterRepository, times(1)).findAktiveMenschen();
        verify(lohnabrechnungRepository, times(3)).save(any());
    }

    // --- Rückfall ohne KI-Antwort: Mitarbeiter aus dem Dateinamen (LohnNamensAbgleich.findeImDateinamen) ---

    @Test
    void dateinameMitEindeutigemNachnamenWirdGespeichert() throws IOException {
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max, erika, juergen));
        when(dateiablage.speichere(any())).thenReturn("gespeichert.pdf");

        ablage.legeNachDateinamenAb("{}", pdfMitSeiten(1), mitDateiname("Lohnabrechnung_Mustermann_2026_05.pdf"));

        Lohnabrechnung la = gespeicherteAbrechnung();
        assertThat(la.getMitarbeiter()).isSameAs(max);
        assertThat(la.getJahr()).isEqualTo(2026);
        assertThat(la.getMonat()).isEqualTo(5);
        assertThat(la.getGespeicherterDateiname()).isEqualTo("gespeichert.pdf");
    }

    @Test
    void dateinameMehrdeutigWirdNichtAbgelegt() throws IOException {
        Mitarbeiter moritz = person(5L, "Moritz", "Mustermann");
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max, moritz, erika));

        ablage.legeNachDateinamenAb("{}", pdfMitSeiten(1), mitDateiname("Lohnabrechnung_Mustermann_2026_05.pdf"));

        verify(lohnabrechnungRepository, never()).save(any());
        verify(dateiablage, never()).speichere(any());
    }

    @Test
    void dateinameMehrdeutigMitVornameTrifftDenRichtigen() throws IOException {
        Mitarbeiter moritz = person(5L, "Moritz", "Mustermann");
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max, moritz, erika));
        when(dateiablage.speichere(any())).thenReturn("gespeichert.pdf");

        ablage.legeNachDateinamenAb("{}", pdfMitSeiten(1),
                mitDateiname("Lohnabrechnung_Moritz_Mustermann_2026_05.pdf"));

        assertThat(gespeicherteAbrechnung().getMitarbeiter()).isSameAs(moritz);
    }

    @Test
    void dateinameNurMitTeilwortWirdNichtAbgelegt() throws IOException {
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max, erika, juergen));

        ablage.legeNachDateinamenAb("{}", pdfMitSeiten(1), mitDateiname("Mustermannsen_2026_05.pdf"));

        verify(lohnabrechnungRepository, never()).save(any());
        verify(dateiablage, never()).speichere(any());
    }

    @Test
    void dateinameInUmlautSchreibweiseTrifft() throws IOException {
        when(mitarbeiterRepository.findAktiveMenschen()).thenReturn(List.of(max, erika, juergen));
        when(dateiablage.speichere(any())).thenReturn("gespeichert.pdf");

        ablage.legeNachDateinamenAb("{}", pdfMitSeiten(1), mitDateiname("Mueller-Luedenscheidt_05_2026.pdf"));

        assertThat(gespeicherteAbrechnung().getMitarbeiter()).isSameAs(juergen);
    }

    private SteuerberaterAnhang mitDateiname(String dateiname) {
        quelle.anhang().setOriginalFilename(dateiname);
        return quelle;
    }

    private JsonNode abrechnung(String name) {
        ArrayNode abrechnungen = json.createArrayNode();
        abrechnungen.addObject().put("mitarbeiterName", name).put("seiten", "1-2").put("monat", 5)
                .put("jahr", 2026);
        return abrechnungen;
    }

    private Lohnabrechnung gespeicherteAbrechnung() {
        ArgumentCaptor<Lohnabrechnung> captor = ArgumentCaptor.forClass(Lohnabrechnung.class);
        verify(lohnabrechnungRepository).save(captor.capture());
        return captor.getValue();
    }

    private static byte[] pdfMitSeiten(int seiten) throws IOException {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (int i = 0; i < seiten; i++) {
                doc.addPage(new PDPage());
            }
            doc.save(out);
            return out.toByteArray();
        }
    }
}
