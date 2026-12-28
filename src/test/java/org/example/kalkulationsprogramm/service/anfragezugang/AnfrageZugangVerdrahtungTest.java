package org.example.kalkulationsprogramm.service.anfragezugang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import java.time.Clock;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.repository.AnfrageNotizRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AnfrageZugangMailRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.mail.AnfrageMailVersand;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import tools.jackson.databind.json.JsonMapper;

/** Die Beans starten mit und ohne Einrichtung; ohne Einrichtung ist die Funktion unsichtbar. */
@ExtendWith(OutputCaptureExtension.class)
class AnfrageZugangVerdrahtungTest {

    private final AnfrageRepository anfragen = mock(AnfrageRepository.class);
    private final ApplicationContextRunner programm = new ApplicationContextRunner()
            .withBean(AnfrageRepository.class, () -> anfragen)
            .withBean(AnfrageNotizRepository.class, () -> mock(AnfrageNotizRepository.class))
            .withBean(AnfrageZugangMailRepository.class, () -> mock(AnfrageZugangMailRepository.class))
            .withBean(MitarbeiterRepository.class, () -> mock(MitarbeiterRepository.class))
            .withBean(AnfrageMailVersand.class, () -> mock(AnfrageMailVersand.class))
            .withBean(Clock.class, Clock::systemDefaultZone)
            .withBean(JsonMapper.class, () -> JsonMapper.builder().build())
            .withUserConfiguration(AnfrageZugangEinstellungen.class, ZugangDienstClient.class, AnfrageZugangService.class,
                    WartendeZugangMails.class, ZugangNotizen.class, ZugangVorgaenge.class, ZugangMailZeitgeber.class);

    AnfrageZugangVerdrahtungTest() {
        Anfrage anfrage = new Anfrage();
        anfrage.setBauvorhaben("Demo-Zugang");
        given(anfragen.findById(1L)).willReturn(Optional.of(anfrage));
    }

    @Test
    void ohneEinstellungenAusUndOhneHinweisImLog(CapturedOutput log) {
        programm.run(kontext -> assertThat(kontext.getBean(AnfrageZugangService.class).stand(1L).sichtbar()).isFalse());

        assertThat(log).doesNotContain("Freigabe-Dienst ist aus");
    }

    @Test
    void vollstaendigEingerichtetSichtbar() {
        programm.withPropertyValues("anfrage.zugang.base-url=https://zugang.example.com", "anfrage.zugang.api-key=geheim",
                "anfrage.zugang.stichwort=demo", "anfrage.zugang.bezeichnung=Demo").run(kontext -> {
                    var stand = kontext.getBean(AnfrageZugangService.class).stand(1L);
                    assertThat(stand.sichtbar()).isTrue();
                    assertThat(stand.bezeichnung()).isEqualTo("Demo");
                });
    }

    @Test
    void halbEingerichtetWarntImLogOhneSchluessel(CapturedOutput log) {
        programm.withPropertyValues("anfrage.zugang.api-key=streng-geheim")
                .run(kontext -> assertThat(kontext.getBean(AnfrageZugangService.class).stand(1L).sichtbar()).isFalse());

        assertThat(log).contains("Freigabe-Dienst ist aus").doesNotContain("streng-geheim");
    }
}
