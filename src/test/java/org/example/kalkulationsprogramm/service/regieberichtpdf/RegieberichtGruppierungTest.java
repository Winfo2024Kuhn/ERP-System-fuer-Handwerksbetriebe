package org.example.kalkulationsprogramm.service.regieberichtpdf;

import org.example.kalkulationsprogramm.domain.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Gruppieren und Sortieren im Regiebericht: Schlüssel, Ersatztexte und Reihenfolgen. */
class RegieberichtGruppierungTest {

    // ─── Hilfs-Factories ─────────────────────────────────────────────────────

    private Produktkategorie kategorie(String bezeichnung, Produktkategorie parent) {
        Produktkategorie k = new Produktkategorie();
        k.setBezeichnung(bezeichnung);
        k.setUebergeordneteKategorie(parent);
        k.setVerrechnungseinheit(Verrechnungseinheit.STUECK);
        return k;
    }

    private Mitarbeiter mitarbeiter(String vorname, String nachname, Qualifikation qualifikation) {
        Mitarbeiter m = new Mitarbeiter();
        m.setVorname(vorname);
        m.setNachname(nachname);
        m.setQualifikation(qualifikation);
        return m;
    }

    private Zeitbuchung buchungMitMitarbeiter(Mitarbeiter m) {
        Zeitbuchung b = new Zeitbuchung();
        b.setMitarbeiter(m);
        b.setStartZeit(LocalDateTime.of(2026, 4, 7, 8, 0));
        b.setEndeZeit(LocalDateTime.of(2026, 4, 7, 12, 0));
        return b;
    }

    // ─── buildKategoriePfad ───────────────────────────────────────────────────

    @Nested
    @DisplayName("buildKategoriePfad")
    class BuildKategoriePfadTests {

        @Test
        @DisplayName("null → Fallback-Strich")
        void nullKategorie() {
            assertThat(RegieberichtGruppierung.buildKategoriePfad(null)).isEqualTo("–");
        }

        @Test
        @DisplayName("Einstufige Kategorie → nur Bezeichnung")
        void einstufig() {
            Produktkategorie k = kategorie("Geländer", null);
            assertThat(RegieberichtGruppierung.buildKategoriePfad(k)).isEqualTo("Geländer");
        }

        @Test
        @DisplayName("Zweistufige Kategorie → Parent/Child")
        void zweistufig() {
            Produktkategorie root = kategorie("Geländer", null);
            Produktkategorie kind = kategorie("Edelstahl", root);
            assertThat(RegieberichtGruppierung.buildKategoriePfad(kind)).isEqualTo("Geländer/Edelstahl");
        }

        @Test
        @DisplayName("Dreistufige Kategorie → vollständiger Pfad")
        void dreistufig() {
            Produktkategorie root = kategorie("Geländer", null);
            Produktkategorie mitte = kategorie("Edelstahl", root);
            Produktkategorie blatt = kategorie("Stabfüllung", mitte);
            assertThat(RegieberichtGruppierung.buildKategoriePfad(blatt))
                    .isEqualTo("Geländer/Edelstahl/Stabfüllung");
        }
    }

    // ─── resolveGroupKey ─────────────────────────────────────────────────────

    @Nested
    @DisplayName("resolveGroupKey")
    class ResolveGroupKeyTests {

        private Zeitbuchung buchungMitAllem;

        @BeforeEach
        void setUp() {
            Mitarbeiter m = mitarbeiter("Max", "Mustermann", Qualifikation.MEISTER);
            buchungMitAllem = buchungMitMitarbeiter(m);

            Arbeitsgang ag = new Arbeitsgang();
            ag.setBeschreibung("Montage");
            buchungMitAllem.setArbeitsgang(ag);
        }

        @Test
        @DisplayName("groupBy=arbeitsgang → Arbeitsgang-Beschreibung")
        void gruppierungArbeitsgang() {
            assertThat(RegieberichtGruppierung.resolveGroupKey(buchungMitAllem, "arbeitsgang"))
                    .isEqualTo("Montage");
        }

        @Test
        @DisplayName("groupBy=mitarbeiter → Vor- und Nachname")
        void gruppierungMitarbeiter() {
            assertThat(RegieberichtGruppierung.resolveGroupKey(buchungMitAllem, "mitarbeiter"))
                    .isEqualTo("Max Mustermann");
        }

        @Test
        @DisplayName("groupBy=qualifikation → Qualifikations-Bezeichnung")
        void gruppierungQualifikation() {
            assertThat(RegieberichtGruppierung.resolveGroupKey(buchungMitAllem, "qualifikation"))
                    .isEqualTo("Meister");
        }

        @Test
        @DisplayName("groupBy=datum → Datum im deutschen Format")
        void gruppierungDatum() {
            assertThat(RegieberichtGruppierung.resolveGroupKey(buchungMitAllem, "datum"))
                    .isEqualTo("07.04.2026");
        }

        @Test
        @DisplayName("kein Mitarbeiter + groupBy=mitarbeiter → Fallback")
        void keinMitarbeiter() {
            Zeitbuchung b = new Zeitbuchung();
            b.setStartZeit(LocalDateTime.of(2026, 4, 7, 8, 0));
            assertThat(RegieberichtGruppierung.resolveGroupKey(b, "mitarbeiter"))
                    .isEqualTo("Unbekannter Mitarbeiter");
        }

        @Test
        @DisplayName("kein Mitarbeiter + groupBy=qualifikation → Fallback")
        void keineQualifikation() {
            Zeitbuchung b = new Zeitbuchung();
            b.setStartZeit(LocalDateTime.of(2026, 4, 7, 8, 0));
            assertThat(RegieberichtGruppierung.resolveGroupKey(b, "qualifikation"))
                    .isEqualTo("Keine Qualifikation");
        }

        @Test
        @DisplayName("kein Datum + groupBy=datum → Fallback")
        void keinDatum() {
            Zeitbuchung b = new Zeitbuchung();
            assertThat(RegieberichtGruppierung.resolveGroupKey(b, "datum"))
                    .isEqualTo("Kein Datum");
        }

        @Test
        @DisplayName("kein Arbeitsgang + groupBy=arbeitsgang → Sonstiges")
        void keinArbeitsgang() {
            Zeitbuchung b = new Zeitbuchung();
            assertThat(RegieberichtGruppierung.resolveGroupKey(b, "arbeitsgang"))
                    .isEqualTo("Sonstiges");
        }

        @Test
        @DisplayName("unbekannter groupBy-Wert → arbeitsgang-Fallback")
        void unbekannterGroupBy() {
            Zeitbuchung b = new Zeitbuchung();
            assertThat(RegieberichtGruppierung.resolveGroupKey(b, "unbekannt"))
                    .isEqualTo("Sonstiges");
        }

        @Test
        @DisplayName("groupBy=produktkategorie mit Kategorie → Kategoriepfad")
        void gruppierungProduktkategorieVorhanden() {
            Produktkategorie root = kategorie("Geländer", null);
            Produktkategorie kind = kategorie("Edelstahl", root);

            ProjektProduktkategorie ppk = new ProjektProduktkategorie();
            ppk.setProduktkategorie(kind);

            Zeitbuchung b = new Zeitbuchung();
            b.setProjektProduktkategorie(ppk);

            assertThat(RegieberichtGruppierung.resolveGroupKey(b, "produktkategorie"))
                    .isEqualTo("Geländer/Edelstahl");
        }

        @Test
        @DisplayName("groupBy=produktkategorie ohne Kategorie → Fallback")
        void gruppierungProduktkategorieFehlend() {
            Zeitbuchung b = new Zeitbuchung();
            assertThat(RegieberichtGruppierung.resolveGroupKey(b, "produktkategorie"))
                    .isEqualTo("Keine Kategorie");
        }
    }

    // ─── groupByLabel ────────────────────────────────────────────────────────

    @Nested
    @DisplayName("groupByLabel")
    class GroupByLabelTests {

        @Test void arbeitsgang()      { assertThat(RegieberichtGruppierung.groupByLabel("arbeitsgang")).isEqualTo("Arbeitsgang"); }
        @Test void qualifikation()    { assertThat(RegieberichtGruppierung.groupByLabel("qualifikation")).isEqualTo("Qualifikation"); }
        @Test void mitarbeiter()      { assertThat(RegieberichtGruppierung.groupByLabel("mitarbeiter")).isEqualTo("Mitarbeiter"); }
        @Test void datum()            { assertThat(RegieberichtGruppierung.groupByLabel("datum")).isEqualTo("Datum"); }
        @Test void produktkategorie() { assertThat(RegieberichtGruppierung.groupByLabel("produktkategorie")).isEqualTo("Produktkategorie"); }
        @Test void fallback()         { assertThat(RegieberichtGruppierung.groupByLabel("xyz")).isEqualTo("Arbeitsgang"); }
    }

    // ─── buildComparator ────────────────────────────────────────────────────

    @Nested
    @DisplayName("buildComparator")
    class BuildComparatorTests {

        private Zeitbuchung frueh;
        private Zeitbuchung spaet;

        @BeforeEach
        void setUp() {
            frueh = new Zeitbuchung();
            frueh.setStartZeit(LocalDateTime.of(2026, 4, 1, 8, 0));
            frueh.setEndeZeit(LocalDateTime.of(2026, 4, 1, 10, 0)); // 2h

            spaet = new Zeitbuchung();
            spaet.setStartZeit(LocalDateTime.of(2026, 4, 2, 8, 0));
            spaet.setEndeZeit(LocalDateTime.of(2026, 4, 2, 16, 0)); // 8h

            frueh.setMitarbeiter(mitarbeiter("Anna", "Müller", Qualifikation.FACHARBEITER));
            spaet.setMitarbeiter(mitarbeiter("Zara", "Zahn", Qualifikation.AUSZUBILDENDER));
        }

        @Test
        @DisplayName("sortField=datum → frühere Buchung kommt zuerst")
        void sortByDatum() {
            Comparator<Zeitbuchung> comp = RegieberichtGruppierung.buildComparator("datum");
            assertThat(comp.compare(frueh, spaet)).isNegative();
            assertThat(comp.compare(spaet, frueh)).isPositive();
        }

        @Test
        @DisplayName("sortField=null → wie datum")
        void sortByNull() {
            Comparator<Zeitbuchung> comp = RegieberichtGruppierung.buildComparator(null);
            assertThat(comp.compare(frueh, spaet)).isNegative();
        }

        @Test
        @DisplayName("sortField=dauer → kürzere Buchung kommt zuerst")
        void sortByDauer() {
            Comparator<Zeitbuchung> comp = RegieberichtGruppierung.buildComparator("dauer");
            assertThat(comp.compare(frueh, spaet)).isNegative(); // 2h < 8h
        }

        @Test
        @DisplayName("sortField=mitarbeiter → alphabetisch nach Nachname")
        void sortByMitarbeiter() {
            Comparator<Zeitbuchung> comp = RegieberichtGruppierung.buildComparator("mitarbeiter");
            // Müller < Zahn alphabetisch
            assertThat(comp.compare(frueh, spaet)).isNegative();
        }

        @Test
        @DisplayName("sortField=arbeitsgang → alphabetisch nach Arbeitsgang")
        void sortByArbeitsgang() {
            Arbeitsgang ag1 = new Arbeitsgang(); ag1.setBeschreibung("Abdichten");
            Arbeitsgang ag2 = new Arbeitsgang(); ag2.setBeschreibung("Montage");
            frueh.setArbeitsgang(ag1);
            spaet.setArbeitsgang(ag2);

            Comparator<Zeitbuchung> comp = RegieberichtGruppierung.buildComparator("arbeitsgang");
            assertThat(comp.compare(frueh, spaet)).isNegative(); // Abdichten < Montage
        }

        @Test
        @DisplayName("sortField=produktkategorie → alphabetisch nach Kategoriepfad")
        void sortByProduktkategorie() {
            Produktkategorie kat1 = kategorie("Balkone", null);
            Produktkategorie kat2 = kategorie("Zäune", null);

            ProjektProduktkategorie ppk1 = new ProjektProduktkategorie();
            ppk1.setProduktkategorie(kat1);
            ProjektProduktkategorie ppk2 = new ProjektProduktkategorie();
            ppk2.setProduktkategorie(kat2);

            frueh.setProjektProduktkategorie(ppk1);
            spaet.setProjektProduktkategorie(ppk2);

            Comparator<Zeitbuchung> comp = RegieberichtGruppierung.buildComparator("produktkategorie");
            assertThat(comp.compare(frueh, spaet)).isNegative(); // Balkone < Zäune
        }
    }

    // ─── gruppiere ───────────────────────────────────────────────────────────

    @Test
    @DisplayName("Gruppen alphabetisch, Buchungen darin in der übergebenen Reihenfolge")
    void gruppenAlphabetischMitReihenfolge() {
        Zeitbuchung zahn = buchungMitMitarbeiter(mitarbeiter("Zara", "Zahn", null));
        Zeitbuchung erste = buchungMitMitarbeiter(mitarbeiter("Max", "Mustermann", null));
        Zeitbuchung zweite = buchungMitMitarbeiter(mitarbeiter("Max", "Mustermann", null));

        Map<String, List<Zeitbuchung>> gruppen =
                RegieberichtGruppierung.gruppiere(List.of(zahn, zweite, erste), "mitarbeiter");

        assertThat(gruppen.keySet()).containsExactly("Max Mustermann", "Zara Zahn");
        assertThat(gruppen.get("Max Mustermann")).containsExactly(zweite, erste);
    }

    // ─── fehlende Angaben und Vorrang ────────────────────────────────────────

    @Test
    @DisplayName("Arbeitsgang aus dem Stundensatz geht vor; ohne ihn zählt der an der Buchung")
    void arbeitsgangAusStundensatzGehtVor() {
        Arbeitsgang amStundensatz = new Arbeitsgang();
        amStundensatz.setBeschreibung("Schweißen");
        Arbeitsgang anBuchung = new Arbeitsgang();
        anBuchung.setBeschreibung("Montage");
        ArbeitsgangStundensatz stundensatz = new ArbeitsgangStundensatz();
        Zeitbuchung b = new Zeitbuchung();
        b.setArbeitsgang(anBuchung);
        b.setArbeitsgangStundensatz(stundensatz);

        assertThat(RegieberichtGruppierung.resolveGroupKey(b, "arbeitsgang")).isEqualTo("Montage");
        stundensatz.setArbeitsgang(amStundensatz);
        assertThat(RegieberichtGruppierung.resolveGroupKey(b, "arbeitsgang")).isEqualTo("Schweißen");
    }

    @Test
    @DisplayName("Mitarbeiter ohne Qualifikation und Zuordnung ohne Kategorie → Ersatztexte")
    void unvollstaendigeAngaben() {
        Zeitbuchung b = buchungMitMitarbeiter(mitarbeiter("Max", "Mustermann", null));
        b.setProjektProduktkategorie(new ProjektProduktkategorie());

        assertThat(RegieberichtGruppierung.resolveGroupKey(b, "qualifikation")).isEqualTo("Keine Qualifikation");
        assertThat(RegieberichtGruppierung.resolveGroupKey(b, "produktkategorie")).isEqualTo("Keine Kategorie");
    }

    @Test
    @DisplayName("Fehlende Angaben stehen vorn, fehlendes Datum steht hinten")
    void sortierungMitFehlendenAngaben() {
        Arbeitsgang montage = new Arbeitsgang();
        montage.setBeschreibung("Montage");
        ProjektProduktkategorie zuordnung = new ProjektProduktkategorie();
        zuordnung.setProduktkategorie(kategorie("Geländer", null));
        Zeitbuchung voll = buchungMitMitarbeiter(mitarbeiter("Max", "Mustermann", Qualifikation.MEISTER));
        voll.setArbeitsgang(montage);
        voll.setProjektProduktkategorie(zuordnung);
        Zeitbuchung leer = new Zeitbuchung();

        for (String spalte : List.of("mitarbeiter", "arbeitsgang", "dauer", "produktkategorie")) {
            Comparator<Zeitbuchung> vergleich = RegieberichtGruppierung.buildComparator(spalte);
            assertThat(vergleich.compare(leer, voll)).as(spalte).isNegative();
        }
        for (String spalte : List.of("datum", "unbekannt")) {
            Comparator<Zeitbuchung> vergleich = RegieberichtGruppierung.buildComparator(spalte);
            assertThat(vergleich.compare(leer, voll)).as(spalte).isPositive();
        }
    }
}
