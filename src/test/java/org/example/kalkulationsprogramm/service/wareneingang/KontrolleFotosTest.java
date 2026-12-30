package org.example.kalkulationsprogramm.service.wareneingang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.example.kalkulationsprogramm.domain.WareneingangMangel.BESCHAEDIGT;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.stream.Stream;
import org.example.kalkulationsprogramm.domain.LieferantBild;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.domain.WareneingangFoto;
import org.example.kalkulationsprogramm.dto.WareneingangDto.KontrolleErgebnis;
import org.example.kalkulationsprogramm.dto.WareneingangDto.PositionEingabe;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.FileSystemUtils;

/** Fotos zur Kontrolle: am Mangel auch an der Reklamation, nie doppelt, nur eigene Kontrollen. */
class KontrolleFotosTest extends WareneingangTestBasis {

    @Test
    void fotoAmMangelHaengtAuchAnDerReklamation() throws Exception {
        KontrolleErgebnis kontrolle = mitMangelUndKorrektur();

        fotos.speichere(max, kontrolle.kontrolle().id(), UUID.randomUUID(), kontrolle.positionen().get(0).id(), foto());
        fotos.speichere(max, kontrolle.kontrolle().id(), UUID.randomUUID(), kontrolle.positionen().get(1).id(), foto());
        fotos.speichere(max, kontrolle.kontrolle().id(), UUID.randomUUID(), null, foto());

        tx.executeWithoutResult(s -> {
            LieferantReklamation r = em.find(LieferantReklamation.class, kontrolle.kontrolle().reklamationId());
            assertThat(r.getBilder()).singleElement().satisfies(b -> {
                assertThat(b.getHochgeladenVon().getId()).isEqualTo(max);
                assertThat(b.getGespeicherterDateiname()).endsWith("_Rohr.jpg").doesNotContain("..", "/");
            });
        });
        assertThat(zaehle("WareneingangFoto")).isEqualTo(3);
        assertThat(dateien()).isEqualTo(3);
    }

    @Test
    void dieselbeFotoIdErgibtKeinZweitesFoto() throws Exception {
        Long id = mitMangelUndKorrektur().kontrolle().id();
        UUID fotoId = UUID.randomUUID();
        Long erstes = fotos.speichere(max, id, fotoId, null, foto()).id();
        einstellung.speichere(false);
        assertThat(fotos.speichere(max, id, fotoId, null, foto()).id()).isEqualTo(erstes);
        assertThat(zaehle("LieferantBild")).isEqualTo(1);
        assertThat(dateien()).isEqualTo(1);
    }

    @Test
    void nurEigeneKontrollenUndNurMitRecht() {
        Long id = mitMangelUndKorrektur().kontrolle().id();
        erwarte(HttpStatus.NOT_FOUND, "gibt es nicht mehr",
                () -> fotos.speichere(erika, id, UUID.randomUUID(), null, foto()));
        erwarte(HttpStatus.NOT_FOUND, "gibt es nicht mehr",
                () -> fotos.speichere(max, 999_999L, UUID.randomUUID(), null, foto()));
        darf(LieferantDokumentTyp.RECHNUNG);
        erwarte(HttpStatus.FORBIDDEN, "Lieferscheine", () -> fotos.speichere(max, id, UUID.randomUUID(), null, foto()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"image/svg+xml", "text/html", "application/pdf"})
    void nurBilder(String typ) {
        Long id = mitMangelUndKorrektur().kontrolle().id();
        erwarte(HttpStatus.BAD_REQUEST, "Foto", () -> fotos.speichere(max, id, UUID.randomUUID(), null,
                new MockMultipartFile("datei", "x.svg", typ, new byte[] {1})));
        erwarte(HttpStatus.BAD_REQUEST, "Foto", () -> fotos.speichere(max, id, UUID.randomUUID(), null, null));
        erwarte(HttpStatus.BAD_REQUEST, "ungültig", () -> fotos.speichere(max, id, null, null, foto()));
    }

    @Test
    void positionEinerAnderenKontrolle400() {
        KontrolleErgebnis eine = mitMangelUndKorrektur();
        Long ls2 = lieferschein("LS-2");
        Long andere = erfassung.speichere(max, ls2, allesPasst(ls2)).kontrolle().id();
        erwarte(HttpStatus.BAD_REQUEST, "Position",
                () -> fotos.speichere(max, andere, UUID.randomUUID(), eine.positionen().getFirst().id(), foto()));
    }

    @Test
    void hoechstensZwanzig() throws Exception {
        Long id = mitMangelUndKorrektur().kontrolle().id();
        for (int i = 0; i < 20; i++) {
            fotos.speichere(max, id, UUID.randomUUID(), null, foto());
        }
        erwarte(HttpStatus.BAD_REQUEST, "20", () -> fotos.speichere(max, id, UUID.randomUUID(), null, foto()));
        assertThat(dateien()).isEqualTo(20);
    }

    /** Löscht das Büro die Reklamation, bleiben Kontrolle und Foto-Eintrag ohne Verweis stehen. */
    @Test
    void geloeschteReklamationLaesstDieKontrolleStehen() throws Exception {
        KontrolleErgebnis k = mitMangelUndKorrektur();
        fotos.speichere(max, k.kontrolle().id(), UUID.randomUUID(), k.positionen().getFirst().id(), foto());
        tx.executeWithoutResult(s -> em.remove(em.find(LieferantReklamation.class, k.kontrolle().reklamationId())));

        LieferantBild amFoto = tx.execute(s -> em.createQuery("FROM WareneingangFoto", WareneingangFoto.class)
                .getSingleResult().getBild());
        assertThat(amFoto).isNull();
        assertThat(zaehle("WareneingangKontrolle")).isEqualTo(1);
        fotos.speichere(max, k.kontrolle().id(), UUID.randomUUID(), k.positionen().getFirst().id(), foto());
        LieferantReklamation amBild = tx.execute(s -> em.createQuery("FROM LieferantBild", LieferantBild.class)
                .getSingleResult().getReklamation());
        assertThat(amBild).isNull();
    }

    private KontrolleErgebnis mitMangelUndKorrektur() {
        Long ls = lieferschein("LS-1");
        return erfassung.speichere(max, ls, eingabe(ls,
                new PositionEingabe(null, ROHR, null, null, null, BESCHAEDIGT, null),
                new PositionEingabe(null, FLACHSTAHL, null, null, null, null, null)));
    }

    private static MockMultipartFile foto() {
        return new MockMultipartFile("datei", "../../Rohr", "image/jpeg", new byte[] {1, 2, 3});
    }

    private Path ordner() {
        return ABLAGE.resolve("lieferanten").resolve(lieferant.toString());
    }

    @AfterEach
    void dateienLoeschen() throws IOException {
        FileSystemUtils.deleteRecursively(ordner());
    }

    private long dateien() throws IOException {
        try (Stream<Path> alle = Files.walk(ordner())) {
            return alle.filter(Files::isRegularFile).count();
        }
    }
}
