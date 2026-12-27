package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp.KRANKENGELD;
import static org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp.LOHNFORTZAHLUNG;
import static org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp.WIEDEREINGLIEDERUNG;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.service.abwesenheit.FesteUhr;
import org.example.kalkulationsprogramm.service.AntragSperre;
import org.example.kalkulationsprogramm.service.MonatsSaldoSperre;
import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Langzeitkrankmeldung;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhase;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.domain.ZeitkontoVersion;
import org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung.LangzeitkrankmeldungDto;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.service.AbwesenheitService;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.example.kalkulationsprogramm.service.GesamtsaldoRechner;
import org.example.kalkulationsprogramm.service.LangzeitkrankmeldungService;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.TagesSollService;
import org.example.kalkulationsprogramm.service.UrlaubsantragPush;
import org.example.kalkulationsprogramm.service.UrlaubsantragService;
import org.example.kalkulationsprogramm.service.UrlaubskontoService;
import org.example.kalkulationsprogramm.service.WerktageRechner;
import org.example.kalkulationsprogramm.service.ZeitkontoService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Der ganze Weg einer langen Krankheit mit echter Datenbank (H2): umstellen, beenden, wieder öffnen, Phase löschen und
 * die Zuordnung der gebuchten Krankheitstage. Tag 1 = Beginn, Tag 42 = letzter Tag der Lohnfortzahlung.
 */
@DataJpaTest(showSql = false)
@ExtendWith(OutputCaptureExtension.class)
@Import({ LangzeitkrankmeldungService.class, UrlaubsantragService.class, AntragSperre.class, AbwesenheitService.class, WerktageRechner.class,
        KrankheitstagZuordnung.class, UrlaubBeiKrankheit.class, Krankheitsstunden.class,
        FestgeschriebeneMonate.class, MonatsSaldoSperre.class, FesteUhr.class })
public class LangzeitkrankmeldungJpaTest {

    private static final LocalDate BEGINN = LocalDate.of(2025, 10, 1);
    private static final BigDecimal VIER = new BigDecimal("4.00");
    private static final BigDecimal ACHT = new BigDecimal("8.00");

    @Autowired TestEntityManager em;
    @Autowired LangzeitkrankmeldungService service;
    @Autowired UrlaubsantragService antraege;
    @Autowired AbwesenheitService abwesenheiten;
    @Autowired AbwesenheitRepository abwesenheitRepository;
    /** Hier geht es nur um von Hand gebuchte Tage; die automatischen prüft {@link KrankheitstageEintragenJpaTest}. */
    @MockitoBean KrankheitstageEintragen eintragen;
    @MockitoBean LangzeitkrankmeldungZusatz zusatz;
    @MockitoBean FeiertagService feiertage;
    @MockitoBean ZeitkontoService zeitkonto;
    @MockitoBean TagesSollService tagesSoll;
    @MockitoBean MonatsSaldoService monatsSaldo;
    @MockitoBean GesamtsaldoRechner gesamtsaldo;
    @MockitoBean UrlaubskontoService urlaubskonto;
    @MockitoBean UrlaubsantragPush push;
    @MockitoBean AnmeldeCodes anmeldeCodes;

    private Mitarbeiter max;

    @BeforeEach
    void anlegen() {
        max = mitarbeiter("Max");
        ZeitkontoVersion achtStunden = new ZeitkontoVersion();
        achtStunden.setGueltigVon(LocalDate.of(2000, 1, 1));
        achtStunden.setMontagStunden(ACHT);
        achtStunden.setDienstagStunden(ACHT);
        achtStunden.setMittwochStunden(ACHT);
        achtStunden.setDonnerstagStunden(ACHT);
        achtStunden.setFreitagStunden(ACHT);
        achtStunden.setSamstagStunden(ACHT);
        achtStunden.setSonntagStunden(ACHT);
        given(zeitkonto.versionAm(anyLong(), any())).willReturn(Optional.of(achtStunden));
        given(zeitkonto.versionenImZeitraum(anyLong(), any(), any())).willReturn(List.of(achtStunden));
        given(tagesSoll.arbeitsSoll(anyLong(), any())).willReturn(ACHT);
        given(tagesSoll.arbeitsSollJeTag(anyLong(), any(), any())).willAnswer(i -> i.getArgument(1, LocalDate.class)
                .datesUntil(i.getArgument(2, LocalDate.class).plusDays(1)).collect(Collectors.toMap(t -> t, t -> ACHT)));
    }

    private Mitarbeiter mitarbeiter(String vorname) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname("Mustermann");
        return em.persist(m);
    }

    /** Datum des n-ten Krankheitstags. */
    private static LocalDate tag(int n) {
        return BEGINN.plusDays(n - 1L);
    }

    private Long krankSeit(LocalDate beginn) {
        return service.anlegen(max.getId(), beginn, null, null).getId();
    }

    private void phase(Long id, LangzeitkrankmeldungPhaseTyp typ, LocalDate von, LocalDate bis) {
        neuLaden();
        service.phaseHinzufuegen(id, typ, von, bis, typ == WIEDEREINGLIEDERUNG ? VIER : null);
    }

    private void neuLaden() {
        em.flush();
        em.clear();
    }

    /** Phasen aus der Datenbank, je Zeile „TYP von bis“. */
    private List<String> phasen(Long id) {
        neuLaden();
        return service.toDto(service.findeMitPhasen(id), false).getPhasen().stream()
                .map(p -> p.getTyp() + " " + p.getVonDatum() + " " + p.getBisDatum()).toList();
    }

    private static String zeile(LangzeitkrankmeldungPhaseTyp typ, LocalDate von, LocalDate bis) {
        return typ + " " + von + " " + bis;
    }

    private Long letztePhase(Long id) {
        neuLaden();
        return service.toDto(service.findeMitPhasen(id), false).getPhasen().getLast().getId();
    }

    /** Phase, zu der ein gebuchter Krankheitstag zählt; {@code null} = keiner. */
    private LangzeitkrankmeldungPhaseTyp zaehltAls(LocalDate tag) {
        neuLaden();
        Abwesenheit a = abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(max.getId(), tag, tag).getFirst();
        LangzeitkrankmeldungPhase phase = a.getLangzeitkrankmeldungPhase();
        assertThat(a.getLangzeitkrankmeldung() == null).as("Meldung und Phase nur zusammen").isEqualTo(phase == null);
        return phase == null ? null : phase.getTyp();
    }

    private void direktEintragen(LocalDate tag, AbwesenheitsTyp typ) {
        neuLaden();
        abwesenheiten.bucheAbwesenheit(max.getId(), tag, typ, false);
    }

    private void antragGenehmigen(LocalDate von, LocalDate bis) {
        Urlaubsantrag a = new Urlaubsantrag();
        a.setMitarbeiter(em.find(Mitarbeiter.class, max.getId()));
        a.setTyp(Urlaubsantrag.Typ.KRANKHEIT);
        a.setStatus(Urlaubsantrag.Status.OFFEN);
        a.setVonDatum(von);
        a.setBisDatum(bis);
        em.persist(a);
        neuLaden();
        antraege.approveAntrag(a.getId(), null);
    }

    // ==================== Tag 43: umstellen ====================

    @ParameterizedTest
    @CsvSource({ "42,false,LOHNFORTZAHLUNG", "43,true,", "60,true," })
    @DisplayName("Ab Tag 43 ohne Folgephase ist die Umstellung fällig")
    void umstellungFaellig(int heuteIstTag, boolean faellig, LangzeitkrankmeldungPhaseTyp aktuell) {
        Long id = krankSeit(LocalDate.now().minusDays(heuteIstTag - 1L));

        LangzeitkrankmeldungDto dto = service.toDto(service.findeMitPhasen(id), false);

        assertThat(dto.isUmstellungFaellig()).isEqualTo(faellig);
        assertThat(dto.getAktuellePhaseTyp()).isEqualTo(aktuell);
        assertThat(dto.getAktuellePhaseLabel() == null).isEqualTo(aktuell == null);
    }

    @Test
    @DisplayName("Nicht mehr fällig: Krankengeld angelegt, beendet oder zurückgenommen")
    void umstellungErledigt() {
        LocalDate beginn = LocalDate.now().minusDays(42);
        Long id = krankSeit(beginn);
        phase(id, KRANKENGELD, LocalDate.now(), null);
        LangzeitkrankmeldungDto umgestellt = service.toDto(service.findeMitPhasen(id), false);
        assertThat(umgestellt.isUmstellungFaellig()).isFalse();
        assertThat(umgestellt.getAktuellePhaseTyp()).isEqualTo(KRANKENGELD);

        service.phaseLoeschen(id, letztePhase(id));
        assertThat(service.toDto(service.findeMitPhasen(id), false).isUmstellungFaellig()).isTrue();
        service.beenden(id, LocalDate.now());
        assertThat(service.toDto(service.findeMitPhasen(id), false).isUmstellungFaellig()).isFalse();
        service.wiederEroeffnen(id);
        service.abbrechen(id);
        assertThat(service.toDto(service.findeMitPhasen(id), false).isUmstellungFaellig()).isFalse();
    }

    @Test
    @DisplayName("Altbestand mit offener Lohnfortzahlung (früher so wieder geöffnet): nach dem Stichtag ebenfalls fällig")
    void umstellungFaelligBeiOffenerLohnfortzahlung() {
        Long id = krankSeit(LocalDate.now().minusDays(50));
        service.findeMitPhasen(id).getPhasen().getFirst().setBisDatum(null);

        LangzeitkrankmeldungDto dto = service.toDto(service.findeMitPhasen(id), false);

        assertThat(dto.isUmstellungFaellig()).isTrue();
        assertThat(dto.getAktuellePhaseTyp()).isNull();
        assertThat(dto.getAktuellePhaseLabel()).isNull();
    }

    // ==================== Beenden und wieder öffnen ====================

    @ParameterizedTest
    @CsvSource({ "1,1", "20,20", "42,42", "60,42" })
    @DisplayName("Beenden geht an jedem Tag ab Beginn; wieder geöffnet läuft die Lohnfortzahlung bis Tag 42")
    void beendenUndOeffnen(int letzterTag, int lohnBisTag) {
        Long id = krankSeit(BEGINN);
        neuLaden();

        Langzeitkrankmeldung beendet = service.beenden(id, tag(letzterTag));

        assertThat(beendet.getStatus()).isEqualTo(LangzeitkrankmeldungStatus.BEENDET);
        assertThat(beendet.getEnde()).isEqualTo(tag(letzterTag));
        assertThat(phasen(id)).containsExactly(zeile(LOHNFORTZAHLUNG, BEGINN, tag(lohnBisTag)));

        Langzeitkrankmeldung offen = service.wiederEroeffnen(id);

        assertThat(offen.getStatus()).isEqualTo(LangzeitkrankmeldungStatus.LAUFEND);
        assertThat(offen.getEnde()).isNull();
        assertThat(phasen(id)).containsExactly(zeile(LOHNFORTZAHLUNG, BEGINN, tag(42)));
    }

    @Test
    @DisplayName("Vor dem Beginn lässt sich nicht beenden")
    void beendenVorBeginn() {
        Long id = krankSeit(BEGINN);
        assertThatThrownBy(() -> service.beenden(id, BEGINN.minusDays(1))).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Das Ende darf nicht vor dem Beginn liegen.");
    }

    @Test
    @DisplayName("Der letzte Krankheitstag liegt höchstens ein Jahr in der Zukunft (Tippfehler im Jahr)")
    void beendenWeitInDerZukunft() {
        Long id = krankSeit(LocalDate.now());
        LocalDate inEinemJahr = LocalDate.now().plusYears(1);

        assertThatThrownBy(() -> service.beenden(id, inEinemJahr.plusDays(1))).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Der letzte Krankheitstag darf höchstens ein Jahr in der Zukunft liegen. Bitte prüfe das Datum.");
        assertThat(service.beenden(id, inEinemJahr).getEnde()).isEqualTo(inEinemJahr);
    }

    @Test
    @DisplayName("Im Log steht nur die Nummer der Meldung, nie der Mitarbeiter")
    void logOhneMitarbeiter(CapturedOutput log) {
        Long id = krankSeit(BEGINN);
        service.aendern(id, null, null, "Reha beantragt");
        service.beenden(id, tag(20));
        service.wiederEroeffnen(id);
        service.abbrechen(id);

        assertThat(log.getOut().lines().filter(z -> z.contains("Langzeitkrankmeldung " + id + " "))).hasSize(5)
                .noneMatch(z -> z.contains("Mitarbeiter") || z.contains("Reha"));
    }

    @Test
    @DisplayName("Geplante spätere Phasen entfallen beim Beenden, die laufende endet am letzten Krankheitstag")
    void beendenMitGeplantenPhasen() {
        Long id = krankSeit(BEGINN);
        phase(id, KRANKENGELD, tag(43), tag(70));
        phase(id, WIEDEREINGLIEDERUNG, tag(71), tag(90));

        service.beenden(id, tag(60));
        assertThat(phasen(id)).containsExactly(zeile(LOHNFORTZAHLUNG, BEGINN, tag(42)), zeile(KRANKENGELD, tag(43), tag(60)));
        service.wiederEroeffnen(id);
        assertThat(phasen(id)).containsExactly(zeile(LOHNFORTZAHLUNG, BEGINN, tag(42)), zeile(KRANKENGELD, tag(43), null));

        service.beenden(id, tag(20));
        assertThat(phasen(id)).containsExactly(zeile(LOHNFORTZAHLUNG, BEGINN, tag(20)));
        service.wiederEroeffnen(id);
        assertThat(phasen(id)).containsExactly(zeile(LOHNFORTZAHLUNG, BEGINN, tag(42)));
    }

    // ==================== Früher umstellen, Phase löschen ====================

    @ParameterizedTest
    @EnumSource(names = { "KRANKENGELD", "WIEDEREINGLIEDERUNG" })
    @DisplayName("Neue Phase an Tag 30: Lohnfortzahlung endet an Tag 29; gelöscht läuft sie wieder bis Tag 42")
    void frueherUmstellen(LangzeitkrankmeldungPhaseTyp typ) {
        Long id = krankSeit(BEGINN);
        phase(id, typ, tag(30), null);

        assertThat(phasen(id)).containsExactly(zeile(LOHNFORTZAHLUNG, BEGINN, tag(29)), zeile(typ, tag(30), null));
        assertThat(service.findeMitPhasen(id).getLohnfortzahlungBis()).isEqualTo(tag(42));

        service.phaseLoeschen(id, letztePhase(id));
        assertThat(phasen(id)).containsExactly(zeile(LOHNFORTZAHLUNG, BEGINN, tag(42)));
    }

    @Test
    @DisplayName("Wiedereingliederung mitten im Krankengeld; gelöscht ist jeweils die Phase davor wieder offen")
    void stufenplanLoeschen() {
        Long id = krankSeit(BEGINN);
        phase(id, KRANKENGELD, tag(43), tag(80));
        phase(id, WIEDEREINGLIEDERUNG, tag(60), tag(66));
        phase(id, WIEDEREINGLIEDERUNG, tag(67), tag(73));
        assertThat(phasen(id)).hasSize(4).contains(zeile(KRANKENGELD, tag(43), tag(59)));

        service.phaseLoeschen(id, letztePhase(id));
        assertThat(phasen(id)).hasSize(3).contains(zeile(WIEDEREINGLIEDERUNG, tag(60), null));
        service.phaseLoeschen(id, letztePhase(id));
        assertThat(phasen(id)).containsExactly(zeile(LOHNFORTZAHLUNG, BEGINN, tag(42)), zeile(KRANKENGELD, tag(43), null));
    }

    @Test
    @DisplayName("Bei einer beendeten Meldung ändert Löschen das Ende der Phase davor nicht")
    void loeschenBeiBeendeter() {
        Long id = krankSeit(BEGINN);
        phase(id, KRANKENGELD, tag(30), null);
        service.beenden(id, tag(35));

        service.phaseLoeschen(id, letztePhase(id));

        assertThat(phasen(id)).containsExactly(zeile(LOHNFORTZAHLUNG, BEGINN, tag(29)));
    }

    @ParameterizedTest
    @CsvSource({ "43,50,überlappen", "40,50,überlappen", "40,,letzte Phase", "44,,überlappen" })
    @DisplayName("Echte Überschneidung (Beginn vor oder am Beginn der letzten Phase) und Lücke bleiben verboten")
    void ueberschneidung(int vonTag, Integer bisTag, String meldung) {
        Long id = krankSeit(BEGINN);
        phase(id, KRANKENGELD, tag(43), tag(80));
        LocalDate bis = bisTag == null ? null : tag(bisTag);
        if (vonTag == 44) {
            // Zweite Phase am selben Tag wie die inzwischen letzte.
            phase(id, KRANKENGELD, tag(44), tag(80));
        }
        assertThatThrownBy(() -> phase(id, KRANKENGELD, tag(vonTag), bis)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining(meldung);
    }

    // ==================== Zuordnung der Krankheitstage ====================

    @Test
    @DisplayName("Direkt eingetragene Krankheitstage zählen sofort zur Phase des Tages, Urlaub nie")
    void direktEingetragen() {
        Long id = krankSeit(BEGINN);
        phase(id, KRANKENGELD, tag(43), null);
        for (int n : List.of(2, 42, 43, 48)) direktEintragen(tag(n), AbwesenheitsTyp.KRANKHEIT);
        direktEintragen(tag(49), AbwesenheitsTyp.URLAUB);
        direktEintragen(BEGINN.minusDays(1), AbwesenheitsTyp.KRANKHEIT);

        assertThat(zaehltAls(tag(2))).isEqualTo(LOHNFORTZAHLUNG);
        assertThat(zaehltAls(tag(42))).isEqualTo(LOHNFORTZAHLUNG);
        assertThat(zaehltAls(tag(43))).isEqualTo(KRANKENGELD);
        assertThat(zaehltAls(tag(48))).isEqualTo(KRANKENGELD);
        assertThat(zaehltAls(tag(49))).isNull();
        assertThat(zaehltAls(BEGINN.minusDays(1))).isNull();
    }

    @ParameterizedTest
    @CsvSource({ "false", "true" })
    @DisplayName("Genehmigter Antrag über den Phasenwechsel: jeder Tag zählt zu seiner Phase, auch beim Geschäftsführer")
    void antragUeberPhasenwechsel(boolean geschaeftsfuehrer) {
        max.setIstGeschaeftsfuehrer(geschaeftsfuehrer);
        Long id = krankSeit(BEGINN);
        phase(id, KRANKENGELD, tag(43), null);

        antragGenehmigen(tag(41), tag(45));

        assertThat(zaehltAls(tag(42))).isEqualTo(LOHNFORTZAHLUNG);
        assertThat(zaehltAls(tag(43))).isEqualTo(KRANKENGELD);
        assertThat(zaehltAls(tag(45))).isEqualTo(KRANKENGELD);
    }

    @Test
    @DisplayName("Geschäftsführer trägt sich selbst krank ein: gleich gebucht und gleich zugeordnet")
    void geschaeftsfuehrerSelbst() {
        max.setIstGeschaeftsfuehrer(true);
        krankSeit(BEGINN);
        neuLaden();

        antraege.createAntrag(max.getId(), tag(2), tag(2), null, Urlaubsantrag.Typ.KRANKHEIT);

        assertThat(zaehltAls(tag(2))).isEqualTo(LOHNFORTZAHLUNG);
    }

    @Test
    @DisplayName("Zurückgenommene Meldung und Krankheit eines Kollegen zählen nicht")
    void nichtZuordnen() {
        service.abbrechen(krankSeit(BEGINN));
        service.anlegen(mitarbeiter("Erika").getId(), BEGINN, null, null);

        direktEintragen(tag(5), AbwesenheitsTyp.KRANKHEIT);

        assertThat(zaehltAls(tag(5))).isNull();
    }

    @Test
    @DisplayName("Schon gebuchte Krankheitstage in der Zukunft werden beim Speichern der Meldung mit zugeordnet")
    void zukuenftigeTage() {
        LocalDate heute = LocalDate.now();
        for (int n : List.of(10, 41, 42, 300)) direktEintragen(heute.plusDays(n), AbwesenheitsTyp.KRANKHEIT);

        Long id = krankSeit(heute);
        assertThat(zaehltAls(heute.plusDays(41))).isEqualTo(LOHNFORTZAHLUNG);
        assertThat(zaehltAls(heute.plusDays(42))).isNull();
        clearInvocations(monatsSaldo);
        phase(id, KRANKENGELD, heute.plusDays(42), null);

        assertThat(zaehltAls(heute.plusDays(10))).isEqualTo(LOHNFORTZAHLUNG);
        assertThat(zaehltAls(heute.plusDays(42))).isEqualTo(KRANKENGELD);
        assertThat(zaehltAls(heute.plusDays(300))).isEqualTo(KRANKENGELD);
        verifyNeuGerechnet(YearMonth.from(heute));
        verifyNeuGerechnet(YearMonth.from(heute.plusDays(300)));
    }

    @Test
    @DisplayName("Nach dem Beenden sind spätere Tage gelöst, wieder geöffnet zählen sie wieder; ihre Monate rechnen neu")
    void beendenLoestSpaetereTage() {
        Long id = krankSeit(BEGINN);
        phase(id, KRANKENGELD, tag(43), null);
        for (int n : List.of(10, 50, 100)) direktEintragen(tag(n), AbwesenheitsTyp.KRANKHEIT);
        neuLaden();
        clearInvocations(monatsSaldo);

        service.beenden(id, tag(50));

        assertThat(zaehltAls(tag(10))).isEqualTo(LOHNFORTZAHLUNG);
        assertThat(zaehltAls(tag(50))).isEqualTo(KRANKENGELD);
        assertThat(zaehltAls(tag(100))).isNull();
        verifyNeuGerechnet(YearMonth.from(tag(100)));
        // Auch Monate ohne Krankheitstag: Eine entfallene Wiedereingliederung ändert dort das Tagessoll.
        verifyNeuGerechnet(YearMonth.now());

        service.wiederEroeffnen(id);
        assertThat(zaehltAls(tag(100))).isEqualTo(KRANKENGELD);
    }

    @Test
    @DisplayName("Phase gelöscht: ihre Tage zählen zur Phase davor oder zu keiner, auch die Meldung ist dann gelöst")
    void phaseLoeschenOrdnetNeuZu() {
        Long id = krankSeit(BEGINN);
        phase(id, KRANKENGELD, tag(30), null);
        direktEintragen(tag(35), AbwesenheitsTyp.KRANKHEIT);
        direktEintragen(tag(50), AbwesenheitsTyp.KRANKHEIT);
        assertThat(zaehltAls(tag(35))).isEqualTo(KRANKENGELD);

        service.phaseLoeschen(id, letztePhase(id));

        assertThat(zaehltAls(tag(35))).isEqualTo(LOHNFORTZAHLUNG);
        assertThat(zaehltAls(tag(50))).isNull();
    }

    @Test
    @DisplayName("Beginn verschoben: gebuchte Tage folgen der Phase; ein Beginn nach dem Phasenbeginn ist nicht erlaubt")
    void beginnVerschieben() {
        Long id = krankSeit(BEGINN);
        LocalDate davor = BEGINN.minusDays(3);
        direktEintragen(davor, AbwesenheitsTyp.KRANKHEIT);
        direktEintragen(tag(2), AbwesenheitsTyp.KRANKHEIT);

        // Früher: Die Lohnfortzahlung zieht nicht von selbst mit, der Tag davor zählt erst mit ihr.
        service.aendern(id, davor, null, null);
        assertThat(zaehltAls(davor)).isNull();
        assertThat(zaehltAls(tag(2))).isEqualTo(LOHNFORTZAHLUNG);
        service.phaseAendern(id, letztePhase(id), LOHNFORTZAHLUNG, davor, tag(42), null);
        assertThat(zaehltAls(davor)).isEqualTo(LOHNFORTZAHLUNG);

        // Später: erst die Phase, dann der Beginn. Der Tag davor ist danach gelöst.
        service.phaseAendern(id, letztePhase(id), LOHNFORTZAHLUNG, tag(2), tag(42), null);
        service.aendern(id, tag(2), null, null);
        assertThat(zaehltAls(davor)).isNull();
        assertThat(zaehltAls(tag(2))).isEqualTo(LOHNFORTZAHLUNG);
        assertThatThrownBy(() -> service.aendern(id, tag(3), null, null)).isInstanceOf(IllegalStateException.class)
                .hasMessage("Eine Phase darf nicht vor dem Beginn der Krankmeldung liegen.");
    }

    @Test
    @DisplayName("Speichern einer Meldung lässt Tage einer späteren Meldung desselben Mitarbeiters in Ruhe")
    void andereMeldungBleibt() {
        Long erste = krankSeit(BEGINN);
        direktEintragen(tag(5), AbwesenheitsTyp.KRANKHEIT);
        service.beenden(erste, tag(20));
        Long zweite = krankSeit(tag(100));
        direktEintragen(tag(101), AbwesenheitsTyp.KRANKHEIT);
        neuLaden();

        service.aendern(erste, null, null, "Reha beantragt");

        assertThat(zaehltAls(tag(5))).isEqualTo(LOHNFORTZAHLUNG);
        assertThat(zaehltAls(tag(101))).isEqualTo(LOHNFORTZAHLUNG);
        assertThat(abwesenheitRepository.findByMitarbeiterIdAndDatumBetween(max.getId(), tag(101), tag(101)).getFirst()
                .getLangzeitkrankmeldung().getId()).isEqualTo(zweite);

        service.abbrechen(zweite);
        assertThat(zaehltAls(tag(101))).isNull();
        assertThat(zaehltAls(tag(5))).isEqualTo(LOHNFORTZAHLUNG);
    }

    private void verifyNeuGerechnet(YearMonth monat) {
        verify(monatsSaldo).invalidiereMonat(max.getId(), monat.getYear(), monat.getMonthValue());
    }
}
