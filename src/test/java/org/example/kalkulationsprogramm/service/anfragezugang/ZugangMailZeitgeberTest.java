package org.example.kalkulationsprogramm.service.anfragezugang;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageNotiz;
import org.example.kalkulationsprogramm.domain.AnfrageZugangMail;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.AnfrageNotizRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.service.anfragezugang.WartendeZugangMails.Versuch;
import org.example.kalkulationsprogramm.service.mail.AnfrageMailVersand;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.server.ResponseStatusException;

class ZugangMailZeitgeberTest {

    private static final String MAX = "max@example.com";

    private final WartendeZugangMails wartende = mock(WartendeZugangMails.class);
    private final AnfrageRepository anfragen = mock(AnfrageRepository.class);
    private final MitarbeiterRepository mitarbeiter = mock(MitarbeiterRepository.class);
    private final AnfrageMailVersand mailVersand = mock(AnfrageMailVersand.class);
    private final AnfrageNotizRepository notizen = mock(AnfrageNotizRepository.class);
    private final ZugangVorgaenge vorgaenge = new ZugangVorgaenge();
    private final Mitarbeiter verfasser = new Mitarbeiter();
    private final Anfrage anfrage = new Anfrage();
    private final AnfrageZugangMail mail = mail(1L, MAX, 1);

    @BeforeEach
    void setUp() {
        anfrage.setId(42L);
        anfrage.setKundenEmails(new ArrayList<>(List.of("Max@example.com", "erika@example.com")));
        given(anfragen.findById(42L)).willReturn(Optional.of(anfrage));
        given(mitarbeiter.findById(9L)).willReturn(Optional.of(verfasser));
        given(wartende.faellige()).willReturn(List.of(mail));
        given(wartende.beginneVersuch(1L)).willReturn(Optional.of(new Versuch(mail, true)));
        given(mailVersand.versende(any(), any())).willReturn(true);
    }

    private static AnfrageZugangMail mail(long id, String email, int versuche) {
        AnfrageZugangMail mail = new AnfrageZugangMail();
        mail.setId(id);
        mail.setAnfrageId(42L);
        mail.setMitarbeiterId(9L);
        mail.setEmail(email);
        mail.setBetreff("Dein Zugang");
        mail.setHtml("<p>Hallo Max</p>");
        mail.setVersuche(versuche);
        return mail;
    }

    private ZugangMailZeitgeber zeitgeber(String adresse) {
        return new ZugangMailZeitgeber(new AnfrageZugangEinstellungen(adresse, "geheim", "demo", "Demo"), wartende, vorgaenge,
                anfragen, mitarbeiter, mailVersand, new ZugangNotizen(notizen));
    }

    private final ZugangMailZeitgeber zeitgeber = zeitgeber("https://zugang.example.com");

    private void takt() {
        zeitgeber.verschickeFaellige();
    }

    @Test
    void ohneEinrichtungKeineAbfrage() {
        zeitgeber("").verschickeFaellige();

        verifyNoInteractions(wartende, anfragen, mailVersand);
    }

    @Test
    void merktDenVersuchVorVerschicktUndLoeschtDanach() {
        takt();

        var reihenfolge = inOrder(wartende, mailVersand);
        reihenfolge.verify(wartende).beginneVersuch(1L);
        reihenfolge.verify(mailVersand).versende(anfrage, new AnfrageMailVersand.Mail(MAX, "Dein Zugang", "<p>Hallo Max</p>")
                .mitZeitlimit(Duration.ofMinutes(2)));
        reihenfolge.verify(wartende).loesche(mail);
        verifyNoInteractions(notizen);
    }

    /** Der Eintrag ist noch da, die Mail aber schon draußen: nur noch löschen, bis es klappt. */
    @Test
    void laesstSichDerEintragNichtLoeschenGehtDieMailNichtNochEinmalRaus() {
        doThrow(new IllegalStateException("Datenbank weg")).doThrow(new IllegalStateException("Datenbank weg")).doNothing()
                .when(wartende).loesche(mail);

        takt();
        takt();
        takt();

        verify(mailVersand, times(1)).versende(any(), any());
        verify(wartende, times(1)).beginneVersuch(1L);
        verify(wartende, times(3)).loesche(mail);
        verifyNoInteractions(notizen);
    }

    @Test
    void gescheiterterVersuchBleibtStehen() {
        mail.setVersuche(2);
        given(mailVersand.versende(any(), any())).willReturn(false);

        takt();

        verify(wartende, never()).loesche(any());
        verifyNoInteractions(notizen);
    }

    @Test
    void nachDemDrittenFehlversuchGibtEsEineNotiz() {
        mail.setVersuche(3);
        given(mailVersand.versende(any(), any())).willReturn(false);

        takt();

        verify(wartende).loesche(mail);
        assertNotiz();
    }

    @Test
    void zuAlteOderZuOftVersuchteMailWirdNurNochGemeldet() {
        given(wartende.beginneVersuch(1L)).willReturn(Optional.of(new Versuch(mail, false)));

        takt();

        verifyNoInteractions(mailVersand);
        verify(wartende).loesche(mail);
        assertNotiz();
    }

    private void assertNotiz() {
        ArgumentCaptor<AnfrageNotiz> notiz = ArgumentCaptor.forClass(AnfrageNotiz.class);
        verify(notizen).save(notiz.capture());
        assertThat(notiz.getValue().getNotiz()).isEqualTo("Demo: Die Mail an max@example.com ging nicht raus. "
                + "Bitte noch einmal verlängern oder selbst schreiben.");
        assertThat(notiz.getValue().getAnfrage()).isSameAs(anfrage);
        assertThat(notiz.getValue().getMitarbeiter()).isSameAs(verfasser);
        assertThat(notiz.getValue().isMobileSichtbar()).isFalse();
    }

    /** Zwischen Liste und Versand entzogen oder ersetzt. */
    @Test
    void inzwischenWegOderVerschoben() {
        given(wartende.beginneVersuch(1L)).willReturn(Optional.empty());

        takt();

        verifyNoInteractions(mailVersand, notizen);
    }

    @Test
    void waehrendEinesKlicksWartetDieMailAufDenNaechstenTakt() {
        vorgaenge.einmal(MAX, "entziehen|42", () -> {
            takt();
            return null;
        });

        verify(wartende, never()).beginneVersuch(any());
        verifyNoInteractions(mailVersand);
    }

    @Test
    void waehrendDesVersandsIstDieAdresseGesperrt() {
        given(mailVersand.versende(any(), any())).willAnswer(aufruf -> {
            assertThatThrownBy(() -> vorgaenge.einmal(MAX, "entziehen|42", () -> null))
                    .isInstanceOf(ResponseStatusException.class);
            return true;
        });

        takt();

        verify(wartende).loesche(mail);
    }

    @Test
    void anGeaenderteAdresseGehtNichtsMehr() {
        anfrage.getKundenEmails().remove("Max@example.com");

        takt();

        verify(wartende).loesche(mail);
        verifyNoInteractions(mailVersand, notizen);
    }

    @Test
    void einFehlerHaeltDieAnderenNichtAuf() {
        AnfrageZugangMail zweite = mail(2L, "erika@example.com", 1);
        given(wartende.faellige()).willReturn(List.of(mail, zweite));
        given(wartende.beginneVersuch(2L)).willReturn(Optional.of(new Versuch(zweite, true)));
        doThrow(new IllegalStateException("Datenbank weg")).when(wartende).beginneVersuch(1L);

        takt();

        verify(wartende).loesche(zweite);
    }
}
