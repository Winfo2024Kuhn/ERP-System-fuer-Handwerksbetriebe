package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.SvSatz;
import org.example.kalkulationsprogramm.domain.SvSatzTyp;
import org.example.kalkulationsprogramm.domain.ZeitkontoVersion;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.ArbeitsgangRepository;
import org.example.kalkulationsprogramm.repository.ArbeitsgangStundensatzRepository;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.LangzeitkrankmeldungPhaseRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterStundenlohnRepository;
import org.example.kalkulationsprogramm.repository.SvSatzRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.repository.ZeitkontoVersionRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.service.verrechnungslohn.BwaGemeinkostenQuelle;
import org.example.kalkulationsprogramm.service.verrechnungslohn.GemeinkostenZusammenstellung;
import org.example.kalkulationsprogramm.service.verrechnungslohn.MitarbeiterJahrLader;
import org.example.kalkulationsprogramm.service.verrechnungslohn.StundensatzEinstellungenService;
import org.example.kalkulationsprogramm.service.verrechnungslohn.VerrechnungslohnGemeinkostenBlock;
import org.example.kalkulationsprogramm.service.verrechnungslohn.VerrechnungslohnLohnBlock;
import org.example.kalkulationsprogramm.service.verrechnungslohn.VerrechnungslohnStundenBlock;
import org.junit.jupiter.api.BeforeEach;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Gemeinsamer Aufbau der Verrechnungslohn-Tests: alle Repositories als Mocks, der echte
 * {@link VerrechnungslohnService} mit seinen Bausteinen und die Standard-Antworten (keine Personen,
 * keine Anteile, keine Feiertage, kein BG-Satz). Die Testklassen je Thema erben davon.
 *
 * Pure Mockito; alle Mitarbeiter sind Dummy-Daten ("Max Mustermann", "Erika Musterfrau").
 */
abstract class VerrechnungslohnTestAufbau {

    // ==================== Gemeinsamer Aufbau ====================

    protected MitarbeiterRepository mitarbeiterRepository;
    protected MitarbeiterStundenlohnRepository stundenlohnRepository;
    protected LohnabrechnungRepository lohnabrechnungRepository;
    protected ZeitbuchungRepository zeitbuchungRepository;
    protected ZeitkontoVersionRepository zeitkontoVersionRepository;
    protected AbwesenheitRepository abwesenheitRepository;
    protected FeiertagService feiertagService;
    protected SvSatzRepository svSatzRepository;
    protected FirmeninformationRepository firmeninformationRepository;
    protected LieferantDokumentProjektAnteilRepository anteilRepository;
    protected ArbeitsgangRepository arbeitsgangRepository;
    protected ArbeitsgangStundensatzRepository stundensatzRepository;
    protected BelegRepository belegRepository;
    protected BelegKostenstellenAnteilRepository belegKostenstellenAnteilRepository;
    protected LangzeitkrankmeldungPhaseRepository phaseRepository;
    protected KostenstelleRepository kostenstelleRepository;
    protected BwaGemeinkostenQuelle bwaQuelle;
    protected StundensatzEinstellungenService einstellungen;

    protected org.example.kalkulationsprogramm.repository.BgBeitragsbescheidRepository bgBescheidRepository;

    protected VerrechnungslohnService service;

    /** Gespeicherte Einstellungen des Jahres: interne Quote in Prozent, sonst Standardwerte. */
    protected void stand(int interneQuoteProzent) {
        when(einstellungen.lade(anyInt())).thenReturn(new StundensatzEinstellungenService.Stand(interneQuoteProzent,
                new BigDecimal("20.00"), BigDecimal.ZERO, false, Map.of(), Map.of(), List.of()));
    }

    @BeforeEach
    void setUp() {
        mitarbeiterRepository = mock(MitarbeiterRepository.class);
        stundenlohnRepository = mock(MitarbeiterStundenlohnRepository.class);
        lohnabrechnungRepository = mock(LohnabrechnungRepository.class);
        zeitbuchungRepository = mock(ZeitbuchungRepository.class);
        zeitkontoVersionRepository = mock(ZeitkontoVersionRepository.class);
        abwesenheitRepository = mock(AbwesenheitRepository.class);
        feiertagService = mock(FeiertagService.class);
        svSatzRepository = mock(SvSatzRepository.class);
        firmeninformationRepository = mock(FirmeninformationRepository.class);
        bgBescheidRepository = mock(org.example.kalkulationsprogramm.repository.BgBeitragsbescheidRepository.class);
        anteilRepository = mock(LieferantDokumentProjektAnteilRepository.class);
        arbeitsgangRepository = mock(ArbeitsgangRepository.class);
        stundensatzRepository = mock(ArbeitsgangStundensatzRepository.class);
        belegRepository = mock(BelegRepository.class);
        when(belegRepository.findValidierteFixkostenBelegeImZeitraum(any(), any()))
                .thenReturn(Collections.emptyList());
        belegKostenstellenAnteilRepository = mock(BelegKostenstellenAnteilRepository.class);
        when(belegKostenstellenAnteilRepository.findAll()).thenReturn(Collections.emptyList());
        phaseRepository = mock(LangzeitkrankmeldungPhaseRepository.class);

        kostenstelleRepository = mock(KostenstelleRepository.class);
        bwaQuelle = mock(BwaGemeinkostenQuelle.class);
        when(bwaQuelle.fuerJahr(anyInt())).thenReturn(Optional.empty());
        einstellungen = mock(StundensatzEinstellungenService.class);
        stand(5);

        service = new VerrechnungslohnService(
                new MitarbeiterJahrLader(mitarbeiterRepository, zeitkontoVersionRepository, phaseRepository),
                new VerrechnungslohnLohnBlock(stundenlohnRepository, lohnabrechnungRepository,
                        new org.example.kalkulationsprogramm.service.lohn.LohnnebenkostenSaetzeLader(svSatzRepository,
                                new org.example.kalkulationsprogramm.service.bgbescheid.BgSatzRegelLader(
                                        bgBescheidRepository, firmeninformationRepository)),
                        new org.example.kalkulationsprogramm.service.lohn.MitarbeiterMonatslohn(
                                mock(org.example.kalkulationsprogramm.service.lohn.MinijobGrenzeService.class),
                                java.time.Clock.systemDefaultZone())),
                new VerrechnungslohnStundenBlock(abwesenheitRepository, zeitbuchungRepository, feiertagService),
                new GemeinkostenZusammenstellung(bwaQuelle, new VerrechnungslohnGemeinkostenBlock(anteilRepository,
                        belegRepository, belegKostenstellenAnteilRepository, kostenstelleRepository),
                        mock(org.example.kalkulationsprogramm.service.festekosten.FesteKostenJeMonat.class)),
                einstellungen,
                new org.example.kalkulationsprogramm.service.verrechnungslohn.ArbeitsgangSaetze(
                        arbeitsgangRepository, stundensatzRepository)
        );

        // Defaults: keine Personen, keine Anteile, keine Feiertage, kein BG-Satz.
        when(mitarbeiterRepository.findByAktivTrue()).thenReturn(Collections.emptyList());
        when(anteilRepository.findAktiveFixkostenAnteileImJahr(anyInt())).thenReturn(Collections.emptyList());
        when(arbeitsgangRepository.findAll()).thenReturn(Collections.emptyList());
        when(feiertagService.getFeiertageForJahr(anyInt())).thenReturn(Collections.emptyList());
        when(firmeninformationRepository.findById(1L)).thenReturn(Optional.empty());
        when(svSatzRepository.findFirstBySatzTypAndGueltigAbLessThanEqualOrderByGueltigAbDesc(any(SvSatzTyp.class), any(LocalDate.class)))
                .thenReturn(Optional.empty());
        // Ohne Langzeitkrankmeldung keine Phasen -- damit bleiben alle vorhandenen
        // Zahlen unveraendert (Task 13, Verhaltensaenderung 3 aus dem Plan).
        when(phaseRepository.findImZeitraum(any(), any(), any())).thenReturn(Collections.emptyList());
    }

    // ==================== Helpers ====================

    protected static Mitarbeiter mitarbeiter(Long id, String vorname, String nachname) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(id);
        m.setVorname(vorname);
        m.setNachname(nachname);
        m.setAktiv(true);
        return m;
    }

    protected static Abteilung abteilung(Long id, String name) {
        Abteilung a = new Abteilung();
        a.setId(id);
        a.setName(name);
        return a;
    }

    protected static ZeitkontoVersion zeitkontoFuer(Mitarbeiter ma) {
        ZeitkontoVersion zk = new ZeitkontoVersion();
        zk.setMitarbeiter(ma);
        zk.setGueltigVon(LocalDate.of(1000, 1, 1));
        zk.setMontagStunden(new BigDecimal("8.00"));
        zk.setDienstagStunden(new BigDecimal("8.00"));
        zk.setMittwochStunden(new BigDecimal("8.00"));
        zk.setDonnerstagStunden(new BigDecimal("8.00"));
        zk.setFreitagStunden(new BigDecimal("8.00"));
        zk.setSamstagStunden(new BigDecimal("0.00"));
        zk.setSonntagStunden(new BigDecimal("0.00"));
        return zk;
    }

    protected void sv(SvSatzTyp typ, String prozent) {
        SvSatz s = new SvSatz();
        s.setSatzTyp(typ);
        s.setProzent(new BigDecimal(prozent));
        s.setGueltigAb(LocalDate.of(2020, 1, 1));
        when(svSatzRepository.findFirstBySatzTypAndGueltigAbLessThanEqualOrderByGueltigAbDesc(eq(typ), any(LocalDate.class)))
                .thenReturn(Optional.of(s));
    }
}
