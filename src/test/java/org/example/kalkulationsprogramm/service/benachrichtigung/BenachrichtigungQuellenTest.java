package org.example.kalkulationsprogramm.service.benachrichtigung;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.example.kalkulationsprogramm.domain.Anfrage;
import org.example.kalkulationsprogramm.domain.AnfrageGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.DokumentFreigabe;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.FreigabeQuellTyp;
import org.example.kalkulationsprogramm.domain.FreigabeStatus;
import org.example.kalkulationsprogramm.domain.Kunde;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.LieferantReklamation;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.domain.Mahnstufe;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.domain.ProjektGeschaeftsdokument;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungKategorieDto;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungZusammenfassungDto;
import org.example.kalkulationsprogramm.repository.AnfrageDokumentRepository;
import org.example.kalkulationsprogramm.repository.AnfrageRepository;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.DokumentFreigabeRepository;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.KalenderEintragRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantGeschaeftsdokumentRepository;
import org.example.kalkulationsprogramm.repository.LieferantReklamationRepository;
import org.example.kalkulationsprogramm.repository.WareneingangKontrolleRepository;
import org.example.kalkulationsprogramm.repository.MonatsSaldoRepository;
import org.example.kalkulationsprogramm.repository.ProjektDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektNotizRepository;
import org.example.kalkulationsprogramm.repository.UrlaubsantragRepository;
import org.example.kalkulationsprogramm.service.EmailGelesenService;
import org.example.kalkulationsprogramm.service.GelesenTestHilfe;
import org.example.kalkulationsprogramm.service.MonatsabschlussBerechtigungService;
import org.example.kalkulationsprogramm.service.PostfachSichtbarkeitService;
import org.example.kalkulationsprogramm.service.ZeiterfassungEinstellungService;
import org.example.kalkulationsprogramm.service.ZeiterfassungSichtbarkeitService;
import org.example.kalkulationsprogramm.service.telefon.TelefonBenachrichtigungService;
import org.example.kalkulationsprogramm.service.telefon.TelefonBerechtigungService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.PlatformTransactionManager;

/**
 * Inhalt der einzelnen Glocken-Quellen (Typ, Beschriftung, Symbol, Links, Schlüssel, Reihenfolge),
 * geprüft über die ganze Glocke. Entstanden als Charakterisierungstest, bevor die Quellen aus
 * {@link BenachrichtigungService} in eigene Klassen ({@link FinanzBenachrichtigungen},
 * {@link MailBenachrichtigungen}, {@link LieferantenBenachrichtigungen},
 * {@link FreigabeBenachrichtigungen}) wanderten – die Glocke muss danach genau dasselbe zeigen.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BenachrichtigungQuellenTest {

    @Mock private EmailRepository emailRepository;
    @Mock private UrlaubsantragRepository urlaubsantragRepository;
    @Mock private ProjektNotizRepository projektNotizRepository;
    @Mock private LieferantGeschaeftsdokumentRepository lieferantGeschaeftsdokumentRepository;
    @Mock private ProjektDokumentRepository projektDokumentRepository;
    @Mock private KalenderEintragRepository kalenderEintragRepository;
    @Mock private LieferantDokumentRepository lieferantDokumentRepository;
    @Mock private LieferantReklamationRepository lieferantReklamationRepository;
    @Mock private WareneingangKontrolleRepository kontrollen;
    @Mock private DokumentFreigabeRepository dokumentFreigabeRepository;
    @Mock private AusgangsGeschaeftsDokumentRepository ausgangsGeschaeftsDokumentRepository;
    @Mock private AnfrageDokumentRepository anfrageDokumentRepository;
    @Mock private AnfrageRepository anfrageRepository;
    @Mock private MonatsSaldoRepository monatsSaldoRepository;
    @Mock private MonatsabschlussBerechtigungService monatsabschlussBerechtigungService;
    @Mock private ZeiterfassungSichtbarkeitService zeiterfassungSichtbarkeitService;
    @Mock private TelefonBerechtigungService telefonBerechtigungService;
    @Mock private TelefonBenachrichtigungService telefonBenachrichtigungService;
    @Mock private PostfachSichtbarkeitService postfachSichtbarkeitService;
    @Mock private EmailGelesenService emailGelesenService;
    @Mock private ZeiterfassungEinstellungService zeiterfassungEinstellungService;
    @Mock private ZeitenBenachrichtigungen zeitenBenachrichtigungen;
    @Mock private EhegattengehaltBenachrichtigungen ehegattengehaltBenachrichtigungen;
    @Mock private MeinUrlaubBenachrichtigungen meinUrlaubBenachrichtigungen;
    @Mock private BenachrichtigungErledigtService erledigtService;
    @Mock private BetriebsstatusService betriebsstatusService;
    @Mock private PlatformTransactionManager transactionManager;

    @org.mockito.Mock private LangeKrankheitBenachrichtigungen langeKrankheitBenachrichtigungen;
    @org.mockito.Mock private OrganigrammBenachrichtigungen organigrammBenachrichtigungen;
    private BenachrichtigungService service;

    private final LocalDate heute = LocalDate.now();

    @BeforeEach
    void aufbauen() {
        GelesenTestHilfe.wieGemeinsam(emailGelesenService);
        given(postfachSichtbarkeitService.verborgeneEmailIds(any())).willReturn(Set.of());
        given(urlaubsantragRepository.findRueckzuege(any())).willReturn(org.springframework.data.domain.Page.empty());
        given(urlaubsantragRepository.findByStatus(any(), any())).willReturn(org.springframework.data.domain.Page.empty());
        given(langeKrankheitBenachrichtigungen.langeKrankheiten()).willReturn(BenachrichtigungService.Quelle.von("LANGE_KRANKHEIT",
                "Lange Krankheit", "Stethoscope", "/langzeitkrankmeldungen", List.of(), BenachrichtigungEintragDto::id, e -> e, 5));
        given(organigrammBenachrichtigungen.organigramm()).willReturn(BenachrichtigungService.Quelle.von("ORGANIGRAMM",
                "Organigramm prüfen", "Network", "/organigramm-editor", List.of(), BenachrichtigungEintragDto::id, e -> e, 5));
        service = new BenachrichtigungService(new UrlaubsantraegeBenachrichtigungen(urlaubsantragRepository), langeKrankheitBenachrichtigungen, organigrammBenachrichtigungen, projektNotizRepository,
                kalenderEintragRepository, anfrageRepository, monatsSaldoRepository,
                monatsabschlussBerechtigungService, zeiterfassungSichtbarkeitService, telefonBerechtigungService,
                telefonBenachrichtigungService, emailRepository, postfachSichtbarkeitService, emailGelesenService,
                zeiterfassungEinstellungService,
                new MailBenachrichtigungen(emailRepository, postfachSichtbarkeitService, emailGelesenService),
                new FinanzBenachrichtigungen(lieferantGeschaeftsdokumentRepository, projektDokumentRepository),
                new LieferantenBenachrichtigungen(lieferantDokumentRepository, lieferantReklamationRepository,
                        kontrollen),
                org.mockito.Mockito.mock(BankverbindungBenachrichtigungen.class),
                org.mockito.Mockito.mock(ZeugnisBenachrichtigungen.class),
                org.mockito.Mockito.mock(RechnungsAufteilungBenachrichtigungen.class),
                new FreigabeBenachrichtigungen(dokumentFreigabeRepository, ausgangsGeschaeftsDokumentRepository,
                        anfrageDokumentRepository, anfrageRepository),
                zeitenBenachrichtigungen, ehegattengehaltBenachrichtigungen, meinUrlaubBenachrichtigungen,
                erledigtService, betriebsstatusService, transactionManager);
    }

    @Test
    @DisplayName("Reihenfolge aller Quellen bleibt gleich (alle Rechte)")
    void reihenfolgeAllerQuellen() {
        Authentication admin = UsernamePasswordAuthenticationToken.authenticated("admin", null,
                org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_ADMIN"));
        given(betriebsstatusService.darfSehen(admin)).willReturn(true);
        given(zeiterfassungSichtbarkeitService.darfZeiterfassungSehen(admin)).willReturn(true);
        given(monatsabschlussBerechtigungService.darfMonatAbschliessen(admin)).willReturn(true);
        given(telefonBerechtigungService.darfTelefonSehen(admin)).willReturn(true);

        assertThat(service.quellen(1L, admin).stream().map(BenachrichtigungService.QuellenAufruf::typ).toList())
                .containsExactly("SICHERUNG", "UPDATE", "ANFRAGEN_WEBSEITE", "EMAILS", "EMAILS_SPAM_VERDACHT", "EMAILS_PROJECTS",
                        "EMAILS_OFFERS", "EMAILS_SUPPLIERS", "MEIN_URLAUB", "URLAUBSANTRAEGE", "LANGE_KRANKHEIT", "ORGANIGRAMM",
                        "BAUTAGEBUCH", "EINGANG_FAELLIG", "AUSGANG_UEBERFAELLIG", "RECHNUNGEN",
                        "EHEGATTENGEHALT_FEHLT", "TERMINE", "LIEFERSCHEINE", "REKLAMATIONEN", "FREIGABEN_ANGENOMMEN",
                        "ZEITEN_AUTO_BEENDET", "ZEITEN_UEBERSCHNEIDUNG", "MONATSABSCHLUSS", "SPRACHNACHRICHTEN",
                        "VERPASSTE_ANRUFE");
    }

    // ── Finanzen ──────────────────────────────────────────────────────────

    @Test
    @DisplayName("Eingangsrechnungen: fällig in höchstens 3 Tagen, Fristtext je Abstand")
    void eingangsrechnungenBaldFaellig() {
        LieferantGeschaeftsdokument ueberfaellig = eingangsrechnung(1L, "ER-1", heute.minusDays(2), null, true);
        LieferantGeschaeftsdokument heuteFaellig = eingangsrechnung(2L, null, heute, null, false);
        LieferantGeschaeftsdokument inDrei = eingangsrechnung(3L, "ER-3", heute.plusDays(3), null, true);
        LieferantGeschaeftsdokument inVier = eingangsrechnung(4L, "ER-4", heute.plusDays(4), null, true);
        LieferantGeschaeftsdokument ohneZiel = eingangsrechnung(5L, "ER-5", null, null, true);
        given(lieferantGeschaeftsdokumentRepository.findAllOffeneEingangsrechnungen())
                .willReturn(List.of(ueberfaellig, heuteFaellig, inDrei, inVier, ohneZiel));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, null, true);

        assertThat(kategorie(summary, "EINGANG_FAELLIG")).isEqualTo(new BenachrichtigungKategorieDto(
                "EINGANG_FAELLIG", "Eingangsrechnungen bald fällig", 3, 3, "AlertTriangle", "/offeneposten?tab=eingang"));
        assertThat(eintraege(summary, "EINGANG_FAELLIG")).containsExactlyInAnyOrder(
                new BenachrichtigungEintragDto("EINGANG_FAELLIG:1", "EINGANG_FAELLIG", "ER-1",
                        "Mustermann Metall GmbH – Überfällig seit 2 Tagen", heute.minusDays(2).toString(),
                        "/offeneposten?tab=eingang&dokumentId=1"),
                new BenachrichtigungEintragDto("EINGANG_FAELLIG:2", "EINGANG_FAELLIG", "Rechnung",
                        " – Heute fällig", heute.toString(), "/offeneposten?tab=eingang&dokumentId=2"),
                new BenachrichtigungEintragDto("EINGANG_FAELLIG:3", "EINGANG_FAELLIG", "ER-3",
                        "Mustermann Metall GmbH – In 3 Tagen fällig", heute.plusDays(3).toString(),
                        "/offeneposten?tab=eingang&dokumentId=3"));
    }

    @Test
    @DisplayName("Neue Lieferantenrechnungen: letzte 7 Tage, jüngste zuerst")
    void neueLieferantenrechnungen() {
        LieferantGeschaeftsdokument gestern = eingangsrechnung(11L, "ER-11", null, heute.minusDays(1), true);
        LieferantGeschaeftsdokument vorDrei = eingangsrechnung(12L, null, null, heute.minusDays(3), false);
        LieferantGeschaeftsdokument vorSieben = eingangsrechnung(13L, "ER-13", null, heute.minusDays(7), true);
        LieferantGeschaeftsdokument ohneDatum = eingangsrechnung(14L, "ER-14", null, null, true);
        given(lieferantGeschaeftsdokumentRepository.findAllOffeneEingangsrechnungen())
                .willReturn(List.of(vorDrei, vorSieben, ohneDatum, gestern));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, null, true);

        assertThat(kategorie(summary, "RECHNUNGEN")).isEqualTo(new BenachrichtigungKategorieDto(
                "RECHNUNGEN", "Neue Lieferantenrechnungen", 2, 0, "Truck", "/offeneposten?tab=eingang"));
        assertThat(eintraege(summary, "RECHNUNG")).containsExactly(
                new BenachrichtigungEintragDto("RECHNUNG:11", "RECHNUNG", "ER-11", "Mustermann Metall GmbH",
                        heute.minusDays(1).toString(), "/offeneposten?tab=eingang&dokumentId=11"),
                new BenachrichtigungEintragDto("RECHNUNG:12", "RECHNUNG", "Rechnung", "",
                        heute.minusDays(3).toString(), "/offeneposten?tab=eingang&dokumentId=12"));
    }

    @Test
    @DisplayName("Ausgangsrechnungen: nur überfällige ohne Mahnung, mit Kundenname")
    void ausgangsrechnungenUeberfaellig() {
        ProjektGeschaeftsdokument ueberfaellig = ausgangsrechnung(21L, "RE-2026-001", heute.minusDays(5), null, true);
        ProjektGeschaeftsdokument ohneProjekt = ausgangsrechnung(22L, "RE-2026-002", heute.minusDays(1), null, false);
        ProjektGeschaeftsdokument gemahnt = ausgangsrechnung(23L, "RE-2026-003", heute.minusDays(9),
                Mahnstufe.ERSTE_MAHNUNG, true);
        ProjektGeschaeftsdokument heuteFaellig = ausgangsrechnung(24L, "RE-2026-004", heute, null, true);
        ProjektGeschaeftsdokument ohneDatum = ausgangsrechnung(25L, "RE-2026-005", null, null, true);
        given(projektDokumentRepository.findOffeneGeschaeftsdokumente())
                .willReturn(List.of(ohneProjekt, ueberfaellig, gemahnt, heuteFaellig, ohneDatum));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, null, true);

        assertThat(kategorie(summary, "AUSGANG_UEBERFAELLIG")).isEqualTo(new BenachrichtigungKategorieDto(
                "AUSGANG_UEBERFAELLIG", "Ausgangsrechnungen überfällig", 2, 2, "AlertTriangle",
                "/offeneposten?tab=ausgang"));
        assertThat(eintraege(summary, "AUSGANG_UEBERFAELLIG")).containsExactly(
                new BenachrichtigungEintragDto("AUSGANG_UEBERFAELLIG:21", "AUSGANG_UEBERFAELLIG",
                        "RE-2026-001 überfällig", "Max Mustermann – seit 5 Tagen", heute.minusDays(5).toString(),
                        "/offeneposten?tab=ausgang&dokumentId=21"),
                new BenachrichtigungEintragDto("AUSGANG_UEBERFAELLIG:22", "AUSGANG_UEBERFAELLIG",
                        "RE-2026-002 überfällig", " – seit 1 Tagen", heute.minusDays(1).toString(),
                        "/offeneposten?tab=ausgang&dokumentId=22"));
    }

    @Test
    @DisplayName("Kurzfassung zeigt die am längsten überfälligen Ausgangsrechnungen, egal wie die Datenbank sie liefert")
    void kurzfassungZeigtAeltesteAusgangsrechnungen() {
        given(projektDokumentRepository.findOffeneGeschaeftsdokumente()).willReturn(List.of(
                ausgangsrechnung(1L, "RE-1", heute.minusDays(1), null, true),
                ausgangsrechnung(2L, "RE-2", heute.minusDays(2), null, true),
                ausgangsrechnung(3L, "RE-3", heute.minusDays(3), null, true),
                ausgangsrechnung(40L, "RE-40", heute.minusDays(40), null, true)));

        assertThat(eintraege(service.zusammenfassung(null, null), "AUSGANG_UEBERFAELLIG"))
                .extracting(BenachrichtigungEintragDto::id)
                .containsExactly("AUSGANG_UEBERFAELLIG:40", "AUSGANG_UEBERFAELLIG:3", "AUSGANG_UEBERFAELLIG:2");
    }

    // ── Lieferanten ───────────────────────────────────────────────────────

    @Test
    @DisplayName("Lieferscheine: Nummer oder Dateiname, Lieferant und Hochlader, Link zum Lieferanten")
    void lieferscheine() {
        LieferantDokument mitAllem = new LieferantDokument();
        mitAllem.setId(31L);
        mitAllem.setLieferant(lieferant());
        LieferantGeschaeftsdokument daten = new LieferantGeschaeftsdokument();
        daten.setDokumentNummer("LS-4711");
        mitAllem.setGeschaeftsdaten(daten);
        Mitarbeiter max = new Mitarbeiter();
        max.setVorname("Max");
        max.setNachname("Mustermann");
        mitAllem.setUploadedBy(max);
        mitAllem.setUploadDatum(LocalDateTime.of(2026, 11, 29, 9, 30));
        LieferantDokument nurDatei = new LieferantDokument();
        nurDatei.setId(32L);
        nurDatei.setOriginalDateiname("scan.pdf");
        LieferantDokument leer = new LieferantDokument();
        leer.setId(33L);
        given(lieferantDokumentRepository.findRecentLieferscheine(any(LocalDateTime.class)))
                .willReturn(List.of(mitAllem, nurDatei, leer));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, null, true);

        assertThat(kategorie(summary, "LIEFERSCHEINE")).isEqualTo(new BenachrichtigungKategorieDto(
                "LIEFERSCHEINE", "Neue Lieferscheine", 3, 0, "Truck", "/lieferanten"));
        assertThat(eintraege(summary, "LIEFERSCHEIN")).containsExactlyInAnyOrder(
                new BenachrichtigungEintragDto("LIEFERSCHEIN:31", "LIEFERSCHEIN", "LS-4711",
                        "Mustermann Metall GmbH – von Max Mustermann", "2026-11-29T09:30",
                        "/lieferanten?lieferantId=9&tab=dokumente"),
                new BenachrichtigungEintragDto("LIEFERSCHEIN:32", "LIEFERSCHEIN", "scan.pdf", "", "", "/lieferanten"),
                new BenachrichtigungEintragDto("LIEFERSCHEIN:33", "LIEFERSCHEIN", "Lieferschein", "", "",
                        "/lieferanten"));
    }

    @Test
    @DisplayName("Reklamationen: Beschreibung auf 60 Zeichen gekürzt, ohne Lieferant Link auf die Liste")
    void reklamationen() {
        LieferantReklamation lang = new LieferantReklamation();
        lang.setId(41L);
        lang.setLieferant(lieferant());
        lang.setBeschreibung("x".repeat(70));
        lang.setErstelltAm(LocalDateTime.of(2026, 11, 28, 14, 0));
        LieferantReklamation leer = new LieferantReklamation();
        leer.setId(42L);
        leer.setBeschreibung("  ");
        given(lieferantReklamationRepository.findByStatusOrderByErstelltAmDesc(any())).willReturn(List.of(lang, leer));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, null, true);

        assertThat(kategorie(summary, "REKLAMATIONEN")).isEqualTo(new BenachrichtigungKategorieDto(
                "REKLAMATIONEN", "Offene Reklamationen", 2, 2, "AlertTriangle", "/lieferanten"));
        assertThat(eintraege(summary, "REKLAMATION")).containsExactlyInAnyOrder(
                new BenachrichtigungEintragDto("REKLAMATION:41", "REKLAMATION", "Reklamation: Mustermann Metall GmbH",
                        "x".repeat(60) + "…", "2026-11-28T14:00", "/lieferanten?lieferantId=9&tab=reklamationen"),
                new BenachrichtigungEintragDto("REKLAMATION:42", "REKLAMATION", "Reklamation: ", "Keine Beschreibung",
                        "", "/lieferanten"));
    }

    @Test
    @DisplayName("Reklamation aus einer Kontrolle: Der Link öffnet die Lieferung, eine Abfrage für alle")
    void reklamationAusKontrolle() {
        LieferantReklamation ausKontrolle = new LieferantReklamation();
        ausKontrolle.setId(41L);
        ausKontrolle.setLieferant(lieferant());
        LieferantReklamation vonHand = new LieferantReklamation();
        vonHand.setId(42L);
        vonHand.setLieferant(lieferant());
        given(lieferantReklamationRepository.findByStatusOrderByErstelltAmDesc(any()))
                .willReturn(List.of(ausKontrolle, vonHand));
        var treffer = org.mockito.Mockito.mock(WareneingangKontrolleRepository.ReklamationLieferung.class);
        given(treffer.getReklamationId()).willReturn(41L);
        given(treffer.getLieferungId()).willReturn(7L);
        given(kontrollen.findeLieferungen(List.of(41L, 42L))).willReturn(List.of(treffer));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, null, true);

        assertThat(eintraege(summary, "REKLAMATION")).extracting(BenachrichtigungEintragDto::link)
                .containsExactlyInAnyOrder("/bestellungen?tab=wareneingang&lieferung=7",
                        "/lieferanten?lieferantId=9&tab=reklamationen");
    }

    // ── Freigaben ─────────────────────────────────────────────────────────

    @Test
    @DisplayName("Freigaben: Link führt zum Projekt, zur Anfrage oder auf die Liste")
    void freigabeLinks() {
        AusgangsGeschaeftsDokument mitProjekt = new AusgangsGeschaeftsDokument();
        mitProjekt.setProjekt(projekt(11L));
        Anfrage umgewandelt = anfrage(21L, projekt(12L));
        AusgangsGeschaeftsDokument anfrageMitProjekt = new AusgangsGeschaeftsDokument();
        anfrageMitProjekt.setAnfrage(umgewandelt);
        Anfrage offen = anfrage(22L, null);
        AusgangsGeschaeftsDokument anfrageOffen = new AusgangsGeschaeftsDokument();
        anfrageOffen.setAnfrage(offen);
        AusgangsGeschaeftsDokument ohneBezug = new AusgangsGeschaeftsDokument();
        AnfrageGeschaeftsdokument anfrageDokument = new AnfrageGeschaeftsdokument();
        anfrageDokument.setAnfrage(anfrage(23L, null));
        given(ausgangsGeschaeftsDokumentRepository.findById(101L)).willReturn(Optional.of(mitProjekt));
        given(ausgangsGeschaeftsDokumentRepository.findById(102L)).willReturn(Optional.of(anfrageMitProjekt));
        given(ausgangsGeschaeftsDokumentRepository.findById(103L)).willReturn(Optional.of(anfrageOffen));
        given(ausgangsGeschaeftsDokumentRepository.findById(104L)).willReturn(Optional.of(ohneBezug));
        given(ausgangsGeschaeftsDokumentRepository.findById(105L)).willReturn(Optional.empty());
        given(anfrageDokumentRepository.findById(106L)).willReturn(Optional.of(anfrageDokument));
        given(anfrageRepository.findById(21L)).willReturn(Optional.of(umgewandelt));
        given(anfrageRepository.findById(22L)).willReturn(Optional.of(offen));
        given(anfrageRepository.findById(23L)).willReturn(Optional.empty());
        given(dokumentFreigabeRepository.findKuerzlichAkzeptiert(any(LocalDateTime.class))).willReturn(List.of(
                freigabe(1L, FreigabeQuellTyp.AUSGANGS_DOKUMENT, 101L),
                freigabe(2L, FreigabeQuellTyp.AUSGANGS_DOKUMENT, 102L),
                freigabe(3L, FreigabeQuellTyp.AUSGANGS_DOKUMENT, 103L),
                freigabe(4L, FreigabeQuellTyp.AUSGANGS_DOKUMENT, 104L),
                freigabe(5L, FreigabeQuellTyp.AUSGANGS_DOKUMENT, 105L),
                freigabe(6L, FreigabeQuellTyp.ANFRAGE, 106L),
                freigabe(7L, FreigabeQuellTyp.PROJEKT, 107L),
                freigabe(8L, null, null)));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, null, true);

        assertThat(kategorie(summary, "FREIGABEN_ANGENOMMEN")).isEqualTo(new BenachrichtigungKategorieDto(
                "FREIGABEN_ANGENOMMEN", "Digital angenommen", 8, 0, "FileText", "/anfragen?freigabe=accepted"));
        assertThat(eintraege(summary, "FREIGABE_ANGENOMMEN")).extracting(i -> i.id() + " " + i.link())
                .containsExactlyInAnyOrder(
                        "FREIGABE_ANGENOMMEN:1 /projekte?projektId=11",
                        "FREIGABE_ANGENOMMEN:2 /projekte?projektId=12",
                        "FREIGABE_ANGENOMMEN:3 /anfragen?anfrageId=22",
                        "FREIGABE_ANGENOMMEN:4 /anfragen",
                        "FREIGABE_ANGENOMMEN:5 /anfragen",
                        "FREIGABE_ANGENOMMEN:6 /anfragen?anfrageId=23",
                        "FREIGABE_ANGENOMMEN:7 /projekte",
                        "FREIGABE_ANGENOMMEN:8 /anfragen");
        assertThat(eintraege(summary, "FREIGABE_ANGENOMMEN")).filteredOn(i -> i.id().endsWith(":1")).singleElement()
                .satisfies(i -> {
                    assertThat(i.title()).isEqualTo("Angebot AG-1 angenommen");
                    assertThat(i.subtitle()).isEqualTo("Von: Max Mustermann");
                });
        assertThat(eintraege(summary, "FREIGABE_ANGENOMMEN")).filteredOn(i -> i.id().endsWith(":8")).singleElement()
                .satisfies(i -> {
                    assertThat(i.title()).isEqualTo("Dokument  angenommen");
                    assertThat(i.subtitle()).isEqualTo("Von: Kunde");
                    assertThat(i.timestamp()).isEmpty();
                });
    }

    // ── Mails ─────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Mail-Ordner: Beschriftung, Links je Ordner, Schlüssel EMAIL:id, jüngste zuerst")
    void mailOrdnerBeschriftungUndLinks() {
        Email alt = mail(61L, "Angebot Carport", LocalDateTime.of(2026, 11, 27, 8, 0));
        Email neu = mail(62L, "Rückfrage Geländer", LocalDateTime.of(2026, 11, 28, 8, 0));
        given(emailRepository.findInboxFiltered()).willReturn(List.of(alt, neu));
        Email lieferant = mail(63L, "Lieferung KW 49", LocalDateTime.of(2026, 11, 26, 8, 0));
        given(emailRepository.findLieferantEmails()).willReturn(List.of(lieferant));
        Email angebot = mail(64L, "Anfrage Treppe", LocalDateTime.of(2026, 11, 25, 8, 0));
        given(emailRepository.findAnfrageEmails()).willReturn(List.of(angebot));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, null, true);

        assertThat(kategorie(summary, "EMAILS")).isEqualTo(new BenachrichtigungKategorieDto(
                "EMAILS", "Ungelesene E-Mails", 2, 0, "Mail", "/emails"));
        assertThat(kategorie(summary, "EMAILS_SUPPLIERS")).isEqualTo(new BenachrichtigungKategorieDto(
                "EMAILS_SUPPLIERS", "Ungelesene Lieferanten-E-Mails", 1, 0, "Mail", "/emails/suppliers"));
        assertThat(kategorie(summary, "EMAILS_OFFERS")).isEqualTo(new BenachrichtigungKategorieDto(
                "EMAILS_OFFERS", "Ungelesene Angebots-E-Mails", 1, 0, "Mail", "/emails/offers"));
        assertThat(eintraege(summary, "EMAIL")).containsExactly(
                new BenachrichtigungEintragDto("EMAIL:62", "EMAIL", "Rückfrage Geländer", "Von: kunde@example.org",
                        "2026-11-28T08:00", "/emails/inbox/62"),
                new BenachrichtigungEintragDto("EMAIL:61", "EMAIL", "Angebot Carport", "Von: kunde@example.org",
                        "2026-11-27T08:00", "/emails/inbox/61"),
                new BenachrichtigungEintragDto("EMAIL:63", "EMAIL", "Lieferung KW 49", "Von: kunde@example.org",
                        "2026-11-26T08:00", "/emails/suppliers/63"),
                new BenachrichtigungEintragDto("EMAIL:64", "EMAIL", "Anfrage Treppe", "Von: kunde@example.org",
                        "2026-11-25T08:00", "/emails/offers/64"));
    }

    @Test
    @DisplayName("Spam und Newsletter klingeln nie: keine Quelle, keine Abfrage")
    void spamUndNewsletterKlingelnNie() {
        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, null, true);

        assertThat(summary.categories()).extracting(BenachrichtigungKategorieDto::type)
                .doesNotContain("EMAILS_SPAM", "EMAILS_NEWSLETTER");
        assertThat(BenachrichtigungService.KATEGORIEN).doesNotContain("EMAILS_SPAM", "EMAILS_NEWSLETTER");
    }

    @Test
    @DisplayName("Mail-Hinweise fehlen ganz, wenn sich die Sichtbarkeit nicht ermitteln lässt")
    void ohneSichtbarkeitKeineMailQuellen() {
        given(postfachSichtbarkeitService.fuer(any())).willThrow(new IllegalStateException("kaputt"));

        assertThat(service.quellen(null, null).stream().map(BenachrichtigungService.QuellenAufruf::typ).toList())
                .noneMatch(t -> t.startsWith("EMAILS"));
    }

    // ── Helfer ────────────────────────────────────────────────────────────

    private static BenachrichtigungKategorieDto kategorie(BenachrichtigungZusammenfassungDto summary, String typ) {
        return summary.categories().stream().filter(c -> c.type().equals(typ)).findFirst().orElseThrow();
    }

    private static List<BenachrichtigungEintragDto> eintraege(BenachrichtigungZusammenfassungDto summary, String typ) {
        // Ohne die Einordnung – die prüft MeldungsEinordnungTest
        return summary.recentItems().stream().filter(i -> i.type().equals(typ))
                .map(i -> new BenachrichtigungEintragDto(i.id(), i.type(), i.title(), i.subtitle(), i.timestamp(), i.link())).toList();
    }

    private static Lieferanten lieferant() {
        Lieferanten l = new Lieferanten();
        l.setId(9L);
        l.setLieferantenname("Mustermann Metall GmbH");
        return l;
    }

    private static LieferantGeschaeftsdokument eingangsrechnung(long id, String nummer, LocalDate ziel,
            LocalDate datum, boolean mitLieferant) {
        LieferantGeschaeftsdokument gd = new LieferantGeschaeftsdokument();
        gd.setId(id);
        gd.setDokumentNummer(nummer);
        gd.setZahlungsziel(ziel);
        gd.setDokumentDatum(datum);
        if (mitLieferant) {
            LieferantDokument dokument = new LieferantDokument();
            dokument.setLieferant(lieferant());
            gd.setDokument(dokument);
        }
        return gd;
    }

    private static ProjektGeschaeftsdokument ausgangsrechnung(long id, String nummer, LocalDate faellig,
            Mahnstufe mahnstufe, boolean mitKunde) {
        ProjektGeschaeftsdokument g = new ProjektGeschaeftsdokument();
        g.setId(id);
        g.setDokumentid(nummer);
        g.setFaelligkeitsdatum(faellig);
        g.setMahnstufe(mahnstufe);
        if (mitKunde) {
            Kunde kunde = new Kunde();
            kunde.setName("Max Mustermann");
            Projekt projekt = new Projekt();
            projekt.setKundenId(kunde);
            g.setProjekt(projekt);
        }
        return g;
    }

    private static Projekt projekt(long id) {
        Projekt p = new Projekt();
        p.setId(id);
        return p;
    }

    private static Anfrage anfrage(long id, Projekt projekt) {
        Anfrage a = new Anfrage();
        a.setId(id);
        a.setProjekt(projekt);
        return a;
    }

    private static DokumentFreigabe freigabe(long id, FreigabeQuellTyp typ, Long quelle) {
        DokumentFreigabe f = new DokumentFreigabe();
        f.setId(id);
        f.setStatus(FreigabeStatus.ACCEPTED);
        f.setQuellTyp(typ);
        f.setQuellDokumentId(quelle);
        if (typ != null) {
            f.setAkzeptiertAm(LocalDateTime.of(2026, 11, 20, 10, (int) id));
            f.setKundeName("Max Mustermann");
            f.setDokumentArt("Angebot");
            f.setDokumentNummer("AG-" + id);
            f.setVorzeitigerBeginn(null);
        }
        return f;
    }

    private static Email mail(long id, String betreff, LocalDateTime gesendet) {
        Email e = new Email();
        e.setId(id);
        e.setMessageId("<" + id + "@example.org>");
        e.setSubject(betreff);
        e.setFromAddress("kunde@example.org");
        e.setDirection(EmailDirection.IN);
        e.setSentAt(gesendet);
        return e;
    }
}
