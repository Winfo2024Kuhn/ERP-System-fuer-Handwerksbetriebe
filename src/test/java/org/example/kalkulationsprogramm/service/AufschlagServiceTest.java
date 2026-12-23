package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.Artikel;
import org.example.kalkulationsprogramm.domain.Kategorie;
import org.example.kalkulationsprogramm.repository.KategorieAufschlagZeile;
import org.example.kalkulationsprogramm.repository.KategorieRepository;
import org.example.kalkulationsprogramm.service.AufschlagService.Aenderungen;
import org.example.kalkulationsprogramm.service.AufschlagService.AllgemeinAenderung;
import org.example.kalkulationsprogramm.service.AufschlagService.KategorieAenderung;
import org.example.kalkulationsprogramm.service.AufschlagService.KategorieZeile;
import org.example.kalkulationsprogramm.service.AufschlagService.Quelle;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class AufschlagServiceTest {

    private final SystemSettingsService einstellungen = mock(SystemSettingsService.class);
    private final KategorieRepository kategorien = mock(KategorieRepository.class);
    private final Map<String, String> gespeichert = new HashMap<>();
    private AufschlagService service;

    private static Kategorie kategorie(int id, String name, Kategorie eltern, String prozent) {
        Kategorie k = new Kategorie();
        k.setId(id);
        k.setBeschreibung(name);
        k.setParentKategorie(eltern);
        k.setVerkaufsaufschlagProzent(prozent == null ? null : new BigDecimal(prozent));
        return k;
    }

    private static Artikel artikel(Kategorie k, String prozent) {
        Artikel a = new Artikel();
        a.setKategorie(k);
        a.setVerkaufsaufschlagProzent(prozent == null ? null : new BigDecimal(prozent));
        return a;
    }

    @BeforeEach
    void setUp() {
        when(einstellungen.get(anyString(), any())).thenAnswer(a -> gespeichert.getOrDefault(a.<String>getArgument(0), a.getArgument(1)));
        doAnswer(a -> { gespeichert.put(a.getArgument(0), a.getArgument(1)); return null; }).when(einstellungen).save(anyString(), any(), any());
        service = new AufschlagService(einstellungen, kategorien);
    }

    @Test
    void dasGenauereGewinnt_ArtikelVorKategorieVorAllgemein() {
        Kategorie rohre = kategorie(1, "Rohre", null, "30");
        gespeichert.put(AufschlagService.ALLGEMEIN_SCHLUESSEL, "20.00");

        var amArtikel = service.wirksamer(artikel(rohre, "45"));
        var ausKategorie = service.wirksamer(artikel(rohre, null));
        var allgemein = service.wirksamer(artikel(kategorie(2, "Bleche", null, null), null));

        assertThat(amArtikel.quelle()).isEqualTo(Quelle.ARTIKEL);
        assertThat(amArtikel.prozent()).isEqualByComparingTo("45");
        assertThat(ausKategorie.quelle()).isEqualTo(Quelle.KATEGORIE);
        assertThat(ausKategorie.prozent()).isEqualByComparingTo("30");
        assertThat(ausKategorie.quellenName()).isEqualTo("Rohre");
        assertThat(allgemein.quelle()).isEqualTo(Quelle.ALLGEMEIN);
        assertThat(allgemein.prozent()).isEqualByComparingTo("20");
    }

    @Test
    void eineUnterkategorieErbtVonDerNaechstenOberkategorieMitAufschlag() {
        Kategorie stahl = kategorie(1, "Stahl", null, "25");
        Kategorie rohre = kategorie(2, "Rohre", stahl, null);
        Kategorie quadrat = kategorie(3, "Quadratrohre", rohre, null);
        Kategorie eigener = kategorie(4, "Sonderrohre", rohre, "0");

        var geerbt = service.wirksamer(artikel(quadrat, null));
        var nullProzent = service.wirksamer(artikel(eigener, null));

        assertThat(geerbt.quelle()).isEqualTo(Quelle.KATEGORIE);
        assertThat(geerbt.quellenName()).as("kommt von Stahl, nicht von Rohre").isEqualTo("Stahl");
        assertThat(nullProzent.prozent()).as("0 Prozent ist ein eigener Wert und kein „nicht eingestellt“").isEqualByComparingTo("0");
        assertThat(nullProzent.quellenName()).isEqualTo("Sonderrohre");
    }

    @Test
    void ohneJedenAufschlagGibtEsKeinenUndEinZyklusHaengtNicht() {
        assertThat(service.wirksamer(artikel(null, null)).quelle()).isEqualTo(Quelle.KEINER);
        assertThat(service.wirksamer(null).quelle()).isEqualTo(Quelle.KEINER);
        gespeichert.put(AufschlagService.ALLGEMEIN_SCHLUESSEL, "kaputt");
        Kategorie a = kategorie(1, "A", null, null);
        Kategorie b = kategorie(2, "B", a, null);
        a.setParentKategorie(b);

        assertThat(service.wirksamer(artikel(a, null)).quelle()).as("kaputter Wert und Zyklus: kein Aufschlag, keine Endlosschleife").isEqualTo(Quelle.KEINER);
    }

    @Test
    void uebersichtNenntNurDenEigenenAufschlagUndSortiertNachNameOhneGrossKlein() {
        Kategorie stahl = kategorie(1, "stahl", null, "25");
        Kategorie rohre = kategorie(2, "Rohre", stahl, null);
        Kategorie alu = kategorie(3, "Alu", null, "0");
        Kategorie rohreAlu = kategorie(4, "rohre", alu, null);
        Kategorie ohneName = kategorie(5, " ", null, null);
        bestand(rohreAlu, rohre, ohneName, stahl, alu);
        gespeichert.put(AufschlagService.ALLGEMEIN_SCHLUESSEL, "15.00");

        var u = service.uebersicht();

        assertThat(u.allgemein()).isEqualByComparingTo("15");
        assertThat(u.kategorien()).containsExactly(
                new KategorieZeile(3, null, "Alu", new BigDecimal("0")),
                new KategorieZeile(5, null, "Kategorie 5", null),
                new KategorieZeile(2, 1, "Rohre", null),
                new KategorieZeile(4, 3, "rohre", null),
                new KategorieZeile(1, null, "stahl", new BigDecimal("25")));
    }

    @Test
    void mehrereAenderungenWerdenZusammenGespeichertUndGerundet() {
        Kategorie betriebsstoffe = kategorie(1, "Betriebsstoffe", null, null);
        Kategorie reiniger = kategorie(2, "Reinigungsmittel", betriebsstoffe, "30");
        Kategorie blech = kategorie(3, "Blech", null, "12");
        Kategorie rohre = kategorie(4, "Rohre", null, null);
        bestand(betriebsstoffe, reiniger, blech, rohre);

        var u = service.speichere(new Aenderungen(new AllgemeinAenderung(new BigDecimal("15.005")),
                List.of(aenderung(1, "20.555"), aenderung(2, null), aenderung(4, "0"))));

        assertThat(gespeichert.get(AufschlagService.ALLGEMEIN_SCHLUESSEL)).isEqualTo("15.01");
        assertThat(betriebsstoffe.getVerkaufsaufschlagProzent()).isEqualTo(new BigDecimal("20.56"));
        assertThat(reiniger.getVerkaufsaufschlagProzent()).as("leer = kein eigener Aufschlag").isNull();
        assertThat(rohre.getVerkaufsaufschlagProzent()).as("0 ist ein eigener Wert, nicht leer").isEqualTo(new BigDecimal("0.00"));
        assertThat(blech.getVerkaufsaufschlagProzent()).as("nicht mitgeschickt = unverändert").isEqualTo(new BigDecimal("12"));
        assertThat(u.allgemein()).isEqualByComparingTo("15.01");
        assertThat(u.kategorien()).extracting(KategorieZeile::name).containsExactly("Betriebsstoffe", "Blech", "Reinigungsmittel", "Rohre");
        verify(kategorien, never()).findById(any());
    }

    @Test
    void fehlenderAllgemeinerAufschlagBleibtLeererWirdGeloescht() {
        gespeichert.put(AufschlagService.ALLGEMEIN_SCHLUESSEL, "20.00");

        service.speichere(new Aenderungen(null, null));
        assertThat(service.allgemein()).isEqualByComparingTo("20");
        service.speichere(new Aenderungen(null, List.of()));
        assertThat(service.allgemein()).isEqualByComparingTo("20");
        verify(einstellungen, never()).save(any(), any(), any());

        service.speichere(new Aenderungen(new AllgemeinAenderung(BigDecimal.ZERO), null));
        assertThat(service.allgemein()).as("0 Prozent ist eingestellt").isEqualByComparingTo("0");

        service.speichere(new Aenderungen(new AllgemeinAenderung(null), null));
        assertThat(service.allgemein()).isNull();
    }

    @Test
    void dieGrenzenGeltenWieBeimAufschlagAmArtikel() {
        Kategorie rohre = kategorie(2, "Rohre", null, null);
        bestand(rohre);

        service.speichere(new Aenderungen(new AllgemeinAenderung(new BigDecimal("999.99")), List.of(aenderung(2, "999.99"))));

        assertThat(service.allgemein()).isEqualByComparingTo("999.99");
        assertThat(rohre.getVerkaufsaufschlagProzent()).isEqualByComparingTo("999.99");
    }

    @Test
    void einUngueltigerWertVerhindertAlles() {
        for (String wert : List.of("-0.01", "999.991", "1000")) {
            wirdAbgelehntOhneZuSpeichern(new Aenderungen(new AllgemeinAenderung(new BigDecimal(wert)), List.of(aenderung(1, "20"))),
                    HttpStatus.BAD_REQUEST, "Der Aufschlag muss zwischen 0 und 999,99 Prozent liegen.");
            wirdAbgelehntOhneZuSpeichern(new Aenderungen(new AllgemeinAenderung(BigDecimal.TEN), List.of(aenderung(1, "20"), aenderung(2, wert))),
                    HttpStatus.BAD_REQUEST, "Der Aufschlag muss zwischen 0 und 999,99 Prozent liegen.");
        }
    }

    @Test
    void extremeNachkommastellenWerdenSofortAbgelehntStattLangeGerechnet() {
        for (String wert : List.of("1e-100000000", "1e-11", "0e-100000000", "1e100000000")) {
            assertTimeoutPreemptively(Duration.ofSeconds(2), () -> {
                wirdAbgelehntOhneZuSpeichern(new Aenderungen(new AllgemeinAenderung(new BigDecimal(wert)), null),
                        HttpStatus.BAD_REQUEST, "Der Aufschlag muss zwischen 0 und 999,99 Prozent liegen.");
                wirdAbgelehntOhneZuSpeichern(new Aenderungen(null, List.of(aenderung(1, wert))),
                        HttpStatus.BAD_REQUEST, "Der Aufschlag muss zwischen 0 und 999,99 Prozent liegen.");
            }, wert);
        }
        for (String wert : List.of("15.5", "0", "20.00", "1E+2", "15.0000000000")) {
            service.speichere(new Aenderungen(new AllgemeinAenderung(new BigDecimal(wert)), null));
            assertThat(service.allgemein()).isEqualByComparingTo(wert);
        }
    }

    @Test
    void fehlendeDoppelteOderUnbekannteKategorieVerhindertAlles() {
        var allgemein = new AllgemeinAenderung(BigDecimal.TEN);
        wirdAbgelehntOhneZuSpeichern(new Aenderungen(allgemein, List.of(aenderung(1, "20"), aenderung(null, "5"))),
                HttpStatus.BAD_REQUEST, "Bei einem Aufschlag fehlt der Ordner. Lade das Fenster neu.");
        wirdAbgelehntOhneZuSpeichern(new Aenderungen(allgemein, Arrays.asList(aenderung(1, "20"), null)),
                HttpStatus.BAD_REQUEST, "Bei einem Aufschlag fehlt der Ordner. Lade das Fenster neu.");
        wirdAbgelehntOhneZuSpeichern(new Aenderungen(allgemein, List.of(aenderung(1, "20"), aenderung(1, "25"))),
                HttpStatus.BAD_REQUEST, "Ein Ordner kommt doppelt vor. Lade das Fenster neu.");
        for (int unbekannt : new int[] {0, -1, 99, Integer.MAX_VALUE}) {
            wirdAbgelehntOhneZuSpeichern(new Aenderungen(allgemein, List.of(aenderung(1, "20"), aenderung(unbekannt, "5"))),
                    HttpStatus.NOT_FOUND, "Einen der Ordner gibt es nicht mehr. Deine übrigen Eingaben sind noch da, speichere noch einmal.");
        }
    }

    private void wirdAbgelehntOhneZuSpeichern(Aenderungen aenderungen, HttpStatus status, String meldung) {
        Kategorie eins = kategorie(1, "Stahl", null, "7");
        Kategorie zwei = kategorie(2, "Rohre", eins, null);
        bestand(eins, zwei);

        assertThatThrownBy(() -> service.speichere(aenderungen)).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(status);
            assertThat(e.getReason()).isEqualTo(meldung);
        });

        assertThat(eins.getVerkaufsaufschlagProzent()).isEqualByComparingTo("7");
        assertThat(zwei.getVerkaufsaufschlagProzent()).isNull();
        verify(einstellungen, never()).save(any(), any(), any());
        verify(kategorien, never()).saveAll(any());
    }

    private void bestand(Kategorie... vorhanden) {
        when(kategorien.findAlleAufschlagZeilen()).thenAnswer(a -> Stream.of(vorhanden).map(k -> new KategorieAufschlagZeile(k.getId(),
                k.getParentKategorie() == null ? null : k.getParentKategorie().getId(), k.getBeschreibung(), k.getVerkaufsaufschlagProzent())).toList());
        doAnswer(a -> {
            Set<Integer> gesucht = new HashSet<>();
            a.<Iterable<Integer>>getArgument(0).forEach(gesucht::add);
            return Stream.of(vorhanden).filter(k -> gesucht.contains(k.getId())).toList();
        }).when(kategorien).findAllById(any());
    }

    private static KategorieAenderung aenderung(Integer id, String prozent) {
        return new KategorieAenderung(id, prozent == null ? null : new BigDecimal(prozent));
    }
}
