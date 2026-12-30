package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.PositionsArt;
import org.example.kalkulationsprogramm.domain.WareneingangHinweis;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Lieferung;
import org.example.kalkulationsprogramm.dto.WareneingangDto.LieferungDetail;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Position;
import org.example.kalkulationsprogramm.dto.WareneingangDto.Stand;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

/** Stand, Liste und eine Lieferung mit Vergleich. */
class LieferungAbfrageTest extends WareneingangTestBasis {

    // ===================== Stand und Rechte =====================

    @Test
    void standZaehltNurOffeneDerLetztenZweiMonate() {
        lieferschein("LS-1");
        kontrolliere(lieferschein("LS-2"));
        aendere(lieferschein("LS-3"), d -> d.setAusgeblendet(true));
        dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-ALT", LocalDateTime.now().minusDays(61));
        bestellung("AB-1");

        assertThat(abfrage.stand(max)).isEqualTo(new Stand(true, true, 1));
    }

    @Test
    void standAntwortetAuchOhneRechtUndAusgeschaltet() {
        lieferschein("LS-1");
        darf(LieferantDokumentTyp.RECHNUNG);
        assertThat(abfrage.stand(max)).isEqualTo(new Stand(true, false, 0));
        darf(LieferantDokumentTyp.BELEG);
        einstellung.speichere(false);
        assertThat(abfrage.stand(max)).isEqualTo(new Stand(false, true, 0));
    }

    @Test
    void ohneRechtImmer403AuchBeiFehlendemDokument() {
        Long da = lieferschein("LS-1");
        darf(LieferantDokumentTyp.RECHNUNG);
        erwarte(HttpStatus.FORBIDDEN, "Lieferscheine", () -> abfrage.liste(max, null, 0, 25));
        erwarte(HttpStatus.FORBIDDEN, "Lieferscheine", () -> abfrage.detail(max, da));
        erwarte(HttpStatus.FORBIDDEN, "Lieferscheine", () -> abfrage.detail(max, 999_999L));
    }

    @Test
    void ausgeschaltet409() {
        Long da = lieferschein("LS-1");
        einstellung.speichere(false);
        erwarte(HttpStatus.CONFLICT, "Die Wareneingangskontrolle ist ausgeschaltet.",
                () -> abfrage.liste(max, null, 0, 25));
        erwarte(HttpStatus.CONFLICT, "Die Wareneingangskontrolle ist ausgeschaltet.", () -> abfrage.detail(max, da));
    }

    @Test
    void fehlendesAusgeblendetesUndAnderesDokument404() {
        Long rechnung = dokument(LieferantDokumentTyp.RECHNUNG, "RE-1", LocalDateTime.now());
        Long weg = lieferschein("LS-1");
        aendere(weg, d -> d.setAusgeblendet(true));
        for (Long id : new Long[] {rechnung, weg, 999_999L, -1L}) {
            erwarte(HttpStatus.NOT_FOUND, "Diese Lieferung gibt es nicht mehr.", () -> abfrage.detail(max, id));
        }
    }

    // ===================== Liste =====================

    @Test
    void listeNeuesteZuerstUndSeitenweise() {
        LocalDateTime jetzt = LocalDateTime.now().withNano(0);
        Long alt = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-1", jetzt.minusDays(3));
        Long neu = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-2", jetzt);
        Long mittel = dokument(LieferantDokumentTyp.LIEFERSCHEIN, null, jetzt.minusDays(1));

        var seite = abfrage.liste(max, null, 0, 2);

        assertThat(seite.eintraege()).extracting(Lieferung::id).containsExactly(neu, mittel);
        assertThat(seite.gesamt()).isEqualTo(3);
        assertThat(abfrage.liste(max, "", 1, 2).eintraege()).extracting(Lieferung::id).containsExactly(alt);
        assertThat(seite.eintraege().getFirst()).satisfies(l -> {
            assertThat(l.lieferantName()).isEqualTo("Muster GmbH");
            assertThat(l.nummer()).isEqualTo("LS-2");
            assertThat(l.eingegangenAm()).isEqualTo(jetzt);
            assertThat(l.ausEmail()).isFalse();
        });
        var begrenzt = abfrage.liste(max, null, -1, 100_000);
        assertThat(begrenzt.seitenGroesse()).isEqualTo(50);
        assertThat(begrenzt.seite()).isZero();
    }

    @Test
    void sucheFindetAuchAeltereNachLieferantUndNummer() {
        Long alt = dokument(LieferantDokumentTyp.LIEFERSCHEIN, "LS-4711", LocalDateTime.now().minusDays(400));
        assertThat(abfrage.liste(max, null, 0, 25).eintraege()).isEmpty();
        assertThat(abfrage.liste(max, " ls-47 ", 0, 25).eintraege()).extracting(Lieferung::id).containsExactly(alt);
        assertThat(abfrage.liste(max, "muster", 0, 25).eintraege()).extracting(Lieferung::id).containsExactly(alt);
    }

    @ParameterizedTest
    @ValueSource(strings = {"%", "_", "\\", "' OR '1'='1", "'; DROP TABLE lieferant_dokument; --",
            "<script>alert(1)</script>"})
    void sonderzeichenInDerSucheSindNurText(String suche) {
        lieferschein("LS-1");
        assertThat(abfrage.liste(max, suche, 0, 25).eintraege()).isEmpty();
        assertThat(abfrage.liste(max, "x".repeat(5000), 0, 25).eintraege()).isEmpty();
        assertThat(abfrage.liste(max, null, 0, 25).eintraege()).hasSize(1);
    }

    @Test
    void ausEmailAuchWennNurDerAnhangAufDasDokumentZeigt() {
        Long id = lieferschein("LS-1");
        tx.executeWithoutResult(s -> {
            Email mail = new Email();
            mail.setMessageId("ls-1@example.com");
            mail.setDirection(EmailDirection.IN);
            em.persist(mail);
            EmailAttachment anhang = new EmailAttachment();
            anhang.setEmail(mail);
            anhang.setOriginalFilename("ls.pdf");
            anhang.setLieferantDokument(em.find(LieferantDokument.class, id));
            em.persist(anhang);
        });
        assertThat(abfrage.liste(max, null, 0, 25).eintraege()).singleElement().matches(Lieferung::ausEmail);
    }

    // ===================== Eine Lieferung =====================

    /** Das Beispiel aus dem Auftrag: 10 Flachstahl und 4 Rohre in zwei Lieferungen. */
    @Test
    void zweiteTeillieferungZaehltDieErsteMit() {
        Long ab = bestellung("AB-1", ware(FLACHSTAHL, "10"), ware(ROHR, "4"));
        Long ls1 = lieferschein("LS-1", ware(FLACHSTAHL, "6"));
        verknuepfe(ls1, ab);
        assertThat(abfrage.detail(max, ls1).positionen()).extracting(Position::bezeichnung, Position::hinweis)
                .containsExactly(tuple(ROHR, WareneingangHinweis.FEHLT_AUF_LIEFERSCHEIN),
                        tuple(FLACHSTAHL, WareneingangHinweis.NOCH_OFFEN));
        Long ls2 = lieferschein("LS-2", ware(FLACHSTAHL, "4"), ware(ROHR, "4"),
                new Zeile(PositionsArt.NEBENKOSTEN, "Fracht", "1", "Stk"));
        verknuepfe(ls2, ab);

        LieferungDetail detail = abfrage.detail(max, ls2);

        assertThat(detail.bestellung().nummer()).isEqualTo("AB-1");
        assertThat(detail.kontrolle()).isNull();
        assertThat(detail.positionen()).extracting(Position::bezeichnung, p -> zahl(p.bestellt()),
                p -> zahl(p.lautLieferschein()), p -> zahl(p.schonGeliefert()), Position::hinweis).containsExactly(
                        tuple(FLACHSTAHL, "10", "4", "6", null), tuple(ROHR, "4", "4", null, null));
    }

    @Test
    void ausgeblendeteUndDoppelteLieferscheineZaehlenNichtMit() {
        Long ab = bestellung("AB-1", ware(FLACHSTAHL, "10"));
        Long ls = lieferschein("LS-2", ware(FLACHSTAHL, "4"));
        Long doppel = lieferschein("ls-2", ware(FLACHSTAHL, "4"));
        Long weg = lieferschein("LS-0", ware(FLACHSTAHL, "3"));
        Long eins = lieferschein("LS-1", ware(FLACHSTAHL, "6"));
        Long einsNochmal = lieferschein("LS-1", ware(FLACHSTAHL, "6"));
        for (Long id : new Long[] {ls, doppel, weg, eins, einsNochmal}) {
            verknuepfe(id, ab);
        }
        aendere(weg, d -> d.setAusgeblendet(true));

        assertThat(abfrage.detail(max, ls).positionen()).singleElement().satisfies(p -> {
            assertThat(zahl(p.schonGeliefert())).isEqualTo("6");
            assertThat(p.hinweis()).isNull();
        });
    }

    @Test
    void zweiBestellungenAmLieferscheinErgebenKeinenVergleich() {
        Long ls = lieferschein("LS-1", ware(FLACHSTAHL, "4"));
        verknuepfe(ls, bestellung("AB-1", ware(FLACHSTAHL, "10")));
        verknuepfe(ls, bestellung("AB-2", ware(FLACHSTAHL, "4")));

        LieferungDetail detail = abfrage.detail(max, ls);

        assertThat(detail.bestellung()).isNull();
        assertThat(detail.positionen()).singleElement().satisfies(p -> {
            assertThat(p.bestellt()).isNull();
            assertThat(p.hinweis()).isNull();
        });
    }

    @Test
    void verknuepfungZaehltInBeidenRichtungen() {
        Long ls = lieferschein("LS-1", ware(FLACHSTAHL, "4"));
        verknuepfe(bestellung("AB-1", ware(FLACHSTAHL, "4")), ls);
        assertThat(abfrage.detail(max, ls).bestellung().nummer()).isEqualTo("AB-1");
    }

    /** Früher ohne Kontrolle gescannt: Positionen liegen nur in der KI-Antwort, auch beim anderen Lieferschein. */
    @Test
    void positionenKommenAusDerGespeichertenKiAntwort() {
        Long ab = bestellung("AB-1", ware(FLACHSTAHL, "10"));
        Long ls1 = lieferschein("LS-1");
        Long ls2 = lieferschein("LS-2");
        verknuepfe(ls1, ab);
        verknuepfe(ls2, ab);
        aendere(ls1, d -> d.getGeschaeftsdaten().setAiRawJson(kiAntwort("6")));
        aendere(ls2, d -> d.getGeschaeftsdaten().setAiRawJson(kiAntwort("4")));

        for (int mal = 0; mal < 2; mal++) {
            assertThat(abfrage.detail(max, ls2).positionen()).singleElement().satisfies(p -> {
                assertThat(zahl(p.lautLieferschein())).isEqualTo("4");
                assertThat(zahl(p.schonGeliefert())).isEqualTo("6");
            });
        }
        assertThat(zaehle("LieferantDokumentPosition")).isEqualTo(3);
    }

    @Test
    void ohneLesbarePositionenLeereListe() {
        Long leer = lieferschein("LS-1");
        aendere(leer, d -> d.getGeschaeftsdaten().setAiRawJson("{kein json"));
        assertThat(abfrage.detail(max, leer).positionen()).isEmpty();
        Long ohneDaten = lieferschein("LS-2");
        aendere(ohneDaten, d -> d.setGeschaeftsdaten(null));
        assertThat(abfrage.detail(max, ohneDaten).positionen()).isEmpty();
    }

    private void kontrolliere(Long id) {
        erfassung.speichere(max, id, allesPasst(id));
    }

    private static String kiAntwort(String menge) {
        return "{\"artikelPositionen\":[{\"bezeichnung\":\"" + FLACHSTAHL + "\",\"menge\":" + menge
                + ",\"mengeneinheit\":\"Stk\",\"einzelpreis\":5.00}]}";
    }

    private static String zahl(BigDecimal wert) {
        return wert == null ? null : wert.stripTrailingZeros().toPlainString();
    }
}
