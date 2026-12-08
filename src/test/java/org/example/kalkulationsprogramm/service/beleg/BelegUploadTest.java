package org.example.kalkulationsprogramm.service.beleg;

import org.example.kalkulationsprogramm.domain.BelegAufteilungsModus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.BelegAuditService;
import org.example.kalkulationsprogramm.service.BelegKiAnalyseService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.example.kalkulationsprogramm.service.beleg.BelegTestDaten.mitarbeiter;
import static org.mockito.Mockito.verifyNoInteractions;

/** Prüfung der hochgeladenen Datei: Dateiname (Path-Traversal), leere Datei, Typ-Positivliste, Größe. */
@ExtendWith(MockitoExtension.class)
class BelegUploadTest {

    @Mock private BelegRepository belegRepository;
    @Mock private LieferantenRepository lieferantenRepository;
    @Mock private BelegAuditService auditService;
    @Mock private BelegKiAnalyseService kiAnalyseService;

    @InjectMocks private BelegUpload upload;

    private final Mitarbeiter max = mitarbeiter(7L, Set.of());

    @Test
    @DisplayName("Path-Traversal im Dateinamen wird abgewiesen")
    void pathTraversal() {
        pruefeAbgewiesen(new MockMultipartFile("datei", "../../etc/passwd.pdf", "application/pdf", new byte[]{1, 2, 3}),
                "Ungueltiger Dateiname");
    }

    @Test
    @DisplayName("Leere Datei wird abgewiesen")
    void leereDatei() {
        pruefeAbgewiesen(new MockMultipartFile("datei", "leer.pdf", "application/pdf", new byte[0]), "Datei fehlt");
    }

    @Test
    @DisplayName("SVG wird abgewiesen (kann Skripte enthalten)")
    void svg() {
        pruefeAbgewiesen(new MockMultipartFile("datei", "evil.svg", "image/svg+xml", "<svg/>".getBytes()), "Dateityp");
    }

    @Test
    @DisplayName("EXE wird auch mit gefälschtem PDF-Typ abgewiesen")
    void exeMitPdfTyp() {
        pruefeAbgewiesen(new MockMultipartFile("datei", "trojan.exe", "application/pdf", new byte[]{1, 2, 3}),
                "Dateiendung");
    }

    @Test
    @DisplayName("Dateien über 25 MB werden abgewiesen")
    void zuGross() {
        pruefeAbgewiesen(new MockMultipartFile("datei", "gross.pdf", "application/pdf", new byte[26 * 1024 * 1024]),
                "zu groß");
    }

    private void pruefeAbgewiesen(MockMultipartFile datei, String meldungsteil) {
        assertThatThrownBy(() -> upload.hochladen(datei, null, BelegAufteilungsModus.VOLLSTAENDIG, max))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining(meldungsteil);
        verifyNoInteractions(belegRepository, kiAnalyseService);
    }
}
