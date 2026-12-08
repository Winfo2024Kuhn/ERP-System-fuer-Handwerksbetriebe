package org.example.kalkulationsprogramm.service.zeiterfassung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.Arbeitsgang;
import org.example.kalkulationsprogramm.domain.BuchungsTyp;
import org.example.kalkulationsprogramm.domain.DokumentGruppe;
import org.example.kalkulationsprogramm.domain.Feiertag;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Produktkategorie;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektDokument;
import org.example.kalkulationsprogramm.domain.ProjektProduktkategorie;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.dto.Arbeitsgang.ArbeitsgangResponseDto;
import org.example.kalkulationsprogramm.mapper.ArbeitsgangMapper;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.ArbeitsgangRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.ProduktkategorieRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.*;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Charakterisierung der lesenden Handy-Endpunkte (Auswahllisten, aktive Buchung, heute, Tagesbuchungen,
 * Feiertage, Urlaubsverfall). Entstand vor der Aufteilung des großen Zeiterfassungs-Dienstes (Issue #452) gegen den
 * alten Dienst und läuft seither gegen {@link ZeiterfassungAuswahlService}, {@link HandyBuchungenAnzeige} und
 * {@link ZeiterfassungSaldoService}. Hält die Antwortformen fest, auf die sich die Handy-App verlässt.
 */
@ExtendWith(MockitoExtension.class)
class ZeiterfassungAnzeigeCharakterisierungTest {

    private static final String CODE = "max-code";

    @Mock private ProjektRepository projektRepository;
    @Mock private MitarbeiterRepository mitarbeiterRepository;
    @Mock private AnmeldeCodes anmeldeCodes;
    @Mock private ArbeitsgangRepository arbeitsgangRepository;
    @Mock private ZeitbuchungRepository zeitbuchungRepository;
    @Mock private AbwesenheitRepository abwesenheitRepository;
    @Mock private ProduktkategorieRepository produktkategorieRepository;
    @Mock private ArbeitsgangMapper arbeitsgangMapper;
    @Mock private DateiSpeicherService dateiSpeicherService;
    @Mock private FeiertagService feiertagService;
    @Mock private TagesSollService tagesSollService;
    @Mock private ZeitkontoService zeitkontoService;
    @Mock private UrlaubsverfallService urlaubsverfallService;
    @Mock private ZeitkontoKorrekturService zeitkontoKorrekturService;
    @Mock private MonatsSaldoService monatsSaldoService;
    @Mock private UrlaubskontoService urlaubskontoService;

    @InjectMocks private ZeiterfassungAuswahlService auswahl;
    @InjectMocks private HandyBuchungenAnzeige anzeige;
    private ZeiterfassungSaldoService saldo;

    private Mitarbeiter max;

    @BeforeEach
    void setUp() {
        saldo = ZeiterfassungDienste.saldo(anmeldeCodes, mitarbeiterRepository, abwesenheitRepository,
                zeitbuchungRepository, zeitkontoService, monatsSaldoService, urlaubskontoService, urlaubsverfallService,
                tagesSollService, zeitkontoKorrekturService);
        max = new Mitarbeiter();
        max.setId(1L);
        max.setVorname("Max");
        max.setNachname("Mustermann");
    }

    private static Projekt projekt(long id, String name, boolean abgeschlossen) {
        Projekt p = new Projekt();
        p.setId(id);
        p.setBauvorhaben(name);
        p.setAuftragsnummer("A-" + id);
        p.setAbgeschlossen(abgeschlossen);
        p.setStrasse("Musterweg 1");
        p.setPlz("12345");
        p.setOrt("Musterstadt");
        return p;
    }

    private static Produktkategorie kategorie(long id, String bezeichnung, Produktkategorie oben) {
        Produktkategorie k = new Produktkategorie();
        k.setId(id);
        k.setBezeichnung(bezeichnung);
        k.setUebergeordneteKategorie(oben);
        return k;
    }

    private static Arbeitsgang arbeitsgang(long id, String beschreibung, Abteilung abteilung) {
        Arbeitsgang a = new Arbeitsgang();
        a.setId(id);
        a.setBeschreibung(beschreibung);
        a.setAbteilung(abteilung);
        return a;
    }

    private static ArbeitsgangResponseDto dto(Arbeitsgang a) {
        ArbeitsgangResponseDto d = new ArbeitsgangResponseDto();
        d.setId(a.getId());
        d.setBeschreibung(a.getBeschreibung());
        return d;
    }

    @Test
    void offeneProjekteOhneAbgeschlosseneUndBegrenzt() {
        when(projektRepository.findOffeneMitKunde()).thenReturn(List.of(
                projekt(1, "Geländer", false), projekt(2, "Tor", true), projekt(3, "Treppe", false)));

        List<Map<String, Object>> liste = auswahl.getOpenProjekte(1, null);

        assertThat(liste).singleElement().satisfies(p -> {
            assertThat(p).containsEntry("id", 1L).containsEntry("name", "Geländer")
                    .containsEntry("projektNummer", "A-1").containsEntry("projektArt", "PAUSCHAL")
                    .containsEntry("abgeschlossen", false)
                    // ohne Kunde: Projektadresse auch als Kundenadresse
                    .containsEntry("kundenStrasse", "Musterweg 1").containsEntry("kundenOrt", "Musterstadt");
        });
        assertThat(auswahl.getOpenProjekte(null, null)).hasSize(2);
    }

    @Test
    void sucheLaeuftUeberDieDatenbanksuche() {
        when(projektRepository.searchByBauvorhabenOrKundeOrEmail("Tor")).thenReturn(List.of(projekt(2, "Tor", false)));
        assertThat(auswahl.getOpenProjekte(null, "Tor")).extracting(p -> p.get("id")).containsExactly(2L);
    }

    @Test
    void einzelnesProjektAuchWennAbgeschlossen() {
        when(projektRepository.findById(2L)).thenReturn(Optional.of(projekt(2, "Tor", true)));
        assertThat(auswahl.getProjektById(2L)).hasValueSatisfying(p -> assertThat(p).containsEntry("abgeschlossen", true));
        assertThat(auswahl.getProjektById(9L)).isEmpty();
    }

    @Test
    void kategorienMitVollemPfad() {
        Produktkategorie dach = kategorie(1, "Dach", null);
        Produktkategorie flach = kategorie(2, "Flachdach", dach);
        when(produktkategorieRepository.findAll()).thenReturn(List.of(flach));
        assertThat(auswahl.getKategorienMitPfad()).singleElement().satisfies(k -> assertThat(k)
                .containsEntry("id", 2L).containsEntry("name", "Dach / Flachdach").containsEntry("bezeichnung", "Flachdach"));

        Projekt projekt = projekt(5, "Halle", false);
        ProjektProduktkategorie zuordnung = new ProjektProduktkategorie();
        zuordnung.setProduktkategorie(flach);
        ProjektProduktkategorie leer = new ProjektProduktkategorie();
        projekt.getProjektProduktkategorien().add(zuordnung);
        projekt.getProjektProduktkategorien().add(leer);
        when(projektRepository.findById(5L)).thenReturn(Optional.of(projekt));
        assertThat(auswahl.getKategorienByProjektId(5L)).extracting(k -> k.get("name")).containsExactly("Dach / Flachdach");
        assertThat(auswahl.getKategorienByProjektId(6L)).isEmpty();
    }

    @Test
    void arbeitsgaengeNurDerEigenenAbteilungenAlphabetisch() {
        Abteilung werkstatt = new Abteilung();
        werkstatt.setId(10L);
        Abteilung buero = new Abteilung();
        buero.setId(11L);
        Arbeitsgang schweissen = arbeitsgang(1, "schweißen", werkstatt);
        Arbeitsgang bohren = arbeitsgang(2, "Bohren", werkstatt);
        Arbeitsgang ablage = arbeitsgang(3, "Ablage", buero);
        when(arbeitsgangRepository.findAll()).thenReturn(List.of(schweissen, ablage, bohren));
        when(arbeitsgangMapper.toArbeitsgangResponseDto(org.mockito.ArgumentMatchers.any()))
                .thenAnswer(inv -> dto(inv.getArgument(0)));

        max.setAbteilungen(Set.of(werkstatt));
        when(anmeldeCodes.findeAktiven(CODE)).thenReturn(Optional.of(max));
        assertThat(auswahl.getArbeitsgaengeByMitarbeiterToken(CODE)).hasValueSatisfying(liste -> assertThat(liste)
                .extracting(ArbeitsgangResponseDto::getBeschreibung).containsExactly("Bohren", "schweißen"));

        max.setAbteilungen(Set.of());
        assertThat(auswahl.getArbeitsgaengeByMitarbeiterToken(CODE)).hasValueSatisfying(liste -> assertThat(liste)
                .extracting(ArbeitsgangResponseDto::getBeschreibung).containsExactly("Ablage", "Bohren", "schweißen"));

        assertThat(auswahl.getArbeitsgaengeByMitarbeiterToken("unbekannt")).isEmpty();
    }

    @Test
    void projektBilderNurAusDerGruppeBilder() {
        ProjektDokument bild = new ProjektDokument();
        bild.setId(1L);
        bild.setOriginalDateiname("foto.jpg");
        bild.setGespeicherterDateiname("abc.jpg");
        bild.setDokumentGruppe(DokumentGruppe.BILDER);
        bild.setUploadedBy(max);
        ProjektDokument plan = new ProjektDokument();
        plan.setId(2L);
        plan.setDokumentGruppe(DokumentGruppe.DIVERSE_DOKUMENTE);
        when(dateiSpeicherService.holeDokumenteZuProjekt(7L)).thenReturn(List.of(bild, plan));

        assertThat(auswahl.getProjektBilder(7L)).singleElement().satisfies(b -> assertThat(b)
                .containsEntry("url", "/api/dokumente/abc.jpg")
                .containsEntry("thumbnailUrl", "/api/dokumente/abc.jpg/thumbnail")
                .containsEntry("uploadedByVorname", "Max").containsEntry("uploadedByNachname", "Mustermann"));
    }

    @Test
    void feiertageAlsListe() {
        Feiertag f = new Feiertag();
        f.setDatum(LocalDate.of(2026, 12, 24));
        f.setBezeichnung("Heiligabend");
        f.setHalbTag(true);
        f.setBundesland("BY");
        when(feiertagService.getFeiertageForJahr(2026)).thenReturn(List.of(f));
        assertThat(auswahl.getFeiertage(2026)).singleElement().satisfies(m -> assertThat(m)
                .containsEntry("datum", "2026-12-24").containsEntry("bezeichnung", "Heiligabend")
                .containsEntry("halbTag", true).containsEntry("bundesland", "BY"));
    }

    @Test
    void aktivePauseOhneProjektHeisstPause() {
        Zeitbuchung pause = new Zeitbuchung();
        pause.setId(4L);
        pause.setTyp(BuchungsTyp.PAUSE);
        pause.setStartZeit(LocalDateTime.of(2026, 11, 3, 12, 0));
        when(anmeldeCodes.findeAktiven(CODE)).thenReturn(Optional.of(max));
        when(zeitbuchungRepository.findFirstByMitarbeiterIdAndEndeZeitIsNullOrderByStartZeitDesc(1L))
                .thenReturn(Optional.of(pause));

        assertThat(anzeige.getAktiveBuchung(CODE)).hasValueSatisfying(b -> assertThat(b)
                .containsEntry("id", 4L).containsEntry("projektId", null).containsEntry("projektName", "Pause")
                .containsEntry("arbeitsgangId", null).containsEntry("produktkategorieId", null)
                .containsEntry("typ", "PAUSE").containsEntry("startZeit", "2026-11-03T12:00"));
        assertThat(anzeige.getAktiveBuchung("unbekannt")).isEmpty();
    }

    @Test
    void buchungenEinesTagesInMinutenMitKategoriePfad() {
        Produktkategorie dach = kategorie(1, "Dach", null);
        ProjektProduktkategorie zuordnung = new ProjektProduktkategorie();
        zuordnung.setProduktkategorie(kategorie(2, "Rinne", dach));
        Zeitbuchung arbeit = new Zeitbuchung();
        arbeit.setId(8L);
        arbeit.setProjekt(projekt(3, "Halle", false));
        arbeit.setArbeitsgang(arbeitsgang(5, "Montage", null));
        arbeit.setProjektProduktkategorie(zuordnung);
        arbeit.setStartZeit(LocalDateTime.of(2026, 11, 3, 7, 30));
        arbeit.setEndeZeit(LocalDateTime.of(2026, 11, 3, 9, 0));
        arbeit.setNotiz("Rinne gesetzt");
        LocalDate tag = LocalDate.of(2026, 11, 3);
        when(anmeldeCodes.findeAktiven(CODE)).thenReturn(Optional.of(max));
        when(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitBetween(1L, tag.atStartOfDay(),
                tag.plusDays(1).atStartOfDay())).thenReturn(List.of(arbeit));

        assertThat(anzeige.getBuchungenByDatum(CODE, tag)).singleElement().satisfies(b -> assertThat(b)
                .containsEntry("startMinuten", 450).containsEntry("endeMinuten", 540)
                .containsEntry("dauerMinuten", 90).containsEntry("projektNummer", "A-3")
                .containsEntry("taetigkeit", "Montage").containsEntry("kategorieName", "Dach / Rinne")
                .containsEntry("kommentar", "Rinne gesetzt").containsEntry("typ", "ARBEIT"));
        assertThat(anzeige.getBuchungenByDatum("unbekannt", tag)).isEmpty();
    }

    @Test
    void heuteZaehltNurAbgeschlosseneArbeitOhnePausen() {
        Zeitbuchung fertig = new Zeitbuchung();
        fertig.setAnzahlInStunden(new BigDecimal("2.50"));
        Zeitbuchung pause = new Zeitbuchung();
        pause.setTyp(BuchungsTyp.PAUSE);
        pause.setAnzahlInStunden(new BigDecimal("0.50"));
        Zeitbuchung laufend = new Zeitbuchung();
        laufend.setStartZeit(LocalDateTime.of(2026, 11, 3, 13, 0));
        when(anmeldeCodes.findeAktiven(CODE)).thenReturn(Optional.of(max));
        when(zeitbuchungRepository.findByMitarbeiterIdAndStartZeitAfter(1L, LocalDate.now().atStartOfDay()))
                .thenReturn(List.of(fertig, pause, laufend));

        assertThat(anzeige.getHeuteGearbeitet(CODE)).containsEntry("stunden", 2).containsEntry("minuten", 30)
                .containsEntry("buchungenAnzahl", 1).containsEntry("aktiveBuchungStartZeit", "2026-11-03T13:00");
        assertThat(anzeige.getHeuteGearbeitet("unbekannt")).containsEntry("stunden", 0)
                .containsEntry("aktiveBuchungStartZeit", null);
    }

    @Test
    void urlaubsverfallOhneWarnungIstLeer() {
        when(urlaubsverfallService.pruefeVerfallWarnungByToken(CODE)).thenReturn(Optional.empty());
        assertThat(saldo.getUrlaubsverfallWarnung(CODE)).isEmpty();
        when(urlaubsverfallService.pruefeVerfallWarnungByToken(CODE)).thenReturn(Optional.of(Map.of("resturlaubTage", 5)));
        assertThat(saldo.getUrlaubsverfallWarnung(CODE)).containsEntry("resturlaubTage", 5);
    }
}
