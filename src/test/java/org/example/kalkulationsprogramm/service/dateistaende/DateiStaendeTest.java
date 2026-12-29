package org.example.kalkulationsprogramm.service.dateistaende;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** {@link DateiStaendeTestfaelle} auf H2. */
@DataJpaTest
// Auch für die Methoden hier: Sonst gälte die Test-Transaktion von @DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class DateiStaendeTest extends DateiStaendeTestfaelle {

    @DynamicPropertySource
    static void ordner(DynamicPropertyRegistry r) {
        r.add("file.upload-dir", UPLOADS::toString);
    }

    /**
     * Umzug oder Rückspielen: Die Uploads sind schon da, die Datenbank ist noch leer. Nur auf H2, weil die
     * PostgreSQL-Datenbank der CI Dokumente anderer Tests enthalten kann.
     */
    @Test
    void leereDatenbankLaesstAlleStandDateienLiegen() throws IOException {
        verwaltung.schalte(name, true);
        Path stand = UPLOADS.resolve("staende").resolve(name).resolve("1.xlsx");
        Path ohneKopf = Files.createDirectories(UPLOADS.resolve("staende/abc.sza")).resolve("1.sza");
        Files.writeString(ohneKopf, "Halle 1");
        dokumente.deleteAll();
        assertThat(anfrageDokumente.count()).isZero();

        aufraeumung.raeumeAuf();

        assertThat(stand).hasContent("Stand 1");
        assertThat(ohneKopf).hasContent("Halle 1");
        assertThat(koepfe.findAll()).hasSize(1);

        lege("pdf");
        aufraeumung.raeumeAuf();
        assertThat(stand).doesNotExist();
        assertThat(ohneKopf).doesNotExist();
    }
}
