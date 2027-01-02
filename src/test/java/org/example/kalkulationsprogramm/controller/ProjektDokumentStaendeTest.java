package org.example.kalkulationsprogramm.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Collection;
import java.util.List;

import org.example.kalkulationsprogramm.domain.ProjektDokument;
import org.example.kalkulationsprogramm.dto.dateistaende.DokumentMitStaenden;
import org.example.kalkulationsprogramm.mapper.ProjektDokumentMapper;
import org.example.kalkulationsprogramm.service.AngemeldeterMitarbeiterService;
import org.example.kalkulationsprogramm.service.DateiSpeicherService;
import org.example.kalkulationsprogramm.service.dateistaende.DokumentStaende;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** Frühere Stände beim Hochladen und in der Dokumentliste eines Projekts. */
@ExtendWith(MockitoExtension.class)
class ProjektDokumentStaendeTest {

    @Mock DateiSpeicherService dateien;
    @Mock AngemeldeterMitarbeiterService angemeldet;
    @Mock DokumentStaende staende;
    @InjectMocks ProjektController controller;

    private MockMvc mvc;
    private final ProjektDokument tabelle = new ProjektDokument();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(controller, "projektDokumentMapper", new ProjektDokumentMapper(dateien, null));
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
        tabelle.setId(5L);
        tabelle.setOriginalDateiname("Kalkulation.xlsx");
        tabelle.setGespeicherterDateiname("abc.xlsx");
    }

    private static Object markiere(Collection<? extends DokumentMitStaenden> dtos) {
        dtos.forEach(d -> {
            d.setStaendeMoeglich(true);
            d.setStaendeAktiv(true);
        });
        return null;
    }

    @Test
    void hochladenReichtDenWunschWeiterUndZeigtDasErgebnis() throws Exception {
        when(dateien.speichereDatei(any(), eq(1L), any(), isNull(), isNull(), isNull())).thenReturn(tabelle);
        doAnswer(inv -> markiere(inv.getArgument(1))).when(staende).nachHochladen(eq(true), any());
        MockMultipartFile datei = new MockMultipartFile("datei", "Kalkulation.xlsx", null, new byte[] { 1 });

        mvc.perform(multipart("/api/projekte/1/dokumente").file(datei).param("staende", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].gespeicherterDateiname").value("abc.xlsx"))
                .andExpect(jsonPath("$[0].staendeMoeglich").value(true))
                .andExpect(jsonPath("$[0].staendeAktiv").value(true));

        mvc.perform(multipart("/api/projekte/1/dokumente").file(datei))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].staendeAktiv").value(false));
        verify(staende).nachHochladen(eq(false), any());
    }

    @Test
    void listeTraegtDateinameUndStaende() throws Exception {
        when(dateien.holeDokumenteZuProjekt(1L)).thenReturn(List.of(tabelle));
        doAnswer(inv -> markiere(inv.getArgument(0))).when(staende).ergaenze(any());

        mvc.perform(get("/api/projekte/1/dokumente"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].gespeicherterDateiname").value("abc.xlsx"))
                .andExpect(jsonPath("$[0].staendeMoeglich").value(true))
                .andExpect(jsonPath("$[0].staendeAktiv").value(true));
    }
}
