package org.example.kalkulationsprogramm.service.skonto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Skonto;
import org.example.kalkulationsprogramm.domain.Steuerart;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class SkontoMailtexteTest {

    private static final LocalDate DATUM = LocalDate.of(2027, 1, 2);

    private final AusgangsGeschaeftsDokumentRepository dokumente = mock(AusgangsGeschaeftsDokumentRepository.class);
    private final AusgangsGeschaeftsDokumentService service = mock(AusgangsGeschaeftsDokumentService.class);
    private final SkontoMailtexte mailtexte = new SkontoMailtexte(dokumente, service);
    private final AusgangsGeschaeftsDokument dokument = new AusgangsGeschaeftsDokument();

    @BeforeEach
    void setUp() {
        dokument.setTyp(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        dokument.setDokumentNummer("RE-2027-001");
        dokument.setDatum(DATUM);
        dokument.setBetragNetto(new BigDecimal("1000.00"));
        dokument.setBetragBrutto(new BigDecimal("1190.00"));
        dokument.wendeSteuerartAn(Steuerart.REGEL);
        dokument.uebernimmSkonto(new Skonto(new BigDecimal("2"), 10));
        when(dokumente.findById(5L)).thenReturn(Optional.of(dokument));
        when(service.angezeigterBrutto(dokument)).thenReturn(new BigDecimal("1190.00"));
    }

    /** Im Entwurf kann noch der alte Betrag gespeichert sein; die Mail nennt den, den Editor und PDF zeigen. */
    @Test
    void schlussrechnungNenntDenRestAusDemPdfNichtDenGespeichertenBetrag() {
        dokument.setTyp(AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG);
        when(service.angezeigterBrutto(dokument)).thenReturn(new BigDecimal("500.00"));

        assertThat(mailtexte.fuer("SCHLUSSRECHNUNG", 5L, "RE-2027-001", null))
                .containsEntry("SKONTO_BETRAG", "10,00 €").containsEntry("SKONTO_ZAHLBETRAG", "490,00 €");
    }

    @Test
    void rechnungNenntFristUndBetragWieImPdf() {
        assertThat(mailtexte.fuer("RECHNUNG", 5L, "RE-2027-001", null))
                .containsEntry("SKONTO", "Bei Zahlung bis 12.01.2027 2 % Skonto (23,80 €): 1.166,20 €")
                .containsEntry("SKONTO_ZAHLBETRAG", "1.166,20 €");
        assertThat(mailtexte.fuer("RECHNUNG", 5L, "RE-2027-001", DATUM.plusDays(1)))
                .containsEntry("SKONTO_DATUM", "13.01.2027");
    }

    @Test
    void angebotNenntProzentUndTage() {
        dokument.setTyp(AusgangsGeschaeftsDokumentTyp.ANGEBOT);

        assertThat(mailtexte.fuer("RECHNUNG", 5L, "RE-2027-001", null)).containsEntry("SKONTO",
                "2 % Skonto bei Zahlung innerhalb von 10 Tagen nach Rechnungsdatum").containsEntry("SKONTO_DATUM", "");
    }

    @Test
    void mahnungNenntKeinSkonto() {
        assertThat(mailtexte.fuer("ERSTE_MAHNUNG", 5L, "RE-2027-001", null)).isEqualTo(SkontoTexte.leer());
    }

    /** Die ID kann ein hochgeladenes Dokument meinen; dann darf kein fremdes Skonto in die Mail. */
    @ParameterizedTest
    @NullSource
    @ValueSource(strings = { "", "RE-2027-999", "' OR '1'='1", "<script>alert(1)</script>" })
    void fremdeNummerLiefertNichts(String nummer) {
        assertThat(mailtexte.fuer("RECHNUNG", 5L, nummer, null)).isEqualTo(SkontoTexte.leer());
        assertThat(mailtexte.fuer("RECHNUNG", null, "RE-2027-001", null)).isEqualTo(SkontoTexte.leer());
        assertThat(mailtexte.fuer("RECHNUNG", 6L, "RE-2027-001", null)).isEqualTo(SkontoTexte.leer());
    }
}
