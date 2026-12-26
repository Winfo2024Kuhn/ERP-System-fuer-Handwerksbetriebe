package org.example.kalkulationsprogramm.service.signatur;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.dto.signatur.FirmenstandardDto;
import org.example.kalkulationsprogramm.dto.signatur.PersonSignatur;
import org.example.kalkulationsprogramm.dto.signatur.SignaturDaten;
import org.example.kalkulationsprogramm.dto.signatur.SignaturPerson;
import org.example.kalkulationsprogramm.repository.EmailSignatureRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.SignaturFirmenstandardRepository;
import org.example.kalkulationsprogramm.repository.SignaturPersonAngabenRepository;
import org.example.kalkulationsprogramm.service.EmailSignatureService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/** Admin und Benutzer speichern im selben Moment – mit echten, getrennten Transaktionen. */
@DataJpaTest(showSql = false)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@Import({ FirmenstandardService.class, SignaturVorbelegung.class, SignaturAbgleich.class, PersonSignaturService.class,
        EmailSignatureService.class, SignaturAbgleichJpaTest.Uhr.class })
class SignaturGleichzeitigTest {

    private static final SignaturDaten FIRMA = SignaturDaten.builder().vorlage("kompakt").firma("Alt GmbH").build();

    @Autowired PlatformTransactionManager transaktionen;
    @Autowired FirmenstandardService firmenstandard;
    @Autowired PersonSignaturService personen;
    @Autowired FrontendUserProfileRepository profile;
    @Autowired EmailSignatureRepository signaturen;
    @Autowired SignaturPersonAngabenRepository angaben;
    @Autowired SignaturFirmenstandardRepository standards;

    @AfterEach
    void aufraeumen() {
        angaben.deleteAll();
        profile.findAll().forEach(p -> {
            p.setDefaultSignature(null);
            profile.save(p);
        });
        signaturen.deleteAll();
        profile.deleteAll();
        standards.deleteAll();
    }

    @Test
    @DisplayName("Der Benutzer wartet auf den Admin und bekommt dann dessen neuen Stand – keinen 409")
    void benutzerWaehrendAdminSpeichert() throws Exception {
        FrontendUserProfile max = new FrontendUserProfile();
        max.setDisplayName("Max Mustermann");
        Long id = profile.save(max).getId();
        Long version = firmenstandard.speichern(new FirmenstandardDto.Speichern(FIRMA, false, false, null), "Chef").standard().version();

        CompletableFuture<PersonSignatur> benutzer = new TransactionTemplate(transaktionen).execute(status -> {
            firmenstandard.speichern(new FirmenstandardDto.Speichern(FIRMA.toBuilder().firma("Neu GmbH").build(), false, false, version), "Chef");
            CompletableFuture<PersonSignatur> laeuft = CompletableFuture.supplyAsync(
                    () -> personen.speichern(id, new SignaturPerson(null, "Meister", null, null, null, null, null)));
            try {
                TimeUnit.MILLISECONDS.sleep(500);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            assertThat(laeuft).isNotDone();
            return laeuft;
        });

        assertThat(benutzer.get(10, TimeUnit.SECONDS).html()).contains("Neu GmbH", "Meister");
    }
}
