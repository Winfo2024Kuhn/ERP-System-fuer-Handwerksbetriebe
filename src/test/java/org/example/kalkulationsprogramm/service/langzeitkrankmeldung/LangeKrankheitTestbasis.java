package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.BDDMockito.given;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.Feiertag;
import org.example.kalkulationsprogramm.domain.Langzeitkrankmeldung;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MonatsSaldo;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.example.kalkulationsprogramm.domain.ZeitkontoVersion;
import org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung.LangzeitkrankmeldungDto;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.MonatsSaldoRepository;
import org.example.kalkulationsprogramm.service.AntragSperre;
import org.example.kalkulationsprogramm.service.AbwesenheitService;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.example.kalkulationsprogramm.service.GesamtsaldoRechner;
import org.example.kalkulationsprogramm.service.LangzeitkrankmeldungService;
import org.example.kalkulationsprogramm.service.MonatsSaldoBerechnung;
import org.example.kalkulationsprogramm.service.MonatsSaldoService;
import org.example.kalkulationsprogramm.service.MonatsSaldoSperre;
import org.example.kalkulationsprogramm.service.TagesSollService;
import org.example.kalkulationsprogramm.service.UrlaubsantragPush;
import org.example.kalkulationsprogramm.service.UrlaubsantragService;
import org.example.kalkulationsprogramm.service.UrlaubsrueckzugService;
import org.example.kalkulationsprogramm.service.UrlaubskontoService;
import org.example.kalkulationsprogramm.service.UrlaubstageRechner;
import org.example.kalkulationsprogramm.service.UrlaubsverfallEinstellungService;
import org.example.kalkulationsprogramm.service.WerktageRechner;
import org.example.kalkulationsprogramm.service.ZeitkontoKorrekturService;
import org.example.kalkulationsprogramm.service.ZeitkontoService;
import org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/**
 * Gemeinsamer Stand für den Ablauf einer langen Krankheit mit echter Datenbank (H2), echtem Tagessoll und echten
 * Monatssalden. Heute ist Montag, 14.12.2026; Max arbeitet Mo–Fr je 8 Stunden und ist seit Montag, 02.11.2026 krank.
 */
@DataJpaTest(showSql = false)
@Import({ LangzeitkrankmeldungService.class, LangzeitkrankmeldungZusatz.class, KrankheitstageEintragen.class, UrlaubBeiKrankheit.class,
        Krankheitsstunden.class, KrankheitstagZuordnung.class, FestgeschriebeneMonate.class, AttestUndGespraech.class,
        KrankheitVorschlaege.class, UrlaubsantragService.class, AntragSperre.class, UrlaubsrueckzugService.class, AbwesenheitService.class, WerktageRechner.class, TagesSollService.class,
        MonatsSaldoService.class, MonatsSaldoSperre.class, UrlaubskontoService.class, UrlaubstageRechner.class, StellbareUhr.class })
abstract class LangeKrankheitTestbasis {

    static final LocalDate BEGINN = LocalDate.of(2026, 11, 2);
    static final LocalDate HEUTE = LocalDate.of(2026, 12, 14);
    static final BigDecimal ACHT = new BigDecimal("8.00");

    @Autowired TestEntityManager em;
    @Autowired LangzeitkrankmeldungService krankmeldungen;
    @Autowired KrankheitstageEintragen eintragen;
    @Autowired AttestUndGespraech attest;
    @Autowired UrlaubsantragService antraege;
    @Autowired UrlaubsrueckzugService rueckzuege;
    @Autowired AbwesenheitService abwesenheiten;
    @Autowired AbwesenheitRepository tage;
    @Autowired MonatsSaldoRepository salden;
    @MockitoBean MonatsSaldoBerechnung berechnung;
    @MockitoBean FeiertagService feiertage;
    @MockitoBean ZeitkontoService zeitkonto;
    @MockitoBean GesamtsaldoRechner gesamtsaldo;
    @MockitoBean ZeitkontoKorrekturService korrekturen;
    @MockitoBean UrlaubsverfallEinstellungService verfall;
    @MockitoBean UrlaubsantragPush push;
    @MockitoBean AnmeldeCodes anmeldeCodes;

    Mitarbeiter max;

    @BeforeEach
    void grundstand() {
        StellbareUhr.stelleAuf(HEUTE);
        given(verfall.regel()).willReturn(UrlaubsverfallEinstellungService.Verfallsregel.STANDARD);
        given(verfall.uebertragAbJahr()).willReturn(2026);
        given(korrekturen.summiereAktiveUrlaubsKorrekturen(anyLong(), anyInt())).willReturn(BigDecimal.ZERO);
        max = mitarbeiter("Max");
    }

    Mitarbeiter mitarbeiter(String vorname) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname("Mustermann");
        m.setJahresUrlaub(30);
        em.persist(m);
        ZeitkontoVersion v = new ZeitkontoVersion();
        v.setMitarbeiter(m);
        v.setGueltigVon(LocalDate.of(2020, 1, 1));
        v.setMontagStunden(ACHT);
        v.setDienstagStunden(ACHT);
        v.setMittwochStunden(ACHT);
        v.setDonnerstagStunden(ACHT);
        v.setFreitagStunden(ACHT);
        em.persistAndFlush(v);
        given(zeitkonto.versionenImZeitraum(any(), any(), any())).willReturn(List.of(v));
        given(zeitkonto.versionAm(any(), any())).willReturn(java.util.Optional.of(v));
        return m;
    }

    void feiertag(LocalDate... daten) {
        given(feiertage.getFeiertageZwischen(any(), any())).willAnswer(i -> Stream.of(daten)
                .filter(t -> !t.isBefore(i.getArgument(0)) && !t.isAfter(i.getArgument(1))).map(t -> {
                    Feiertag f = new Feiertag();
                    f.setDatum(t);
                    return f;
                }).toList());
    }

    /** Rückgabe: Nummer der Meldung. */
    Long krankSeit(LocalDate beginn) {
        neuLaden();
        return krankmeldungen.anlegen(max.getId(), beginn, null, null).getId();
    }

    Langzeitkrankmeldung meldung(Long id) {
        neuLaden();
        return krankmeldungen.findeMitPhasen(id);
    }

    LangzeitkrankmeldungDto detail(Long id) {
        return krankmeldungen.toDto(meldung(id), true);
    }

    void neuLaden() {
        em.flush();
        em.clear();
    }

    void planerAm(LocalDate tag) {
        StellbareUhr.stelleAuf(tag);
        neuLaden();
        for (Long id : eintragen.offeneMeldungen()) {
            neuLaden();
            eintragen.fortschreiben(id);
        }
        neuLaden();
    }

    void festschreiben(int jahr, int monat) {
        MonatsSaldo s = new MonatsSaldo();
        s.setMitarbeiter(em.find(Mitarbeiter.class, max.getId()));
        s.setJahr(jahr);
        s.setMonat(monat);
        s.setFestgeschrieben(true);
        s.setBerechnetAm(java.time.LocalDateTime.of(2026, 12, 1, 8, 0));
        em.persistAndFlush(s);
    }

    void gestempelt(LocalDate tag, String stunden) {
        Zeitbuchung z = new Zeitbuchung();
        z.setMitarbeiter(em.find(Mitarbeiter.class, max.getId()));
        z.setStartZeit(tag.atTime(7, 0));
        z.setEndeZeit(tag.atTime(12, 0));
        z.setAnzahlInStunden(new BigDecimal(stunden));
        em.persistAndFlush(z);
    }

    Urlaubsantrag genehmigt(Urlaubsantrag.Typ typ, LocalDate von, LocalDate bis) {
        Urlaubsantrag a = offen(typ, von, bis);
        return antraege.approveAntrag(a.getId(), null);
    }

    Urlaubsantrag offen(Urlaubsantrag.Typ typ, LocalDate von, LocalDate bis) {
        neuLaden();
        Urlaubsantrag a = antraege.createAntrag(max.getId(), von, bis, null, typ);
        neuLaden();
        return a;
    }

    BigDecimal resturlaub() {
        neuLaden();
        return antraege.getResturlaub(max.getId(), 2026);
    }

    /** Alle Abwesenheiten von Max als „2026-11-02 KRANKHEIT 8.00“. */
    List<String> kalender(LocalDate von, LocalDate bis) {
        neuLaden();
        return tage.findByMitarbeiterIdAndDatumBetween(max.getId(), von, bis).stream()
                .map(a -> a.getDatum() + " " + a.getTyp() + " " + a.getStunden()).toList();
    }

    /** Wie {@link #kalender}, dazu Notiz und Antrag: So sah der Tag aus. */
    List<String> genau(LocalDate datum) {
        neuLaden();
        return tage.findByMitarbeiterIdAndDatumBetween(max.getId(), datum, datum).stream()
                .map(a -> a.getTyp() + " " + a.getStunden() + " " + a.getNotiz() + " "
                        + (a.getUrlaubsantrag() == null ? "direkt" : a.getUrlaubsantrag().getId())).sorted().toList();
    }

    Abwesenheit tag(LocalDate datum) {
        neuLaden();
        List<Abwesenheit> gefunden = tage.findByMitarbeiterIdAndDatumBetween(max.getId(), datum, datum);
        return gefunden.isEmpty() ? null : gefunden.getFirst();
    }

    static List<LocalDate> werktage(LocalDate von, LocalDate bis) {
        return von.datesUntil(bis.plusDays(1)).filter(WerktageRechner::istMontagBisFreitag).toList();
    }

    static List<String> krank(LocalDate von, LocalDate bis) {
        return werktage(von, bis).stream().map(t -> t + " KRANKHEIT 8.00").toList();
    }
}
