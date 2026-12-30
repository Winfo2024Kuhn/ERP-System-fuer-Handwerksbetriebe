package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;

import org.example.kalkulationsprogramm.domain.KlaerungErgebnis;
import org.example.kalkulationsprogramm.domain.LieferungStand;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.KlaerungEingabe;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Nachweis;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Ein Mangel wird im Büro geklärt oder auf der Lieferantenseite bearbeitet; Stand und Verlauf gehen immer mit. */
class MangelKlaerungTest extends WareneingangBueroTestBasis {

    private Long lieferung;

    @BeforeEach
    void mangelGemeldet() {
        lieferung = lieferschein("4711", ware(ROHR, "10"));
        meldeFalscheMenge(lieferung, ROHR, "8");
    }

    @Test
    @DisplayName("Nachgeliefert: Reklamation abgeschlossen, Stand geklärt, wer und wann steht im Verlauf")
    void klaeren() {
        assertThat(nachweis(lieferung).lieferung().stand()).isEqualTo(LieferungStand.REKLAMATION_OFFEN);
        assertThat(nachweis(lieferung).kontrolle().klaerung()).isNull();

        klaerung.klaere(lieferung, erika, new KlaerungEingabe(version(lieferung), "NACHGELIEFERT", "  Rest ist da. "));

        Nachweis danach = nachweis(lieferung);
        assertThat(danach.lieferung().stand()).isEqualTo(LieferungStand.GEKLAERT);
        assertThat(danach.kontrolle().reklamation().status()).isEqualTo(ReklamationStatus.ABGESCHLOSSEN);
        assertThat(danach.kontrolle().klaerung().ergebnis()).isEqualTo(KlaerungErgebnis.NACHGELIEFERT);
        assertThat(danach.kontrolle().klaerung().von()).isEqualTo("Erika Mustermann");
        assertThat(danach.kontrolle().klaerung().bemerkung()).isEqualTo("Rest ist da.");
        assertThat(danach.kontrolle().klaerung().am()).isNotNull();
        assertThat(verlauf(lieferung)).containsExactly(
                "GEKLAERT Erika Mustermann: Mangel geklärt (Reklamation Nr. " + reklamation(lieferung)
                        + "): nachgeliefert. Rest ist da.",
                "KONTROLLIERT Max Mustermann: Ware am Handy kontrolliert.");
    }

    @Test
    void ungueltigeAngaben() {
        long version = version(lieferung);
        erwarte(HttpStatus.BAD_REQUEST, "wie der Mangel geklärt",
                () -> klaerung.klaere(lieferung, erika, new KlaerungEingabe(version, null, null)));
        erwarte(HttpStatus.BAD_REQUEST, "wie der Mangel geklärt",
                () -> klaerung.klaere(lieferung, erika, new KlaerungEingabe(version, "'; DROP TABLE x", null)));
        erwarte(HttpStatus.BAD_REQUEST, "zu lang",
                () -> klaerung.klaere(lieferung, erika, new KlaerungEingabe(version, "GUTSCHRIFT", "x".repeat(501))));
        erwarte(HttpStatus.BAD_REQUEST, "unvollständig",
                () -> klaerung.klaere(lieferung, erika, new KlaerungEingabe(null, "GUTSCHRIFT", null)));
        erwarte(HttpStatus.BAD_REQUEST, "unvollständig", () -> klaerung.klaere(lieferung, erika, null));
        assertThat(nachweis(lieferung).lieferung().stand()).isEqualTo(LieferungStand.REKLAMATION_OFFEN);
    }

    @Test
    void veralteteFassungUndNichtsMehrOffen() {
        long version = version(lieferung);
        erwarte(HttpStatus.CONFLICT, "inzwischen geändert",
                () -> klaerung.klaere(lieferung, erika, new KlaerungEingabe(version + 1, "GUTSCHRIFT", null)));
        klaere(lieferung, "GUTSCHRIFT");
        erwarte(HttpStatus.CONFLICT, "inzwischen geändert",
                () -> klaerung.klaere(lieferung, erika, new KlaerungEingabe(version, "SO_BEHALTEN", null)));
        erwarte(HttpStatus.CONFLICT, "keine offene Reklamation", () -> klaere(lieferung, "SO_BEHALTEN"));
    }

    @Test
    void ohneKontrolleOderOhneLieferung() {
        Long offen = lieferschein("4712", ware(ROHR, "1"));
        Long rechnung = rechnung("RE-1");
        KlaerungEingabe eingabe = new KlaerungEingabe(0L, "GUTSCHRIFT", null);

        erwarte(HttpStatus.CONFLICT, "keine offene Reklamation", () -> klaerung.klaere(offen, erika, eingabe));
        for (Long id : new Long[] { 0L, -1L, Long.MAX_VALUE, rechnung }) {
            erwarte(HttpStatus.NOT_FOUND, "gibt es nicht", () -> klaerung.klaere(id, erika, eingabe));
        }
    }

    @Test
    @DisplayName("Lieferantenseite: geschlossen und wieder geöffnet – Stand und Verlauf folgen")
    void ueberDieLieferantenseite() {
        Long reklamation = reklamation(lieferung);

        assertThat(reklamationen.aendereStatus(reklamation, ReklamationStatus.ABGESCHLOSSEN, BUERO)).isTrue();
        assertThat(nachweis(lieferung).lieferung().stand()).isEqualTo(LieferungStand.GEKLAERT);
        assertThat(nachweis(lieferung).kontrolle().klaerung()).isNull();

        reklamationen.aendereStatus(reklamation, ReklamationStatus.IN_BEARBEITUNG, BUERO);
        assertThat(nachweis(lieferung).lieferung().stand()).isEqualTo(LieferungStand.REKLAMATION_OFFEN);

        assertThat(verlauf(lieferung)).containsExactly(
                "REKLAMATION Erika Mustermann: Reklamation Nr. " + reklamation + " wieder geöffnet.",
                "REKLAMATION Erika Mustermann: Reklamation Nr. " + reklamation + " abgeschlossen.",
                "KONTROLLIERT Max Mustermann: Ware am Handy kontrolliert.");
    }

    @Test
    @DisplayName("Im Büro geklärt, dann wieder geöffnet: Die alte Klärung gilt nicht mehr, steht aber im Verlauf")
    void wiederGeoeffnet() {
        klaere(lieferung, "GUTSCHRIFT");
        reklamationen.aendereStatus(reklamation(lieferung), ReklamationStatus.OFFEN, BUERO);
        assertThat(nachweis(lieferung).kontrolle().klaerung()).isNull();

        reklamationen.aendereStatus(reklamation(lieferung), ReklamationStatus.ABGESCHLOSSEN, BUERO);
        assertThat(nachweis(lieferung).kontrolle().klaerung()).isNull();
        assertThat(verlauf(lieferung)).anyMatch(z -> z.contains("Gutschrift vom Lieferanten"));
    }

    @Test
    void unveraenderterStatusUndUnbekannteReklamation() {
        reklamationen.aendereStatus(reklamation(lieferung), ReklamationStatus.OFFEN, BUERO);

        assertThat(verlauf(lieferung)).hasSize(1);
        assertThat(reklamationen.aendereStatus(-1L, ReklamationStatus.OFFEN, BUERO)).isFalse();
    }

    @Test
    @DisplayName("Kein Mitarbeiter am Benutzer: Im Verlauf steht der Anmeldename")
    void ohneMitarbeiter() {
        org.mockito.Mockito.doReturn(java.util.Optional.empty()).when(angemeldet)
                .handelnderMitarbeiter(org.mockito.ArgumentMatchers.any());

        reklamationen.aendereStatus(reklamation(lieferung), ReklamationStatus.STORNIERT, BUERO);
        reklamationen.aendereStatus(reklamation(lieferung), ReklamationStatus.OFFEN, null);

        String nr = "Reklamation Nr. " + reklamation(lieferung);
        assertThat(verlauf(lieferung)).startsWith("REKLAMATION Unbekannt: " + nr + " wieder geöffnet.",
                "REKLAMATION erika: " + nr + " storniert.");
    }
}
