package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.example.kalkulationsprogramm.domain.LieferantBild;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.ReklamationStatus;
import org.example.kalkulationsprogramm.dto.WareneingangBueroDto.Position;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/** Eine Reklamation aus einer Kontrolle gehört für immer zum Nachweis, auch wenn eine neuere sie abgelöst hat. */
class ReklamationHerkunftTest extends WareneingangBueroTestBasis {

    private static final String NICHT_LOESCHEN = "Diese Reklamation gehört zu einer Wareneingangskontrolle. "
            + "Schließ sie ab, statt sie zu löschen.";
    private Long lieferung;
    private Long erste;

    @BeforeEach
    void mangelGemeldet() {
        lieferung = lieferschein("4711", ware(ROHR, "10"), ware(FLACHSTAHL, "5"));
        meldeFalscheMenge(lieferung, ROHR, "8");
        erste = reklamation(lieferung);
    }

    @Test
    @DisplayName("Aus einer Kontrolle: Löschen abgelehnt, Text und Foto bleiben im Nachweis")
    void ausKontrolleBleibt() throws Exception {
        Long bild = fotografiere(lieferung, ROHR);

        erwarte(HttpStatus.CONFLICT, NICHT_LOESCHEN, () -> reklamationen.loesche(erste));
        erwarte(HttpStatus.CONFLICT, "Dieses Foto gehört zu einer Wareneingangskontrolle",
                () -> bilder.loesche(lieferant, bild));

        assertThat(nachweis(lieferung).kontrolle().reklamation().id()).isEqualTo(erste);
        assertThat(nachweis(lieferung).fotos()).hasSize(1);
        assertThat(tx.<Boolean>execute(s -> bilder.datei(em.find(LieferantBild.class, bild)).isPresent())).isTrue();
    }

    @Test
    @DisplayName("Von Hand angelegt: Reklamation und Foto lassen sich löschen")
    void vonHandLoeschbar() {
        LieferantReklamation vonHand = new LieferantReklamation();
        vonHand.setLieferant(tx.execute(s -> em.find(Lieferanten.class, lieferant)));
        Long id = speichere(vonHand).getId();
        Long bild = speichere(bild(vonHand)).getId();
        assertThat(bilder.loesche(lieferant, bild)).isTrue();
        speichere(bild(vonHand));

        assertThat(reklamationen.loesche(id)).isTrue();

        assertThat(zaehle("LieferantBild")).isZero();
        assertThat(reklamationen.loesche(id)).isFalse();
        assertThat(reklamationen.loesche(-1L)).isFalse();
    }

    @Test
    @DisplayName("Von einer neueren abgelöst: nicht löschbar, nicht wieder zu öffnen, Änderungen stehen im Verlauf")
    void abgeloest() {
        klaere(lieferung, "SO_BEHALTEN");
        berichtige(lieferung, "Riss gesehen", neu(lieferung, FLACHSTAHL, "5", "BESCHAEDIGT", null));
        Long zweite = reklamation(lieferung);
        assertThat(zweite).isNotEqualTo(erste);

        erwarte(HttpStatus.CONFLICT, NICHT_LOESCHEN, () -> reklamationen.loesche(erste));
        for (ReklamationStatus offen : new ReklamationStatus[] { ReklamationStatus.OFFEN,
                ReklamationStatus.IN_BEARBEITUNG }) {
            erwarte(HttpStatus.CONFLICT, "neuere Reklamation (Nr. " + zweite + ")",
                    () -> reklamationen.aendereStatus(erste, offen, BUERO));
        }

        reklamationen.aendereStatus(erste, ReklamationStatus.STORNIERT, BUERO);
        klaere(lieferung, "GUTSCHRIFT");
        reklamationen.aendereStatus(erste, ReklamationStatus.ABGESCHLOSSEN, BUERO);

        assertThat(nachweis(lieferung).kontrolle().klaerung()).as("gehört zur neueren").isNotNull();
        assertThat(verlauf(lieferung)).startsWith(
                "REKLAMATION Erika Mustermann: Reklamation Nr. " + erste + " abgeschlossen.",
                "GEKLAERT Erika Mustermann: Mangel geklärt (Reklamation Nr. " + zweite
                        + "): Gutschrift vom Lieferanten.",
                "REKLAMATION Erika Mustermann: Reklamation Nr. " + erste + " storniert.",
                "REKLAMATION Erika Mustermann: Reklamation Nr. " + zweite + " angelegt.");
    }

    @Test
    @DisplayName("Im Nachweis ist nur der Mangel offen, den die offene Reklamation meldet")
    void mangelOffen() {
        assertThat(offene()).containsExactly(ROHR);

        klaere(lieferung, "SO_BEHALTEN");
        assertThat(offene()).isEmpty();
        berichtige(lieferung, "Riss gesehen", neu(lieferung, FLACHSTAHL, "5", "BESCHAEDIGT", null));
        assertThat(zeile(lieferung, ROHR).mangel()).as("geklärt, bleibt aber im Nachweis").isNotNull();
        assertThat(offene()).containsExactly(FLACHSTAHL);

        reklamationen.aendereStatus(reklamation(lieferung), ReklamationStatus.STORNIERT, BUERO);
        assertThat(zeile(lieferung, FLACHSTAHL).mangel()).isNotNull();
        assertThat(offene()).isEmpty();
    }

    private List<String> offene() {
        return nachweis(lieferung).positionen().stream().filter(Position::mangelOffen).map(Position::bezeichnung)
                .toList();
    }

    @Test
    @DisplayName("Jeder Statuswechsel zählt die Fassung hoch: Wer im Büro noch die alte sieht, bekommt 409")
    void fassungZaehltMit() {
        long vorher = version(lieferung);
        reklamationen.aendereStatus(erste, ReklamationStatus.IN_BEARBEITUNG, BUERO);
        long inBearbeitung = version(lieferung);
        assertThat(inBearbeitung).isGreaterThan(vorher);

        reklamationen.aendereStatus(erste, ReklamationStatus.IN_BEARBEITUNG, BUERO);
        assertThat(version(lieferung)).as("nichts geändert").isEqualTo(inBearbeitung);

        reklamationen.aendereStatus(erste, ReklamationStatus.ABGESCHLOSSEN, BUERO);
        assertThat(version(lieferung)).isGreaterThan(inBearbeitung);
    }

    private LieferantBild bild(LieferantReklamation reklamation) {
        LieferantBild bild = new LieferantBild();
        bild.setLieferant(reklamation.getLieferant());
        bild.setReklamation(reklamation);
        bild.setOriginalDateiname("foto.jpg");
        bild.setGespeicherterDateiname("foto.jpg");
        return bild;
    }
}
