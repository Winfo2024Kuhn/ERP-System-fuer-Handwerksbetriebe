package org.example.kalkulationsprogramm.service.anmeldecode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.dto.Mitarbeiter.AnmeldeCodeDto;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.mail.MailSecretService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith({ MockitoExtension.class, OutputCaptureExtension.class })
class AnmeldeCodesTest {

    private static final String CODE = "3f2b9c1e-8a4d-4e7f-9b6a-1c2d3e4f5a6b";
    private static final MailSecretService MIT_SCHLUESSEL = new MailSecretService("0123456789abcdef0123456789abcdef");
    private static final MailSecretService OHNE_SCHLUESSEL = new MailSecretService("");

    @Mock
    MitarbeiterRepository repository;

    AnmeldeCodes codes;
    Mitarbeiter max;

    @BeforeEach
    void setUp() {
        codes = new AnmeldeCodes(repository, MIT_SCHLUESSEL);
        max = new Mitarbeiter();
        max.setId(7L);
        max.setVorname("Max");
        max.setNachname("Mustermann");
        max.setArt(MitarbeiterArt.MENSCH);
    }

    @Test
    void suchtNurUeberDenHashAuchInGrossbuchstaben() {
        given(repository.findAktivenMenschZumAnmeldeCodeHash(AnmeldeCodeHash.von(CODE))).willReturn(Optional.of(max));

        assertThat(codes.findeAktiven(CODE.toUpperCase())).contains(max);
        assertThat(codes.findeAktiven(" " + CODE + " ")).contains(max);
    }

    @Test
    void leererCodeFindetNiemandenOhneDatenbank() {
        assertThat(codes.findeAktiven(null)).isEmpty();
        assertThat(codes.findeAktiven("  ")).isEmpty();
        assertThat(codes.findeAktivenZumSperren(null)).isEmpty();
        verify(repository, never()).findAktivenMenschZumAnmeldeCodeHash(any());
    }

    @Test
    void sperrtUeberDenHash() {
        given(repository.findAktivenMenschZumAnmeldeCodeHashForUpdate(AnmeldeCodeHash.von(CODE))).willReturn(Optional.of(max));

        assertThat(codes.findeAktivenZumSperren(CODE)).contains(max);
    }

    @Test
    void neuerCodeErsetztHashUndVerschluesselteFassung() {
        max.setAnmeldeCodeHash(AnmeldeCodeHash.von(CODE));
        max.setAnmeldeCodeVerschluesselt(MIT_SCHLUESSEL.encrypt(CODE));
        given(repository.findById(7L)).willReturn(Optional.of(max));

        AnmeldeCodeDto neu = codes.erneuere(7L, 42L);

        assertThat(neu.vorhanden()).isTrue();
        assertThat(neu.anzeigbar()).isTrue();
        assertThat(neu.code()).isNotEqualTo(CODE).matches(AnmeldeCodeHash::istCodeFormat);
        assertThat(max.getAnmeldeCodeHash()).isEqualTo(AnmeldeCodeHash.von(neu.code())).isNotEqualTo(AnmeldeCodeHash.von(CODE));
        assertThat(MIT_SCHLUESSEL.decrypt(max.getAnmeldeCodeVerschluesselt())).isEqualTo(neu.code());
        assertThat(max.getAnmeldeCodeVerschluesselt()).doesNotContain(neu.code());
        verify(repository).save(max);
    }

    @Test
    void neuerCodeWirdOhneCodeProtokolliert(CapturedOutput ausgabe) {
        given(repository.findById(7L)).willReturn(Optional.of(max));

        AnmeldeCodeDto neu = codes.erneuere(7L, 42L);

        assertThat(ausgabe.getOut()).contains("Mitarbeiter 7", "Benutzer 42")
                .doesNotContain(neu.code()).doesNotContain(max.getAnmeldeCodeHash()).doesNotContain("Mustermann");
    }

    @Test
    void ohneSchluesselZeigtDieErzeugungDenCodeGenauEinmal() {
        codes = new AnmeldeCodes(repository, OHNE_SCHLUESSEL);
        given(repository.findById(7L)).willReturn(Optional.of(max));

        AnmeldeCodeDto neu = codes.erneuere(7L, 42L);

        assertThat(neu).extracting(AnmeldeCodeDto::vorhanden, AnmeldeCodeDto::anzeigbar).containsExactly(true, false);
        assertThat(neu.code()).isNotNull();
        assertThat(max.getAnmeldeCodeHash()).isEqualTo(AnmeldeCodeHash.von(neu.code()));
        assertThat(max.getAnmeldeCodeVerschluesselt()).isNull();
        assertThat(codes.zeige(7L)).isEqualTo(new AnmeldeCodeDto(true, false, null));
    }

    @Test
    void zeigtDenEntschluesseltenCode() {
        max.setAnmeldeCodeHash(AnmeldeCodeHash.von(CODE));
        max.setAnmeldeCodeVerschluesselt(MIT_SCHLUESSEL.encrypt(CODE));
        given(repository.findById(7L)).willReturn(Optional.of(max));

        assertThat(codes.zeige(7L)).isEqualTo(new AnmeldeCodeDto(true, true, CODE));
        assertThat(codes.anzeigbarerCode(7L)).contains(CODE);
    }

    @Test
    void ohneCodeIstNichtsVorhanden() {
        given(repository.findById(7L)).willReturn(Optional.of(max));

        assertThat(codes.zeige(7L)).isEqualTo(new AnmeldeCodeDto(false, false, null));
        assertThat(codes.anzeigbarerCode(7L)).isEmpty();
    }

    @Test
    void codeOhneVerschluesselteFassungIstNichtAnzeigbar() {
        max.setAnmeldeCodeHash(AnmeldeCodeHash.von(CODE));
        given(repository.findById(7L)).willReturn(Optional.of(max));

        assertThat(codes.zeige(7L)).isEqualTo(new AnmeldeCodeDto(true, false, null));
    }

    @Test
    void ohneSchluesselIstEinVerschluesselterCodeNichtAnzeigbar() {
        max.setAnmeldeCodeHash(AnmeldeCodeHash.von(CODE));
        max.setAnmeldeCodeVerschluesselt(MIT_SCHLUESSEL.encrypt(CODE));
        given(repository.findById(7L)).willReturn(Optional.of(max));

        assertThat(new AnmeldeCodes(repository, OHNE_SCHLUESSEL).zeige(7L)).isEqualTo(new AnmeldeCodeDto(true, false, null));
    }

    @Test
    void mitAnderemSchluesselIstDerCodeNichtAnzeigbar() {
        max.setAnmeldeCodeHash(AnmeldeCodeHash.von(CODE));
        max.setAnmeldeCodeVerschluesselt(new MailSecretService("fedcba9876543210fedcba9876543210").encrypt(CODE));
        given(repository.findById(7L)).willReturn(Optional.of(max));

        assertThat(codes.zeige(7L)).isEqualTo(new AnmeldeCodeDto(true, false, null));
    }

    @Test
    void verschluesselteFassungEinesAnderenCodesWirdNichtAngezeigt() {
        max.setAnmeldeCodeHash(AnmeldeCodeHash.von(CODE));
        max.setAnmeldeCodeVerschluesselt(MIT_SCHLUESSEL.encrypt("00000000-0000-4000-8000-000000000000"));
        given(repository.findById(7L)).willReturn(Optional.of(max));

        assertThat(codes.zeige(7L)).isEqualTo(new AnmeldeCodeDto(true, false, null));
    }

    @Test
    void systemMitarbeiterUndUnbekannteIdGebenNichtGefunden() {
        Mitarbeiter system = new Mitarbeiter();
        system.setArt(MitarbeiterArt.SYSTEM);
        system.setSystemKennung("__SYSTEM_FUNNEL__");
        given(repository.findById(1L)).willReturn(Optional.of(system));
        given(repository.findById(Long.MAX_VALUE)).willReturn(Optional.empty());

        for (long id : new long[] { 1L, Long.MAX_VALUE }) {
            assertThatThrownBy(() -> codes.zeige(id)).isInstanceOfSatisfying(ResponseStatusException.class,
                    e -> assertThat(e.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
            assertThatThrownBy(() -> codes.erneuere(id, 42L)).isInstanceOf(ResponseStatusException.class);
        }
        assertThat(codes.anzeigbarerCode(1L)).isEmpty();
        verify(repository, never()).save(any());
    }

    @Test
    void systemKennungMeldetNiemandenAn() {
        assertThat(codes.findeAktiven("__SYSTEM_FUNNEL__")).isEmpty();
        verify(repository).findAktivenMenschZumAnmeldeCodeHash(anyString());
    }
}
