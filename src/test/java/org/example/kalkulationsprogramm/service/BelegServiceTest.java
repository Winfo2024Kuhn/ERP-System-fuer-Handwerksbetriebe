package org.example.kalkulationsprogramm.service;

import org.example.kalkulationsprogramm.config.FrontendUserPrincipal;
import org.example.kalkulationsprogramm.domain.Abteilung;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegStatus;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.AbteilungDokumentBerechtigungRepository;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.BelegRepository;
import org.example.kalkulationsprogramm.repository.FrontendUserProfileRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterRepository;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit-Tests fuer den BelegService — Kernlogik der Buchhaltungs-Belegerfassung.
 * Fokus: Permission-Check ueber Abteilungs-Berechtigungen, Upload-Validierung
 * (Path-Traversal, MIME-Whitelist, Groessen-Cap) und Kassenbuch-Saldo.
 */
@ExtendWith(MockitoExtension.class)
class BelegServiceTest {

    @Mock private BelegRepository belegRepository;
    @Mock private LieferantenRepository lieferantenRepository;
    @Mock private MitarbeiterRepository mitarbeiterRepository;
    @Mock org.example.kalkulationsprogramm.service.anmeldecode.AnmeldeCodes anmeldeCodes;
    @Mock private AbteilungDokumentBerechtigungRepository berechtigungRepository;
    @Mock private SachkontoRepository sachkontoRepository;
    @Mock private org.example.kalkulationsprogramm.repository.KostenstelleRepository kostenstelleRepository;
    @Mock private BelegKiAnalyseService kiAnalyseService;
    @Mock private BelegZuordnungService zuordnungService;
    @Mock private LieferantDokumentRepository lieferantDokumentRepository;
    @Mock private FrontendUserProfileRepository frontendUserProfileRepository;
    @Mock private KasseSaldoService kasseSaldoService;
    @Mock private BelegKostenstellenAnteilRepository belegKostenstellenAnteilRepository;
    // Protokoll und Monatsabschluss-Sperre haengen seit der Festschreibung an
    // jedem schreibenden Vorgang; hier nur gemockt, getestet in
    // KassenbuchFestschreibungTest.
    @Mock private BelegAuditService auditService;
    @Mock private KassenbuchSchreibschutz schreibschutz;
    @Mock private org.example.kalkulationsprogramm.repository.KassenbuchMonatsabschlussRepository monatsabschlussRepository;

    @InjectMocks
    private BelegService service;

    @BeforeEach
    void setup() {
        org.springframework.test.util.ReflectionTestUtils.setField(service, "vorschlagService",
                new BelegVorschlagService(belegRepository, sachkontoRepository, org.mockito.Mockito.mock(org.example.kalkulationsprogramm.repository.KostenstelleRepository.class)));

        // uploadPath nicht @Value-injected im Mock-Kontext — bleibt null, ist OK
        // weil unsere Tests entweder validierungs-bedingt vor file write abbrechen
        // (ungueltige Dateien) oder Upload nicht aufrufen.
    }

    // ===================== Permissions =====================

    @Test
    @DisplayName("getPermissions: Mitarbeiter ohne Abteilung darf nichts")
    void getPermissions_ohneAbteilung_keineRechte() {
        Mitarbeiter m = mitarbeiter(7L, Set.of());

        BelegDto.PermissionResponse r = service.getPermissions(m);

        assertThat(r.isDarfSehen()).isFalse();
        assertThat(r.isDarfScannen()).isFalse();
    }

    @Test
    @DisplayName("getPermissions: Mitarbeiter in BELEG-berechtigter Abteilung sieht und scannt")
    void getPermissions_mitBelegBerechtigung_alleRechte() {
        Abteilung a = abteilung(11L);
        Mitarbeiter m = mitarbeiter(7L, Set.of(a));

        given(berechtigungRepository.findSichtbareTypenByAbteilungIds(List.of(11L)))
                .willReturn(List.of("BELEG", "RECHNUNG"));
        given(berechtigungRepository.findScanbarTypenByAbteilungIds(List.of(11L)))
                .willReturn(List.of("BELEG"));

        BelegDto.PermissionResponse r = service.getPermissions(m);

        assertThat(r.isDarfSehen()).isTrue();
        assertThat(r.isDarfScannen()).isTrue();
    }

    @Test
    @DisplayName("getPermissions: Sehen ohne BELEG -> beides false")
    void getPermissions_BelegNichtInListe_keineRechte() {
        Abteilung a = abteilung(11L);
        Mitarbeiter m = mitarbeiter(7L, Set.of(a));

        given(berechtigungRepository.findSichtbareTypenByAbteilungIds(List.of(11L)))
                .willReturn(List.of("RECHNUNG", "LIEFERSCHEIN"));
        given(berechtigungRepository.findScanbarTypenByAbteilungIds(List.of(11L)))
                .willReturn(List.of());

        BelegDto.PermissionResponse r = service.getPermissions(m);

        assertThat(r.isDarfSehen()).isFalse();
        assertThat(r.isDarfScannen()).isFalse();
    }

    @Test
    @DisplayName("darfScannen: nur wenn BELEG in scanbar-Liste")
    void darfScannen_helper() {
        Abteilung a = abteilung(11L);
        Mitarbeiter m = mitarbeiter(7L, Set.of(a));

        given(berechtigungRepository.findSichtbareTypenByAbteilungIds(anyList()))
                .willReturn(List.of("BELEG"));
        given(berechtigungRepository.findScanbarTypenByAbteilungIds(anyList()))
                .willReturn(List.of("BELEG"));

        assertThat(service.darfScannen(m)).isTrue();
    }

    @Test
    @DisplayName("darfScannen: null-Mitarbeiter -> false (kein NPE)")
    void darfScannen_null_false() {
        assertThat(service.darfScannen(null)).isFalse();
    }

    // ===================== Upload-Validierung =====================

    @Test
    @DisplayName("uploadBeleg blockt Path-Traversal im Dateinamen")
    void uploadBeleg_pathTraversal_400() {
        MockMultipartFile f = new MockMultipartFile(
                "datei", "../../etc/passwd.pdf", "application/pdf", new byte[]{1, 2, 3});
        Mitarbeiter m = mitarbeiter(7L, Set.of());

        assertThatThrownBy(() -> service.uploadBeleg(f, m))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Ungueltiger Dateiname");
    }

    @Test
    @DisplayName("uploadBeleg blockt leere Datei")
    void uploadBeleg_leereDatei_400() {
        MockMultipartFile f = new MockMultipartFile(
                "datei", "leer.pdf", "application/pdf", new byte[0]);
        Mitarbeiter m = mitarbeiter(7L, Set.of());

        assertThatThrownBy(() -> service.uploadBeleg(f, m))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Datei fehlt");
    }

    @Test
    @DisplayName("uploadBeleg blockt SVG (XSS-Vektor)")
    void uploadBeleg_svg_400() {
        MockMultipartFile f = new MockMultipartFile(
                "datei", "evil.svg", "image/svg+xml", "<svg/>".getBytes());
        Mitarbeiter m = mitarbeiter(7L, Set.of());

        assertThatThrownBy(() -> service.uploadBeleg(f, m))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Dateityp");
    }

    @Test
    @DisplayName("uploadBeleg blockt EXE auch mit gefaktem MIME-Type")
    void uploadBeleg_exeExtensionTrotzPdfMime_400() {
        MockMultipartFile f = new MockMultipartFile(
                "datei", "trojan.exe", "application/pdf", new byte[]{1, 2, 3});
        Mitarbeiter m = mitarbeiter(7L, Set.of());

        // MIME ist whitelisted, aber Extension nicht — defense in depth fängt das
        assertThatThrownBy(() -> service.uploadBeleg(f, m))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Dateiendung");
    }

    @Test
    @DisplayName("uploadBeleg blockt Datei groesser 25 MB")
    void uploadBeleg_zuGross_400() {
        byte[] riesig = new byte[26 * 1024 * 1024];
        MockMultipartFile f = new MockMultipartFile(
                "datei", "gross.pdf", "application/pdf", riesig);
        Mitarbeiter m = mitarbeiter(7L, Set.of());

        assertThatThrownBy(() -> service.uploadBeleg(f, m))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("zu groß");
    }

    // ===================== Kassenbuch-Saldo =====================

    @Test
    @DisplayName("Kassenbuch: Einnahme positiv, Ausgabe und Privatentnahme negativ")
    void kassenbuch_saldoLogik() {
        Beleg einnahme = belegMit(1L, BelegKategorie.KASSE_EINNAHME,
                LocalDate.of(2026, 1, 5), new BigDecimal("100.00"));
        Beleg ausgabe = belegMit(2L, BelegKategorie.KASSE_AUSGABE,
                LocalDate.of(2026, 1, 6), new BigDecimal("30.00"));
        Beleg privat = belegMit(3L, BelegKategorie.PRIVATENTNAHME,
                LocalDate.of(2026, 1, 7), new BigDecimal("50.00"));

        given(belegRepository.findValidierteByKategorien(
                org.mockito.ArgumentMatchers.eq(BelegStatus.VALIDIERT),
                anyList()))
                .willReturn(List.of(einnahme, ausgabe, privat));

        BelegDto.KassenbuchResponse r = service.getKassenbuch(null, null);

        assertThat(r.getSummeEinnahmen()).isEqualByComparingTo("100.00");
        assertThat(r.getSummeAusgaben()).isEqualByComparingTo("30.00");
        assertThat(r.getSummePrivatentnahmen()).isEqualByComparingTo("50.00");
        // Saldo: +100 - 30 - 50 = 20
        assertThat(r.getSaldoEnde()).isEqualByComparingTo("20.00");
        assertThat(r.getBewegungen()).hasSize(3);
        // Letzte Bewegung (Privatentnahme) ist Saldo 20
        assertThat(r.getBewegungen().get(2).getSaldoNachher()).isEqualByComparingTo("20.00");
    }

    @Test
    @DisplayName("Kassenbuch: Belege ohne Datum werden ignoriert")
    void kassenbuch_ohneDatum_ignoriert() {
        Beleg ohneDatum = belegMit(1L, BelegKategorie.KASSE_EINNAHME,
                null, new BigDecimal("999.00"));
        Beleg mitDatum = belegMit(2L, BelegKategorie.KASSE_EINNAHME,
                LocalDate.of(2026, 1, 5), new BigDecimal("100.00"));

        given(belegRepository.findValidierteByKategorien(any(), anyList()))
                .willReturn(List.of(ohneDatum, mitDatum));

        BelegDto.KassenbuchResponse r = service.getKassenbuch(null, null);

        assertThat(r.getBewegungen()).hasSize(1);
        assertThat(r.getSaldoEnde()).isEqualByComparingTo("100.00");
    }

    @Test
    @DisplayName("Kassenbuch: leerer Zeitraum -> Saldo 0")
    void kassenbuch_leer_saldoNull() {
        given(belegRepository.findValidierteByKategorien(any(), anyList()))
                .willReturn(List.of());

        BelegDto.KassenbuchResponse r = service.getKassenbuch(null, null);

        assertThat(r.getSaldoEnde()).isEqualByComparingTo("0.00");
        assertThat(r.getBewegungen()).isEmpty();
    }

    // ===================== Umbuchung (ohne Datei) =====================

    @Test
    @DisplayName("createUmbuchung: Happy-Path -> sofort validiert + ist_umbuchung=true")
    void createUmbuchung_happyPath() {
        BelegDto.UmbuchungCreateRequest req = new BelegDto.UmbuchungCreateRequest();
        req.setBelegKategorie("PRIVATENTNAHME");
        req.setBelegDatum(LocalDate.of(2026, 5, 11));
        req.setBetragBrutto(new BigDecimal("250.00"));
        req.setBeschreibung("Privatentnahme Bar");
        Mitarbeiter m = mitarbeiter(7L, Set.of());

        given(belegRepository.save(any(Beleg.class)))
                .willAnswer(inv -> {
                    Beleg b = inv.getArgument(0);
                    b.setId(99L);
                    return b;
                });

        Beleg result = service.createUmbuchung(req, m);

        assertThat(result.getId()).isEqualTo(99L);
        assertThat(result.getStatus()).isEqualTo(BelegStatus.VALIDIERT);
        assertThat(result.getIstUmbuchung()).isTrue();
        assertThat(result.getBelegKategorie()).isEqualTo(BelegKategorie.PRIVATENTNAHME);
        assertThat(result.getBetragBrutto()).isEqualByComparingTo("250.00");
        assertThat(result.getGespeicherterDateiname()).isNull(); // keine Datei -> NULL erlaubt
        assertThat(result.getUploadedBy()).isEqualTo(m);
        assertThat(result.getValidiertVon()).isEqualTo(m);
    }

    @Test
    @DisplayName("createUmbuchung: UNZUGEORDNET ist nicht erlaubt (sonst Geisterbuchung)")
    void createUmbuchung_unzugeordnet_400() {
        BelegDto.UmbuchungCreateRequest req = new BelegDto.UmbuchungCreateRequest();
        req.setBelegKategorie("UNZUGEORDNET");
        req.setBelegDatum(LocalDate.of(2026, 5, 11));
        req.setBetragBrutto(new BigDecimal("10.00"));

        assertThatThrownBy(() -> service.createUmbuchung(req, mitarbeiter(7L, Set.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Kategorie");
    }

    @Test
    @DisplayName("createUmbuchung: negativer Betrag wird abgelehnt")
    void createUmbuchung_negativerBetrag_400() {
        BelegDto.UmbuchungCreateRequest req = new BelegDto.UmbuchungCreateRequest();
        req.setBelegKategorie("KASSE_EINNAHME");
        req.setBelegDatum(LocalDate.of(2026, 5, 11));
        req.setBetragBrutto(new BigDecimal("-1.00"));

        assertThatThrownBy(() -> service.createUmbuchung(req, mitarbeiter(7L, Set.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Betrag");
    }

    @Test
    @DisplayName("createUmbuchung: fehlendes Datum wird abgelehnt")
    void createUmbuchung_ohneDatum_400() {
        BelegDto.UmbuchungCreateRequest req = new BelegDto.UmbuchungCreateRequest();
        req.setBelegKategorie("BANK");
        req.setBelegDatum(null);
        req.setBetragBrutto(new BigDecimal("100.00"));

        assertThatThrownBy(() -> service.createUmbuchung(req, mitarbeiter(7L, Set.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Datum");
    }

    @Test
    @DisplayName("createUmbuchung: ueberlange Beschreibung wird abgelehnt (Limit-Check)")
    void createUmbuchung_beschreibungZuLang_400() {
        BelegDto.UmbuchungCreateRequest req = new BelegDto.UmbuchungCreateRequest();
        req.setBelegKategorie("PRIVATENTNAHME");
        req.setBelegDatum(LocalDate.of(2026, 5, 11));
        req.setBetragBrutto(new BigDecimal("1.00"));
        req.setBeschreibung("X".repeat(501));

        assertThatThrownBy(() -> service.createUmbuchung(req, mitarbeiter(7L, Set.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Beschreibung");
    }

    // ===================== findCaller: Token + Session-Mapping =====================
    //
    // Regression: vor diesem Fix mappte der Controller den eingeloggten PC-User
    // ueber email-Match auf Mitarbeiter. Wenn der Frontend-Login-Username NICHT
    // mit Mitarbeiter.email uebereinstimmte, kam null raus -> 403 auf alle
    // Buchhaltungs-Endpoints, obwohl die FK FrontendUserProfile.mitarbeiter
    // korrekt verknuepft war. findCaller nutzt nun primaer diese FK.

    @Test
    @DisplayName("findCaller: Header-Token (MobilePrincipal) -> aktiver Mitarbeiter, deaktivierter -> null")
    void findCaller_mobilePrincipal_nurAktiverMitarbeiter() {
        Mitarbeiter aktiv = mitarbeiter(42L, Set.of());
        aktiv.setAktiv(true);
        Mitarbeiter inaktiv = mitarbeiter(43L, Set.of());
        inaktiv.setAktiv(false);
        given(mitarbeiterRepository.findById(42L)).willReturn(java.util.Optional.of(aktiv));
        given(mitarbeiterRepository.findById(43L)).willReturn(java.util.Optional.of(inaktiv));
        given(mitarbeiterRepository.findById(44L)).willReturn(java.util.Optional.empty());

        assertThat(service.findCaller(null, mobileAuth(42L))).isEqualTo(aktiv);
        assertThat(service.findCaller(null, mobileAuth(43L))).isNull();
        assertThat(service.findCaller(null, mobileAuth(44L))).isNull();
    }

    private static Authentication mobileAuth(long mitarbeiterId) {
        return new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                new org.example.kalkulationsprogramm.config.MobilePrincipal(mitarbeiterId), null, java.util.List.of());
    }

    @Test
    @DisplayName("findCaller: PC-Login mit verknuepftem Mitarbeiter via Profile-FK -> Treffer")
    void findCaller_pcLogin_mitProfileFk_liefertMitarbeiter() {
        Mitarbeiter m = mitarbeiter(42L, Set.of());
        m.setEmail("buchhalter@firma.example");
        FrontendUserProfile profile = new FrontendUserProfile();
        profile.setId(7L);
        profile.setMitarbeiter(m);
        given(frontendUserProfileRepository.findById(7L)).willReturn(java.util.Optional.of(profile));
        Authentication auth = pcAuth(7L, "thomas-login");

        Mitarbeiter result = service.findCaller(null, auth);

        assertThat(result).isEqualTo(m);
    }

    @Test
    @DisplayName("findCaller: Username != Email aber Profile-FK gesetzt -> kein 403 (Hauptbug)")
    void findCaller_usernameUngleichEmail_aberFkVerknuepft_liefertMitarbeiter() {
        Mitarbeiter m = mitarbeiter(42L, Set.of());
        m.setEmail("max@firma.example");
        FrontendUserProfile profile = new FrontendUserProfile();
        profile.setId(7L);
        profile.setMitarbeiter(m);
        given(frontendUserProfileRepository.findById(7L)).willReturn(java.util.Optional.of(profile));
        // Login-Name hat absichtlich nichts mit der Mitarbeiter-Email zu tun
        Authentication auth = pcAuth(7L, "anderer-username");

        Mitarbeiter result = service.findCaller(null, auth);

        assertThat(result).as("FK-Mapping muss vor Email-Fallback greifen").isEqualTo(m);
    }

    @Test
    @DisplayName("findCaller: ohne Profile-FK gibt es keinen Mitarbeiter - auch nicht ueber gleichlautenden Benutzernamen")
    void findCaller_ohneProfileFk_keinEmailMapping() {
        Mitarbeiter kollege = mitarbeiter(42L, Set.of());
        kollege.setEmail("buchhalter@firma.example");
        FrontendUserProfile profile = new FrontendUserProfile();
        profile.setId(7L);
        profile.setMitarbeiter(null); // FK nicht gesetzt
        given(frontendUserProfileRepository.findById(7L)).willReturn(java.util.Optional.of(profile));
        // Benutzername absichtlich auf die E-Mail des Kollegen geaendert
        Authentication auth = pcAuth(7L, "Buchhalter@Firma.Example");

        assertThat(service.findCaller(null, auth)).isNull();
        org.mockito.Mockito.verify(mitarbeiterRepository, org.mockito.Mockito.never()).findAktiveMenschen();
    }

    @Test
    @DisplayName("findCaller: unbekanntes Profil ohne Mitarbeiter bleibt null")
    void findCaller_unbekanntesProfil_null() {
        given(frontendUserProfileRepository.findById(9L)).willReturn(java.util.Optional.empty());

        assertThat(service.findCaller(null, pcAuth(9L, "irgendwer@firma.example"))).isNull();
    }

    @Test
    @DisplayName("findCaller: deaktivierter Mitarbeiter wird nicht akzeptiert")
    void findCaller_inaktiverMitarbeiter_null() {
        Mitarbeiter m = mitarbeiter(42L, Set.of());
        m.setAktiv(false);
        FrontendUserProfile profile = new FrontendUserProfile();
        profile.setId(7L);
        profile.setMitarbeiter(m);
        given(frontendUserProfileRepository.findById(7L)).willReturn(java.util.Optional.of(profile));
        Authentication auth = pcAuth(7L, "x@y.example");

        Mitarbeiter result = service.findCaller(null, auth);

        assertThat(result).isNull();
    }

    @Test
    @DisplayName("findCaller: Token hat Vorrang vor Session-Auth")
    void findCaller_tokenVorSession() {
        Mitarbeiter byToken = mitarbeiter(100L, Set.of());
        given(anmeldeCodes.findeAktiven("abc-token"))
                .willReturn(java.util.Optional.of(byToken));

        Mitarbeiter result = service.findCaller("abc-token", pcAuth(7L, "egal"));

        assertThat(result).isEqualTo(byToken);
    }

    @Test
    @DisplayName("findCaller: weder Token noch Auth -> null")
    void findCaller_keineAuthInfo_null() {
        assertThat(service.findCaller(null, null)).isNull();
        assertThat(service.findCaller("", null)).isNull();
    }

    private static Authentication pcAuth(Long profileId, String username) {
        FrontendUserPrincipal p = new FrontendUserPrincipal(profileId, username, username,
                "$2a$10$dummy", true, Set.of());
        return new UsernamePasswordAuthenticationToken(p, null, p.getAuthorities());
    }

    // ===================== Steuerberater-Export: Kassen-Filter =====================

    @Test
    @DisplayName("listeFuerSteuerberaterExport: nur Kassen-Bewegungen, keine BANK/KREDITKARTE/SONSTIGER")
    void listeFuerSteuerberaterExport_filtertNichtKassenBewegungen() {
        LocalDate von = LocalDate.of(2026, 5, 1);
        LocalDate bis = LocalDate.of(2026, 5, 31);

        Beleg kasseEinnahme  = belegMit(1L, BelegKategorie.KASSE_EINNAHME,  LocalDate.of(2026, 5, 2),  new BigDecimal("100.00"));
        Beleg kasseAusgabe   = belegMit(2L, BelegKategorie.KASSE_AUSGABE,   LocalDate.of(2026, 5, 5),  new BigDecimal("25.00"));
        Beleg privatentnahme = belegMit(3L, BelegKategorie.PRIVATENTNAHME,  LocalDate.of(2026, 5, 7),  new BigDecimal("50.00"));
        Beleg privateinlage  = belegMit(4L, BelegKategorie.PRIVATEINLAGE,   LocalDate.of(2026, 5, 10), new BigDecimal("200.00"));
        Beleg bank           = belegMit(5L, BelegKategorie.BANK,            LocalDate.of(2026, 5, 12), new BigDecimal("500.00"));
        Beleg kreditkarte    = belegMit(6L, BelegKategorie.KREDITKARTE,     LocalDate.of(2026, 5, 15), new BigDecimal("80.00"));
        Beleg sonstiger      = belegMit(7L, BelegKategorie.SONSTIGER_BELEG, LocalDate.of(2026, 5, 18), new BigDecimal("30.00"));
        Beleg ohneKategorie  = belegMit(8L, null,                            LocalDate.of(2026, 5, 20), new BigDecimal("10.00"));

        given(belegRepository.findValidierteImZeitraumFuerExport(von, bis))
                .willReturn(List.of(kasseEinnahme, kasseAusgabe, privatentnahme, privateinlage,
                                     bank, kreditkarte, sonstiger, ohneKategorie));

        List<BelegDto.SteuerberaterExportEntry> result = service.listeFuerSteuerberaterExport(von, bis);

        assertThat(result).extracting(BelegDto.SteuerberaterExportEntry::getBelegId)
                .containsExactly(1L, 2L, 3L, 4L);
    }

    // ===================== Test-Helfer =====================

    @Test
    void findCaller_systemProfilIstKeinMensch() {
        Mitarbeiter system = mitarbeiter(42L, Set.of());
        system.setArt(org.example.kalkulationsprogramm.domain.MitarbeiterArt.SYSTEM);
        FrontendUserProfile profile = new FrontendUserProfile();
        profile.setMitarbeiter(system);
        given(frontendUserProfileRepository.findById(7L)).willReturn(Optional.of(profile));
        assertThat(service.findCaller(null, pcAuth(7L, "test@example.com"))).isNull();
    }

    private static Mitarbeiter mitarbeiter(Long id, Set<Abteilung> abteilungen) {
        Mitarbeiter m = new Mitarbeiter();
        m.setId(id);
        m.setVorname("Max");
        m.setNachname("Mustermann");
        m.setAbteilungen(new HashSet<>(abteilungen));
        return m;
    }

    private static Abteilung abteilung(Long id) {
        Abteilung a = new Abteilung();
        a.setId(id);
        a.setName("Buchhaltung");
        return a;
    }

    private static Beleg belegMit(Long id, BelegKategorie kategorie, LocalDate datum, BigDecimal brutto) {
        Beleg b = new Beleg();
        b.setId(id);
        b.setBelegKategorie(kategorie);
        b.setStatus(BelegStatus.VALIDIERT);
        b.setBelegDatum(datum);
        b.setBetragBrutto(brutto);
        return b;
    }

    // Suppress unused warnings — used in some scenarios for thoroughness
    // ===================== Lieferant im Pruef-Dialog =====================

    @Test
    void lieferantSpaeterGesetzt_legtLieferantenDokumentNachDemSpeichernAn() {
        org.example.kalkulationsprogramm.domain.Beleg beleg = new org.example.kalkulationsprogramm.domain.Beleg();
        beleg.setId(11L);
        beleg.setDokumentTyp(org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.LIEFERSCHEIN);
        org.example.kalkulationsprogramm.domain.Lieferanten lieferant = new org.example.kalkulationsprogramm.domain.Lieferanten();
        lieferant.setId(5L);
        lieferant.setLieferantenname("Muster GmbH");
        when(belegRepository.findById(11L)).thenReturn(java.util.Optional.of(beleg));
        when(lieferantenRepository.findById(5L)).thenReturn(java.util.Optional.of(lieferant));
        var req = new org.example.kalkulationsprogramm.dto.BelegDto.UpdateRequest();
        req.setLieferantId(5L);

        service.updateBeleg(11L, req, null);

        assertThat(beleg.getLieferant()).isSameAs(lieferant);
        verify(zuordnungService).uebernehmeScannerBelegNachCommit(11L);
    }

    @Test
    void lieferantGesetztAberKeinBestellbeleg_legtNichtsAn() {
        org.example.kalkulationsprogramm.domain.Beleg beleg = new org.example.kalkulationsprogramm.domain.Beleg();
        beleg.setId(12L);
        beleg.setDokumentTyp(org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.SONSTIG);
        org.example.kalkulationsprogramm.domain.Lieferanten lieferant = new org.example.kalkulationsprogramm.domain.Lieferanten();
        lieferant.setId(5L);
        when(belegRepository.findById(12L)).thenReturn(java.util.Optional.of(beleg));
        when(lieferantenRepository.findById(5L)).thenReturn(java.util.Optional.of(lieferant));
        var req = new org.example.kalkulationsprogramm.dto.BelegDto.UpdateRequest();
        req.setLieferantId(5L);

        service.updateBeleg(12L, req, null);

        // Ohne erkannte Belegart oder ohne Lieferant: nichts anlegen
        beleg.setDokumentTyp(null);
        service.updateBeleg(12L, req, null);
        when(lieferantenRepository.findById(6L)).thenReturn(java.util.Optional.empty());
        beleg.setDokumentTyp(org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG);
        req.setLieferantId(6L);
        service.updateBeleg(12L, req, null);
        verify(zuordnungService, never()).uebernehmeScannerBelegNachCommit(any());
    }

    @SuppressWarnings("unused")
    private void unused() {
        lenient().when(belegRepository.findById(any())).thenReturn(java.util.Optional.empty());
    }

    // ===================== Listen-DTO (Seiten in BelegListe) =====================

    @Test
    @DisplayName("toListenDto: Eingangsrechnung aus der vorgeladenen Zuordnung, keine Abfrage je Zeile")
    void toListenDto_nutztVorgeladeneEingangsrechnung() {
        Beleg rechnung = new Beleg();
        rechnung.setId(5L);
        rechnung.setDokumentTyp(org.example.kalkulationsprogramm.domain.LieferantDokumentTyp.RECHNUNG);
        org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument g =
                new org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument();
        g.setId(77L);
        g.setBezahlt(true);

        BelegDto.Response r = service.toListenDto(rechnung,
                new org.example.kalkulationsprogramm.service.beleg.BelegListenZusatz(java.util.Map.of(5L, g), java.util.Map.of(), java.util.Map.of()));

        assertThat(r.getEingangsrechnungId()).isEqualTo(77L);
        assertThat(r.getEingangsrechnungBezahlt()).isTrue();
        assertThat(r.getPositionen()).isEmpty();
        assertThat(r.getKostenstellenSplits()).isEmpty();
        verify(lieferantDokumentRepository, never()).findByBelegId(any());
        verify(belegKostenstellenAnteilRepository, never()).findByBelegId(any());
    }

    @Test
    @DisplayName("toListenDto: ohne Rechnungs-Typ keine Eingangsrechnung, auch wenn eine vorgeladen ist")
    void toListenDto_ohneRechnungsTyp() {
        Beleg quittung = new Beleg();
        quittung.setId(6L);
        org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument g =
                new org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument();
        g.setId(78L);

        BelegDto.Response r = service.toListenDto(quittung,
                new org.example.kalkulationsprogramm.service.beleg.BelegListenZusatz(java.util.Map.of(6L, g), java.util.Map.of(), java.util.Map.of()));

        assertThat(r.getEingangsrechnungId()).isNull();
        verify(lieferantDokumentRepository, never()).findByBelegId(any());
    }

    @Test
    @DisplayName("toListenDto: Bezeichnungen der KI-Vorschläge aus der vorgeladenen Zuordnung, kein findById je Zeile")
    void toListenDto_kiVorschlaegeAusZuordnung() {
        Beleg beleg = new Beleg();
        beleg.setId(8L);
        beleg.setKiVorgeschlagenerKostenstelleId(3L);
        beleg.setKiVorgeschlagenerSachkontoId(4L);
        Beleg unbekannt = new Beleg();
        unbekannt.setId(9L);
        unbekannt.setKiVorgeschlagenerKostenstelleId(30L);
        var zusatz = new org.example.kalkulationsprogramm.service.beleg.BelegListenZusatz(
                java.util.Map.of(), java.util.Map.of(3L, "Werkstatt"), java.util.Map.of(4L, "Material"));

        BelegDto.Response r = service.toListenDto(beleg, zusatz);
        BelegDto.Response ohne = service.toListenDto(unbekannt, zusatz);

        assertThat(r.getKiVorgeschlagenerKostenstelleBezeichnung()).isEqualTo("Werkstatt");
        assertThat(r.getKiVorgeschlagenerSachkontoBezeichnung()).isEqualTo("Material");
        assertThat(ohne.getKiVorgeschlagenerKostenstelleId()).isEqualTo(30L);
        assertThat(ohne.getKiVorgeschlagenerKostenstelleBezeichnung()).isNull();
        assertThat(ohne.getKiVorgeschlagenerSachkontoBezeichnung()).isNull();
        verify(kostenstelleRepository, never()).findById(any());
        verify(sachkontoRepository, never()).findById(any());
    }
}
