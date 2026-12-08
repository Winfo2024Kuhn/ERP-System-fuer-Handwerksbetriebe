package org.example.kalkulationsprogramm.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.config.CloudflareAccessJwtFilter;
import org.example.kalkulationsprogramm.config.FrontendUserDetailsService;
import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.config.SecurityConfig;
import org.example.kalkulationsprogramm.domain.FrontendUserRole;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.LieferantDokumentDto;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.beleg.BelegZugriff;
import org.example.kalkulationsprogramm.service.LieferantDokumentDateiService;
import org.example.kalkulationsprogramm.service.LieferantDokumentService;
import org.example.kalkulationsprogramm.service.LieferantDokumentZugriffService;
import org.example.kalkulationsprogramm.service.erechnung.ERechnungLesefassung;
import org.example.kalkulationsprogramm.testsupport.SitzungsRechteImTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

/**
 * Die beiden E-Rechnungs-Endpunkte am Lieferanten – Download der Original-XML und Vorschau der
 * Lesefassung – mit der echten {@link SecurityConfig}, dem echten
 * {@link LieferantDokumentZugriffService} und der echten Umwandlung ({@link ERechnungLesefassung}).
 */
@WebMvcTest(controllers = LieferantERechnungController.class)
@Import({ SecurityConfig.class, LieferantDokumentZugriffService.class, ERechnungLesefassung.class,
        LieferantERechnungControllerSecurityTest.EchteFilterBeans.class })
class LieferantERechnungControllerSecurityTest {

    @TestConfiguration
    static class EchteFilterBeans {
        @Bean
        CloudflareAccessJwtFilter cloudflareAccessJwtFilter() {
            return new CloudflareAccessJwtFilter();
        }
    }

    private static final String XML_GESPEICHERT = "0b6f2c1e-1111-2222-3333-444455556666_XRechnung Muster.xml";
    private static final byte[] XML = "<Invoice>Musterlieferant GmbH</Invoice>".getBytes(StandardCharsets.UTF_8);

    @Autowired
    private MockMvc mockMvc;
    @TempDir
    Path ablage;

    @MockitoBean
    private BelegZugriff belegService;
    @MockitoBean
    private LieferantDokumentService dokumentService;
    @MockitoBean
    private LieferantenRepository lieferantenRepository;
    @MockitoBean
    private LieferantDokumentDateiService dokumentDateiService;
    @MockitoBean
    private FrontendUserDetailsService frontendUserDetailsService;

    @BeforeEach
    void setUp() {
        SitzungsRechteImTest.rechteUnveraendert(frontendUserDetailsService);
    }

    private static RequestPostProcessor sessionAls(FrontendUserRole rolle) {
        var principal = new FrontendUserPrincipal(1L, "max.mustermann", "Max Mustermann", "hash", true,
                Set.of(rolle));
        var auth = new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        var session = new MockHttpSession();
        session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                new SecurityContextImpl(auth));
        return request -> {
            request.setSession(session);
            return request;
        };
    }

    private void benutzerDarfSehen(LieferantDokumentTyp... typen) {
        Mitarbeiter mitarbeiter = new Mitarbeiter();
        mitarbeiter.setId(5L);
        given(belegService.aufrufer(any(), any())).willReturn(mitarbeiter);
        given(dokumentService.getBerechtigungen(5L)).willReturn(
                LieferantDokumentDto.BerechtigungenResponse.builder()
                        .sichtbareTypen(List.of(typen)).scanbarTypen(List.of()).build());
    }

    /** Rechnung 42 von Lieferant 7 mit Original-XML auf der Platte. */
    private LieferantDokument rechnungMitXml() throws Exception {
        Lieferanten lieferant = new Lieferanten();
        lieferant.setId(7L);
        LieferantDokument dokument = new LieferantDokument();
        dokument.setId(42L);
        dokument.setLieferant(lieferant);
        dokument.setTyp(LieferantDokumentTyp.RECHNUNG);
        dokument.setGespeicherterDateiname("lesefassung.pdf");
        dokument.setOriginalXmlDateiname(XML_GESPEICHERT);
        dokument.setLesefassung(true);
        Path datei = ablage.resolve(XML_GESPEICHERT);
        Files.write(datei, XML);
        given(dokumentService.findById(42L)).willReturn(dokument);
        given(dokumentDateiService.findeOriginalXml(dokument)).willReturn(Optional.of(datei));
        return dokument;
    }

    private static byte[] muster(String datei) throws Exception {
        try (var in = LieferantERechnungControllerSecurityTest.class.getResourceAsStream("/erechnung/" + datei)) {
            return in.readAllBytes();
        }
    }

    private static MockMultipartFile datei(String name, byte[] inhalt) {
        return new MockMultipartFile("datei", name, "text/xml", inhalt);
    }

    @Nested
    @DisplayName("GET /api/lieferanten/{lieferantId}/dokumente/{dokumentId}/original-xml")
    class OriginalXml {

        @Test
        @DisplayName("ohne Anmeldung: 401, nichts wird geladen")
        void anonym() throws Exception {
            mockMvc.perform(get("/api/lieferanten/7/dokumente/42/original-xml"))
                    .andExpect(status().isUnauthorized());

            verifyNoInteractions(dokumentService, dokumentDateiService);
        }

        @Test
        @DisplayName("Admin: XML unverändert als Download, nie inline, mit nosniff und ohne Zwischenspeichern")
        void liefertXmlAlsDownload() throws Exception {
            rechnungMitXml();

            mockMvc.perform(get("/api/lieferanten/7/dokumente/42/original-xml").with(sessionAls(FrontendUserRole.ADMIN)))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType("application/xml"))
                    .andExpect(content().bytes(XML))
                    .andExpect(header().string("Content-Disposition",
                            org.hamcrest.Matchers.allOf(
                                    org.hamcrest.Matchers.startsWith("attachment;"),
                                    org.hamcrest.Matchers.containsString("filename=\"XRechnung Muster.xml\""))))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(header().string("Cache-Control", "no-cache, private"));
        }

        @Test
        @DisplayName("Benutzer mit Recht auf Rechnungen: 200")
        void benutzerMitRecht() throws Exception {
            rechnungMitXml();
            benutzerDarfSehen(LieferantDokumentTyp.RECHNUNG);

            mockMvc.perform(get("/api/lieferanten/7/dokumente/42/original-xml").with(sessionAls(FrontendUserRole.USER)))
                    .andExpect(status().isOk());
        }

        @Test
        @DisplayName("Dokumenttyp ohne Recht: 404, die Datei wird nicht gesucht")
        void ohneRechtAufTyp() throws Exception {
            rechnungMitXml();
            benutzerDarfSehen(LieferantDokumentTyp.LIEFERSCHEIN);

            mockMvc.perform(get("/api/lieferanten/7/dokumente/42/original-xml").with(sessionAls(FrontendUserRole.USER)))
                    .andExpect(status().isNotFound());

            verify(dokumentDateiService, never()).findeOriginalXml(any());
        }

        @Test
        @DisplayName("Dokument gehört einem anderen Lieferanten: 404")
        void fremderLieferant() throws Exception {
            rechnungMitXml();

            mockMvc.perform(get("/api/lieferanten/8/dokumente/42/original-xml").with(sessionAls(FrontendUserRole.ADMIN)))
                    .andExpect(status().isNotFound());

            verify(dokumentDateiService, never()).findeOriginalXml(any());
        }

        @Test
        @DisplayName("Beleg ohne XML oder XML-Datei fehlt: 404")
        void ohneXml() throws Exception {
            LieferantDokument dokument = rechnungMitXml();
            given(dokumentDateiService.findeOriginalXml(dokument)).willReturn(Optional.empty());

            mockMvc.perform(get("/api/lieferanten/7/dokumente/42/original-xml").with(sessionAls(FrontendUserRole.ADMIN)))
                    .andExpect(status().isNotFound());
        }

        @ParameterizedTest
        @ValueSource(strings = { "0", "-1", "9223372036854775807" })
        @DisplayName("Ungültige oder unbekannte IDs: 404")
        void ungueltigeIds(String id) throws Exception {
            mockMvc.perform(get("/api/lieferanten/" + id + "/dokumente/" + id + "/original-xml")
                    .with(sessionAls(FrontendUserRole.ADMIN)))
                    .andExpect(status().isNotFound());
        }

        @ParameterizedTest
        @ValueSource(strings = { "abc", "1;DROP TABLE lieferant_dokument", "<script>alert(1)" })
        @DisplayName("Keine Zahl als ID (SQL-Injection, XSS): 400, nichts wird geladen")
        void keineZahl(String id) throws Exception {
            mockMvc.perform(get("/api/lieferanten/7/dokumente/{id}/original-xml", id)
                    .with(sessionAls(FrontendUserRole.ADMIN)))
                    .andExpect(status().isBadRequest());

            verifyNoInteractions(dokumentService);
        }

        @Test
        @DisplayName("Böser gespeicherter Name: Dateiname im Header ist bereinigt (kein Pfad, keine Header-Injection)")
        void dateinameBereinigt() throws Exception {
            LieferantDokument dokument = rechnungMitXml();
            dokument.setOriginalXmlDateiname("../../etc/pass\"wd\r\nX-Boese: 1");

            String disposition = mockMvc.perform(get("/api/lieferanten/7/dokumente/42/original-xml")
                    .with(sessionAls(FrontendUserRole.ADMIN)))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getHeader("Content-Disposition");

            assertThat(disposition).startsWith("attachment;").doesNotContain("..", "/", "\r", "\n");
        }
    }

    @Nested
    @DisplayName("POST /api/lieferanten/{id}/dokumente/lesefassung")
    class Lesefassung {

        @BeforeEach
        void lieferantSiebenGibtEs() {
            given(lieferantenRepository.existsById(7L)).willReturn(true);
        }

        @Test
        @DisplayName("ohne Anmeldung: 401")
        void anonym() throws Exception {
            mockMvc.perform(multipart("/api/lieferanten/7/dokumente/lesefassung")
                    .file(datei("x.xml", muster("xrechnung-ubl.xml"))).with(csrf()))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        @DisplayName("ohne CSRF-Token: 403")
        void ohneCsrf() throws Exception {
            mockMvc.perform(multipart("/api/lieferanten/7/dokumente/lesefassung")
                    .file(datei("x.xml", muster("xrechnung-ubl.xml"))).with(sessionAls(FrontendUserRole.USER)))
                    .andExpect(status().isForbidden());
        }

        @ParameterizedTest
        @ValueSource(strings = { "xrechnung-cii.xml", "xrechnung-ubl.xml" })
        @DisplayName("XRechnung: PDF kommt inline zurück, nichts wird gespeichert")
        void liefertPdf(String muster) throws Exception {
            byte[] pdf = mockMvc.perform(multipart("/api/lieferanten/7/dokumente/lesefassung")
                    .file(datei("XRechnung.XML", muster(muster))).with(sessionAls(FrontendUserRole.USER)).with(csrf()))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType("application/pdf"))
                    .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("inline")))
                    .andExpect(header().string("Cache-Control", "no-store"))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andReturn().getResponse().getContentAsByteArray();

            assertThat(new String(pdf, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
            verifyNoInteractions(dokumentService, dokumentDateiService);
        }

        @ParameterizedTest
        @ValueSource(strings = { "0", "-1", "9223372036854775807", "8" })
        @DisplayName("Unbekannter Lieferant (auch 0, negativ, Long.MAX): 404")
        void unbekannterLieferant(String id) throws Exception {
            mockMvc.perform(multipart("/api/lieferanten/" + id + "/dokumente/lesefassung")
                    .file(datei("x.xml", muster("xrechnung-ubl.xml")))
                    .with(sessionAls(FrontendUserRole.ADMIN)).with(csrf()))
                    .andExpect(status().isNotFound());
        }

        @ParameterizedTest
        @ValueSource(strings = { "rechnung.pdf", "virus.exe", "skript.js", "start.bat", "seite.html", "bild.svg",
                "ohne-endung", "xml", "../../etc/passwd", "rechnung.xml.exe" })
        @DisplayName("Falsche Endung (auch gefährliche Dateitypen und Path Traversal): 400")
        void falscheEndung(String name) throws Exception {
            mockMvc.perform(multipart("/api/lieferanten/7/dokumente/lesefassung")
                    .file(datei(name, muster("xrechnung-ubl.xml")))
                    .with(sessionAls(FrontendUserRole.USER)).with(csrf()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Bitte eine XML-Datei auswählen."));
        }

        @Test
        @DisplayName("Leere Datei: 400")
        void leer() throws Exception {
            mockMvc.perform(multipart("/api/lieferanten/7/dokumente/lesefassung")
                    .file(datei("leer.xml", new byte[0]))
                    .with(sessionAls(FrontendUserRole.USER)).with(csrf()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Bitte eine XML-Datei auswählen."));
        }

        @Test
        @DisplayName("Mehr als 10 MB: 400")
        void zuGross() throws Exception {
            mockMvc.perform(multipart("/api/lieferanten/7/dokumente/lesefassung")
                    .file(datei("gross.xml", new byte[10 * 1024 * 1024 + 1]))
                    .with(sessionAls(FrontendUserRole.USER)).with(csrf()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Die Datei ist zu groß (höchstens 10 MB)."));
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "kein xml",
                "<Bestellung><ID>'; DROP TABLE lieferant_dokument; --</ID></Bestellung>",
                "<html><script>alert(1)</script></html>",
                "<?xml version=\"1.0\"?><!DOCTYPE Invoice [<!ENTITY xxe SYSTEM \"file:///etc/passwd\">]>"
                        + "<Invoice xmlns=\"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2\"><ID>&xxe;</ID></Invoice>",
                "<?xml version=\"1.0\"?><!DOCTYPE lolz [<!ENTITY lol \"lol\"><!ENTITY lol2 \"&lol;&lol;&lol;\">]>"
                        + "<Invoice xmlns=\"urn:oasis:names:specification:ubl:schema:xsd:Invoice-2\"><ID>&lol2;</ID></Invoice>" })
        @DisplayName("Keine E-Rechnung, XXE oder Billion Laughs: 400, Antwort verrät keinen Inhalt")
        void keineERechnung(String inhalt) throws Exception {
            mockMvc.perform(multipart("/api/lieferanten/7/dokumente/lesefassung")
                    .file(datei("rechnung.xml", inhalt.getBytes(StandardCharsets.UTF_8)))
                    .with(sessionAls(FrontendUserRole.USER)).with(csrf()))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.message").value("Die Datei ist keine lesbare E-Rechnung."))
                    .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("root:"))));
        }
    }
}
