package org.example.kalkulationsprogramm.service.textbezug;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.repository.TextbezugRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.transaction.PlatformTransactionManager;

/** Fehlerwege, die sich gegen eine echte Datenbank schlecht auslösen lassen; der Rest im Integrationstest. */
@ExtendWith(MockitoExtension.class)
class RechnungTextbezugTest {

    @Mock private LieferantDokumentRepository dokumente;
    @Mock private TextbezugRepository vorauswahl;
    @Mock private LieferantDokumentVerknuepfungSperreRepository sperren;
    @Mock private LieferantDokumentDateiService dateien;
    @Mock private TextbezugAuswahl auswahl;

    @TempDir
    Path ordner;

    private RechnungTextbezug textbezug;
    private final LieferantDokument ab = beleg(50L, LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG, "AU-2026-1234");

    @BeforeEach
    void setUp() throws Exception {
        textbezug = new RechnungTextbezug(dokumente, vorauswahl, sperren, dateien, auswahl,
                mock(PlatformTransactionManager.class));
        Path pdf = TestRechnungPdf.schreibe(ordner.resolve("rechnung.pdf"), "Auftrag AU-2026-1234");
        lenient().when(dateien.findePdf(any())).thenReturn(Optional.of(pdf));
        lenient().when(vorauswahl.findeOffeneVorgaengerNummern(any(), any(), any(), any()))
                .thenReturn(List.of("AU-2026-1234"));
        lenient().when(auswahl.neueVorgaenger(any(), any(), any(), any())).thenReturn(List.of(ab));
    }

    private static LieferantDokument beleg(Long id, LieferantDokumentTyp typ, String nummer) {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(7L);
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setDokumentNummer(nummer);
        daten.setDokumentDatum(LocalDate.of(2026, 7, 31));
        daten.setDatenquelle("ZUGFERD");
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(id);
        dokument.setTyp(typ);
        dokument.setLieferant(lieferant);
        dokument.setGeschaeftsdaten(daten);
        return dokument;
    }

    private LieferantDokument rechnung(Long id) {
        LieferantDokument rechnung = beleg(id, LieferantDokumentTyp.RECHNUNG, "RE-" + id);
        when(dokumente.findById(id)).thenReturn(Optional.of(rechnung));
        return rechnung;
    }

    @Test
    void versionskonfliktWirdMitFrischemStandWiederholt() {
        rechnung(1L);
        when(dokumente.save(any())).thenThrow(new OptimisticLockingFailureException("zeitgleich"))
                .thenAnswer(a -> a.getArgument(0));

        assertThat(textbezug.pruefeRechnung(1L)).isEqualTo(Pruefung.ZUGEORDNET);

        verify(dokumente, times(2)).save(any());
        // einmal zum Vorbereiten, dann je Versuch neu geladen
        verify(dokumente, times(3)).findById(1L);
    }

    @Test
    void dauernderVersionskonfliktGibtNachDreiVersuchenAuf() {
        rechnung(1L);
        when(dokumente.save(any())).thenThrow(new OptimisticLockingFailureException("zeitgleich"));

        assertThatThrownBy(() -> textbezug.pruefeRechnung(1L)).isInstanceOf(OptimisticLockingFailureException.class);

        verify(dokumente, times(3)).save(any());
    }

    @Test
    void eineGescheiterteRechnungHaeltDieUebrigenNichtAuf() {
        when(dokumente.findById(50L)).thenReturn(Optional.of(ab));
        LieferantDokument erste = rechnung(1L);
        when(dokumente.findById(2L)).thenThrow(new IllegalStateException("Beleg defekt"));
        LieferantDokument dritte = rechnung(3L);
        when(vorauswahl.findeERechnungenOhneVorgaenger(eq(50L), eq(7L), any(), any(), eq(0L), any()))
                .thenReturn(List.of(1L, 2L, 3L));
        when(vorauswahl.findeERechnungenOhneVorgaenger(eq(50L), eq(7L), any(), any(), eq(3L), any()))
                .thenReturn(List.of());

        textbezug.pruefe(50L);

        assertThat(erste.getVerknuepfteDokumente()).containsExactly(ab);
        assertThat(dritte.getVerknuepfteDokumente()).containsExactly(ab);
    }

    @Test
    void unterscheidetFehlendeDefekteUndLeereDateien() throws Exception {
        rechnung(1L);
        when(dateien.findePdf(any())).thenReturn(Optional.empty());
        assertThat(textbezug.pruefeRechnung(1L)).isEqualTo(Pruefung.DATEI_FEHLT);

        Path defekt = Files.writeString(ordner.resolve("defekt.pdf"), "%PDF-1.7 kaputt");
        when(dateien.findePdf(any())).thenReturn(Optional.of(defekt));
        assertThat(textbezug.pruefeRechnung(1L)).isEqualTo(Pruefung.NICHT_LESBAR);

        Path scan = TestRechnungPdf.schreibe(ordner.resolve("scan.pdf"), "");
        when(dateien.findePdf(any())).thenReturn(Optional.of(scan));
        assertThat(textbezug.pruefeRechnung(1L)).isEqualTo(Pruefung.OFFEN);

        when(vorauswahl.findeOffeneVorgaengerNummern(any(), any(), any(), any())).thenReturn(List.of("4711"));
        assertThat(textbezug.pruefeRechnung(1L)).isEqualTo(Pruefung.NICHTS_ZU_SUCHEN);
    }
}
