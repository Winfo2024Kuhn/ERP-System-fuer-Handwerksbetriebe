package org.example.kalkulationsprogramm.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;

import java.util.HashSet;
import java.util.List;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Woran Handy und PC erkennen, ob sich ein Lieferanten-Dokument öffnen lässt. */
@ExtendWith(MockitoExtension.class)
class LieferantDokumentHatDateiTest {

    @Mock
    private LieferantDokumentRepository dokumentRepository;

    @InjectMocks
    private LieferantDokumentService service;

    @Test
    @DisplayName("hatDatei: eigene Datei, Scan-Ablage oder Mail-Anhang – ohne gespeicherten Namen nicht")
    void getDokumenteByLieferant_hatDatei() {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(7L);
        LieferantDokument scan = dokumentMitDatei(1L, lieferant, "belege/abc.pdf");
        LieferantDokument mail = dokumentMitDatei(2L, lieferant, null);
        EmailAttachment anhang = new EmailAttachment();
        anhang.setStoredFilename("mail.pdf");
        mail.setAttachment(anhang);
        LieferantDokument ohne = dokumentMitDatei(3L, lieferant, null);
        LieferantDokument leer = dokumentMitDatei(4L, lieferant, "  ");
        given(dokumentRepository.findByLieferantIdOrderByUploadDatumDesc(7L))
                .willReturn(List.of(scan, mail, ohne, leer));

        assertThat(service.getDokumenteByLieferant(7L, null))
                .extracting(LieferantDokumentDto.Response::isHatDatei)
                .containsExactly(true, true, false, false);
    }

    private static LieferantDokument dokumentMitDatei(Long id, Lieferanten lieferant, String datei) {
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(id);
        dokument.setLieferant(lieferant);
        dokument.setTyp(LieferantDokumentTyp.LIEFERSCHEIN);
        dokument.setGespeicherterDateiname(datei);
        dokument.setProjektAnteile(new HashSet<>());
        dokument.setVerknuepfteDokumente(new HashSet<>());
        return dokument;
    }
}
