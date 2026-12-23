package org.example.kalkulationsprogramm.service.nummern;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.NummernBereich;
import org.example.kalkulationsprogramm.domain.NummernKundenzahl;
import org.example.kalkulationsprogramm.domain.NummernProtokoll;
import org.example.kalkulationsprogramm.domain.NummernRegel;
import org.example.kalkulationsprogramm.domain.NummernZaehler;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentAuditRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.NummernKundenzahlRepository;
import org.example.kalkulationsprogramm.repository.NummernProtokollRepository;
import org.example.kalkulationsprogramm.repository.NummernRegelRepository;
import org.example.kalkulationsprogramm.repository.NummernZaehlerRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.mockito.quality.Strictness;

/**
 * Echte Nummernvergabe mit Tabellen im Speicher: Regeln, Zähler und Kundenzahlen verhalten sich wie in
 * der Datenbank, nur ohne Gleichzeitigkeit (die prüft {@code DatenbankKompatibilitaetNummernTest}).
 */
public final class TestNummern {

    private final Map<NummernBereich, NummernRegel> regeln = new EnumMap<>(NummernBereich.class);
    private final Map<String, NummernZaehler> zaehler = new HashMap<>();
    private final Map<String, Long> kundenzahlen = new HashMap<>();
    /** Auftragsnummer → Kunde, wie in der Tabelle {@code projekt}. */
    private final Map<String, Long> auftraege = new HashMap<>();
    final List<NummernProtokoll> protokoll = new ArrayList<>();
    private LocalDate heute = LocalDate.of(2026, 12, 23);

    final NummernRegelRepository regelRepository = stumm(NummernRegelRepository.class);
    final NummernZaehlerRepository zaehlerRepository = stumm(NummernZaehlerRepository.class);
    final NummernKundenzahlRepository kundenzahlRepository = stumm(NummernKundenzahlRepository.class);
    final NummernProtokollRepository protokollRepository = stumm(NummernProtokollRepository.class);
    final ProjektRepository projektRepository;
    final AusgangsGeschaeftsDokumentRepository dokumentRepository;
    final AusgangsGeschaeftsDokumentAuditRepository auditRepository = stumm(AusgangsGeschaeftsDokumentAuditRepository.class);
    final AnfrageRepository anfrageRepository;

    public final StandardAuftragsnummer standard;
    public final AuftragsNummern auftraegeNummern;
    public final DokumentNummern dokumentNummern;
    public final AnfrageNummern anfrageNummern;
    public final NummernEinstellungen einstellungen;
    public final NummernBeschreibung beschreibung;

    public TestNummern() {
        this(stumm(ProjektRepository.class), stumm(AusgangsGeschaeftsDokumentRepository.class), stumm(AnfrageRepository.class));
        when(projektRepository.existsByAuftragsnummer(anyString())).thenAnswer(i -> auftraege.containsKey(i.<String>getArgument(0)));
        when(projektRepository.findAuftragsnummernByPrefix(anyString())).thenAnswer(i -> nummern(i.getArgument(0), null));
        when(projektRepository.findAuftragsnummernByYearPrefix(anyString())).thenAnswer(i -> nummern(i.getArgument(0), null));
        when(projektRepository.findAuftragsnummernByKundeAndYearPrefix(anyLong(), anyString()))
                .thenAnswer(i -> nummern(i.getArgument(1), i.getArgument(0)));
    }

    public TestNummern(ProjektRepository projektRepository, AusgangsGeschaeftsDokumentRepository dokumentRepository,
            AnfrageRepository anfrageRepository) {
        this.projektRepository = projektRepository;
        this.dokumentRepository = dokumentRepository;
        this.anfrageRepository = anfrageRepository;
        tabellen();
        Clock uhr = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneId.of("Europe/Berlin");
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return heute.atTime(12, 0).atZone(getZone()).toInstant();
            }
        };
        NummernRegeln geltende = new NummernRegeln(regelRepository);
        AuftragsnummernBestand bestand = new AuftragsnummernBestand(projektRepository);
        KundenzahlImJahr kundenzahl = new KundenzahlImJahr(kundenzahlRepository, regelRepository, bestand);
        MusterNummern muster = new MusterNummern(zaehlerRepository, kundenzahl, bestand);
        VergebeneNummern vergebene = new VergebeneNummern(projektRepository, dokumentRepository, auditRepository, anfrageRepository);
        this.standard = new StandardAuftragsnummer(projektRepository, bestand, kundenzahlRepository, zaehlerRepository);
        this.beschreibung = new NummernBeschreibung(geltende, protokollRepository);
        this.auftraegeNummern = new AuftragsNummern(geltende, muster, vergebene, standard, uhr);
        this.dokumentNummern = new DokumentNummern(geltende, muster, vergebene, dokumentRepository, uhr);
        this.anfrageNummern = new AnfrageNummern(geltende, muster, vergebene, anfrageRepository, uhr);
        this.einstellungen = new NummernEinstellungen(regelRepository, zaehlerRepository, protokollRepository,
                new NummernBeispiele(muster, kundenzahl, vergebene), uhr);
    }

    /** Ausgeliefertes Verhalten für Tests, die nur irgendeine Dokumentnummer brauchen; Datum ist heute. */
    public static DokumentNummern dokumente(AusgangsGeschaeftsDokumentRepository dokumentRepository) {
        return new TestNummern(stumm(ProjektRepository.class), dokumentRepository, stumm(AnfrageRepository.class))
                .heute(LocalDate.now()).dokumentNummern;
    }

    public static AuftragsNummern auftraege(ProjektRepository projektRepository) {
        return new TestNummern(projektRepository, stumm(AusgangsGeschaeftsDokumentRepository.class),
                stumm(AnfrageRepository.class)).auftraegeNummern;
    }

    public static AnfrageNummern anfragen(AnfrageRepository anfrageRepository) {
        return new TestNummern(stumm(ProjektRepository.class), stumm(AusgangsGeschaeftsDokumentRepository.class),
                anfrageRepository).anfrageNummern;
    }

    public TestNummern heute(LocalDate tag) {
        heute = tag;
        return this;
    }

    public TestNummern regel(NummernRegelWerte werte) {
        NummernRegel regel = new NummernRegel();
        NummernRegeln.uebernimm(regel, werte);
        regeln.put(werte.bereich(), regel);
        return this;
    }

    /** Änderung an den Einstellungen, wie sie im Protokoll steht. */
    public TestNummern protokolliert(NummernProtokoll eintrag) {
        protokoll.add(eintrag);
        return this;
    }

    /** Auftrag wie gespeichert, danach ist die Nummer vergeben. */
    String auftrag(String nummer, long kundeId) {
        if (auftraege.putIfAbsent(nummer, kundeId) != null) {
            throw new IllegalStateException("Doppelte Auftragsnummer: " + nummer);
        }
        return nummer;
    }

    private List<String> nummern(String anfang, Long kundeId) {
        return auftraege.entrySet().stream()
                .filter(e -> e.getKey().startsWith(anfang) && (kundeId == null || Objects.equals(e.getValue(), kundeId)))
                .map(Map.Entry::getKey).sorted(Comparator.reverseOrder()).toList();
    }

    private void tabellen() {
        when(regelRepository.findById(any())).thenAnswer(i -> Optional.ofNullable(regeln.get(i.<NummernBereich>getArgument(0))));
        when(regelRepository.sperre(any())).thenAnswer(i -> Optional.ofNullable(regeln.get(i.<NummernBereich>getArgument(0))));
        when(regelRepository.save(any())).thenAnswer(i -> {
            NummernRegel regel = i.getArgument(0);
            regeln.put(regel.getBereich(), regel);
            return regel;
        });
        when(protokollRepository.save(any())).thenAnswer(i -> {
            protokoll.add(i.getArgument(0));
            return i.getArgument(0);
        });
        when(protokollRepository.findAllByOrderByIdAsc()).thenAnswer(i -> List.copyOf(protokoll));
        when(zaehlerRepository.sperreOderLegeAn(any(), anyString(), anyLong(), anyLong())).thenAnswer(i ->
                zaehler.computeIfAbsent(i.getArgument(0) + "|" + i.getArgument(1) + "|" + i.getArgument(2), k -> {
                    NummernZaehler neu = new NummernZaehler();
                    neu.setBereich(i.getArgument(0));
                    neu.setZeitraum(i.getArgument(1));
                    neu.setKundeId(i.getArgument(2));
                    neu.setNaechste(i.getArgument(3));
                    return neu;
                }));
        when(zaehlerRepository.findeStand(any(), anyString(), anyLong())).thenAnswer(i -> Optional
                .ofNullable(zaehler.get(i.getArgument(0) + "|" + i.getArgument(1) + "|" + i.getArgument(2)))
                .map(z -> new NummernZaehlerRepository.Stand(z.getNaechste(), z.getHoechsteVergebene())));
        when(kundenzahlRepository.findeZahl(any(), anyInt(), anyLong())).thenAnswer(i ->
                Optional.ofNullable(kundenzahlen.get(i.getArgument(0) + "|" + i.getArgument(1) + "|" + i.getArgument(2))));
        when(kundenzahlRepository.findeHoechste(any(), anyInt())).thenAnswer(i -> kundenzahlen.entrySet().stream()
                .filter(e -> e.getKey().startsWith(i.getArgument(0) + "|" + i.getArgument(1) + "|"))
                .map(Map.Entry::getValue).max(Comparator.naturalOrder()));
        when(kundenzahlRepository.saveAndFlush(any())).thenAnswer(i -> {
            NummernKundenzahl neu = i.getArgument(0);
            kundenzahlen.put(neu.getBereich() + "|" + neu.getJahr() + "|" + neu.getKundeId(), neu.getZahl());
            return neu;
        });
    }

    private static <M> M stumm(Class<M> art) {
        return mock(art, withSettings().strictness(Strictness.LENIENT));
    }
}
