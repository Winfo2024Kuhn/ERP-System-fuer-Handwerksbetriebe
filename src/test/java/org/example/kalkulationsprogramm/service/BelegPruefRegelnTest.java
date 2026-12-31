package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verify;

import java.util.function.Consumer;

import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegQuelle;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.domain.SachkontoTyp;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

/** Was die Zahlungsart beim Prüfen nach sich zieht: Kasse oder Belege, Konto, Zahlstand. Nur Dummy-Daten. */
class BelegPruefRegelnTest extends BelegKettenTestBasis {

    @ParameterizedTest
    @CsvSource({"Bar, KASSE, KASSE_AUSGABE", "EC-Karte, BELEGE, BANK", "Überweisung, BELEGE, BANK",
            "Kreditkarte, BELEGE, KREDITKARTE", "Privat bezahlt, BELEGE, SONSTIGER_BELEG",
            "Selbst angelegt, BELEGE, SONSTIGER_BELEG"})
    void zahlungsartEntscheidetUeberDieSeite_nichtDieGesendeteKategorie(String zahlungsart, String seite,
                                                                        BelegKategorie kategorie) {
        Long id = bon(b -> { });

        BelegDto.Response antwort = speichern(id, r -> {
            r.setZahlungsart(zahlungsart);
            r.setBelegKategorie("KASSE_EINNAHME");
        });

        assertThat(antwort.getSeite()).hasToString(seite);
        assertThat(gespeichert(id).getBelegKategorie()).isEqualTo(kategorie);
    }

    @ParameterizedTest
    @EnumSource(value = BelegKategorie.class, names = {"PRIVATEINLAGE", "PRIVATENTNAHME"})
    void buchungOhnePapierBehaeltIhreKategorie(BelegKategorie kategorie) {
        Long id = bon(b -> b.setBelegKategorie(kategorie));

        speichern(id, r -> r.setZahlungsart("Überweisung"));

        assertThat(gespeichert(id).getBelegKategorie()).isEqualTo(kategorie);
    }

    @Test
    void kontoNurBeiBargeld_dasGespeicherteDarfMitkommen() {
        Long gespeichertesKonto = tx.execute(s -> konto().getId());
        Long id = bon(b -> b.setSachkonto(konto()));

        assertThatThrownBy(() -> speichern(id, r -> {
            r.setZahlungsart("EC-Karte");
            r.setSachkontoId(gespeichertesKonto + 1);
        })).isInstanceOf(IllegalArgumentException.class).hasMessage("Ein Konto gibt es nur bei Bargeld.");

        aendern(id, r -> {
            r.setZahlungsart("EC-Karte");
            r.setSachkontoId(gespeichertesKonto);
        });
        assertThat(gespeichert(id).getSachkonto().getId()).isEqualTo(gespeichertesKonto);
    }

    @Test
    void barausgabeOhneKonto_wirdNichtGeprueft() {
        Long id = bon(b -> { });

        assertThatThrownBy(() -> aendern(id, r -> r.setZahlungsart("Bar")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Bar bezahlt: Wähl noch aus, wofür das war.");
        assertThat(gespeichert(id).getStatus()).isEqualTo(BelegStatus.NEU);

        Long konto = tx.execute(s -> konto().getId());
        aendern(id, r -> {
            r.setZahlungsart("Bar");
            r.setSachkontoId(konto);
        });
        assertThat(gespeichert(id).getStatus()).isEqualTo(BelegStatus.VALIDIERT);
    }

    @ParameterizedTest
    @CsvSource({"BELEG, EC-Karte", "RECHNUNG, Bar"})
    void bonUndBaresSindNieOffen(LieferantDokumentTyp art, String zahlungsart) {
        Long lieferantId = lieferant("Muster GmbH");
        Long id = bon(b -> b.setSachkonto(konto()));

        assertThatThrownBy(() -> speichern(id, r -> {
            r.setDokumentTyp(art.name());
            r.setLieferantId(lieferantId);
            r.setZahlungsart(zahlungsart);
            r.setZahlungsstatus("OFFEN");
        })).isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Ein Kassenbon ist immer schon bezahlt. Wähl aus, womit.");
    }

    @Test
    void nichtMehrBar_wartetUnterBelegeAufDiePruefung() {
        Long id = bon(b -> {
            b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
            b.setSachkonto(konto());
        });
        aendern(id, r -> { });

        BelegDto.Response antwort = aendern(id, r -> r.setZahlungsart("EC-Karte"));

        assertThat(antwort.getSeite()).hasToString("BELEGE");
        assertThat(gespeichert(id)).returns(BelegStatus.NEU, Beleg::getStatus).returns(null, Beleg::getValidiertAm)
                .satisfies(b -> assertThat(b.getSachkonto()).isNotNull());
        verify(auditService).protokolliereAenderung(any(), any(), contains("Nicht mehr bar"), any());
        // Beim nächsten „Geprüft“ ist er es dann auch.
        aendern(id, r -> { });
        assertThat(gespeichert(id).getStatus()).isEqualTo(BelegStatus.VALIDIERT);
    }

    /** Geprüft mit Karte, danach doch bar: Ohne Konto käme die Ausgabe sonst unbemerkt ins Kassenbuch. */
    @Test
    void geprueftUndDannBar_brauchtDochEinKonto() {
        Long id = bon(b -> { });
        aendern(id, r -> r.setZahlungsart("EC-Karte"));

        assertThatThrownBy(() -> speichern(id, r -> r.setZahlungsart("Bar")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Bar bezahlt: Wähl noch aus, wofür das war.");

        assertThat(gespeichert(id).getBelegKategorie()).isEqualTo(BelegKategorie.BANK);
    }

    @Test
    void alterBarerBelegOhneKonto_bleibtAenderbar() {
        Long id = alteBarausgabeOhneKonto();

        aendern(id, r -> r.setNotiz("Quittung im Ordner"));

        assertThat(gespeichert(id)).returns("Quittung im Ordner", Beleg::getNotiz)
                .returns(BelegStatus.VALIDIERT, Beleg::getStatus);
    }

    // ---------- Geleerte Felder ----------

    @Test
    void leererTextEntferntDenWert_nichtGesendetLaesstIhnStehen() {
        Long id = bon(b -> {
            b.setBeschreibung("Schrauben");
            b.setNotiz("Alt");
            b.setZahlungsart("EC-Karte");
        });
        speichern(id, r -> { });
        assertThat(gespeichert(id)).returns("RE-1", Beleg::getBelegNummer).returns("Schrauben", Beleg::getBeschreibung)
                .returns("Alt", Beleg::getNotiz);

        speichern(id, r -> {
            r.setBelegNummer("");
            r.setBeschreibung("  ");
            r.setNotiz("");
            r.setZahlungsart(" ");
        });

        assertThat(gespeichert(id)).returns(null, Beleg::getBelegNummer).returns(null, Beleg::getBeschreibung)
                .returns(null, Beleg::getNotiz).returns("EC-Karte", Beleg::getZahlungsart);
    }

    @Test
    void konto0EntferntDasKonto_nichtAberAnEinerGeprueftenBarausgabe() {
        Long mitKarte = bon(b -> b.setSachkonto(konto()));
        aendern(mitKarte, r -> {
            r.setZahlungsart("EC-Karte");
            r.setSachkontoId(0L);
        });
        assertThat(gespeichert(mitKarte).getSachkonto()).isNull();

        Long bar = bon(b -> {
            b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
            b.setSachkonto(konto());
        });
        aendern(bar, r -> { });
        for (boolean fest : new boolean[] {false, true}) {
            tx.executeWithoutResult(s -> belegRepository.findById(bar).orElseThrow().setFestgeschrieben(fest));
            assertThatThrownBy(() -> speichern(bar, r -> r.setSachkontoId(0L)))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessage("Bar bezahlt: Wähl noch aus, wofür das war.");
        }
        assertThat(gespeichert(bar).getSachkonto()).isNotNull();
    }

    @Test
    void unbekanntesKonto_wirdAbgelehntStattStillEntfernt() {
        Long id = bon(b -> {
            b.setBelegKategorie(BelegKategorie.KASSE_AUSGABE);
            b.setSachkonto(konto());
        });

        assertThatThrownBy(() -> speichern(id, r -> r.setSachkontoId(Long.MAX_VALUE)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Dieses Konto gibt es nicht mehr. Wähl es neu aus.");
    }

    @Test
    void festgeschrieben_leerenIstGesperrt_leerZuLeerNicht() {
        Long id = bon(b -> {
            b.setBeschreibung(null);
            b.setNotiz("Alt");
            b.setStatus(BelegStatus.VALIDIERT);
            b.setFestgeschrieben(true);
        });

        assertThatThrownBy(() -> speichern(id, r -> r.setBelegNummer("")))
                .isInstanceOf(KassenbuchGesperrtException.class).hasMessageContaining("Belegnummer");

        speichern(id, r -> {
            r.setBeschreibung("");
            r.setZahlungsart("");
            r.setNotiz("");
        });
        assertThat(gespeichert(id)).returns(null, Beleg::getBeschreibung).returns(null, Beleg::getNotiz);
    }

    // ---------- Einnahme bleibt Einnahme ----------

    /** Als Bankbeleg zählte eine Einnahme als Kosten; unter „Belege“ gibt es nur Ausgaben. */
    @ParameterizedTest
    @CsvSource({"EC-Karte, ", "Überweisung, ", ", BANK", ", SONSTIGER_BELEG"})
    void einnahmeBleibtBar(String zahlungsart, String kategorie) {
        Long id = bon(b -> {
            b.setBelegKategorie(BelegKategorie.KASSE_EINNAHME);
            b.setZahlungsart("Bar");
        });

        assertThatThrownBy(() -> speichern(id, r -> {
            r.setZahlungsart(zahlungsart);
            r.setBelegKategorie(kategorie);
        })).isInstanceOf(IllegalArgumentException.class).hasMessage("Eine Bareinnahme bleibt in der Kasse. War es "
                + "kein Bargeld, verwirf die Buchung.");

        assertThat(gespeichert(id)).returns(BelegKategorie.KASSE_EINNAHME, Beleg::getBelegKategorie)
                .returns("Bar", Beleg::getZahlungsart);
        speichern(id, r -> r.setZahlungsart("Bar"));
        assertThat(gespeichert(id).getBelegKategorie()).isEqualTo(BelegKategorie.KASSE_EINNAHME);
    }

    /** Früher ließ sich eine Einnahme auf Karte umstellen; zurück auf „Bar“ wird sie wieder eine. */
    @ParameterizedTest
    @CsvSource({"QUITTUNG, , KASSE_EINNAHME", "SCAN, 5, KASSE_EINNAHME", "SCAN, , KASSE_AUSGABE"})
    void alteEinnahmeAufKarte_zurueckAufBar(BelegQuelle quelle, Long rechnung, BelegKategorie danach) {
        Long id = bon(b -> {
            b.setBelegKategorie(BelegKategorie.BANK);
            b.setZahlungsart("EC-Karte");
            b.setQuelle(quelle);
            b.setAusgangsrechnungId(rechnung);
        });

        speichern(id, r -> r.setZahlungsart("Bar"));

        assertThat(gespeichert(id).getBelegKategorie()).isEqualTo(danach);
    }

    /** Das Konto sagt es genauer als die Herkunft: Ein Lohn hat auch eine Quittung und bleibt trotzdem Ausgabe. */
    @ParameterizedTest
    @CsvSource({"ERTRAG, SCAN, KASSE_EINNAHME", "AUFWAND, QUITTUNG, KASSE_AUSGABE"})
    void kontoEntscheidetUeberDieRichtung(SachkontoTyp typ, BelegQuelle quelle, BelegKategorie danach) {
        Long id = bon(b -> {
            Sachkonto konto = new Sachkonto();
            konto.setNummer("990" + typ.ordinal());
            konto.setBezeichnung("Musterkonto " + typ);
            konto.setKontoTyp(typ);
            em.persist(konto);
            b.setSachkonto(konto);
            b.setQuelle(quelle);
            b.setBelegKategorie(BelegKategorie.BANK);
        });

        speichern(id, r -> r.setZahlungsart("Bar"));

        assertThat(gespeichert(id).getBelegKategorie()).isEqualTo(danach);
    }

    private Long alteBarausgabeOhneKonto() {
        Long id = bon(b -> b.setStatus(BelegStatus.VALIDIERT));
        tx.executeWithoutResult(s -> belegRepository.findById(id).orElseThrow()
                .setBelegKategorie(BelegKategorie.KASSE_AUSGABE));
        return id;
    }

    private Long bon(Consumer<Beleg> anpassen) {
        return rechnungsBeleg(b -> {
            b.setDokumentTyp(LieferantDokumentTyp.BELEG);
            anpassen.accept(b);
        });
    }

    private Beleg gespeichert(Long id) {
        return tx.execute(s -> {
            Beleg b = belegRepository.findById(id).orElseThrow();
            org.hibernate.Hibernate.initialize(b.getSachkonto());
            return b;
        });
    }
}
