package org.example.kalkulationsprogramm.service.benachrichtigung;

import java.time.LocalDateTime;
import java.util.List;

import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungEintragDto;
import org.example.kalkulationsprogramm.dto.Benachrichtigung.BenachrichtigungZusammenfassungDto;
import org.example.kalkulationsprogramm.domain.DokumentFreigabe;
import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;
import org.example.kalkulationsprogramm.domain.FreigabeStatus;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Zeitbuchung;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

/**
 * Inhalt der Benachrichtigungs-Glocke (früher Tests des NotificationControllers):
 * 1. Selbst gesendete (OUT) E-Mails dürfen nicht in der Glocke gezählt werden,
 *    auch nicht in den Zusatz-Ordnern (Projekte, Angebote, Lieferanten,
 *    Spam, Newsletter), deren Repo-Queries die Direction nicht filtern.
 * 2. Digital angenommene Freigaben sollen 30 Tage lang in der Glocke
 *    erscheinen (vorher nur 7 Tage – Annahmen verschwanden zu schnell).
 *
 */
class BenachrichtigungServiceTest extends BenachrichtigungServiceBasis {

    @Test
    void ohneZeiterfassungsRecht_keineUrlaubsantraegeKeineBeendetenZeitenKeinMonatsabschluss() {
        var auth = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("session", null, List.of());
        given(zeiterfassungSichtbarkeitService.darfZeiterfassungSehen(auth)).willReturn(false);
        given(monatsabschlussBerechtigungService.darfMonatAbschliessen(auth)).willReturn(true);

        var kategorien = service.quellen(1L, auth).stream().map(q -> q.typ()).toList();

        org.assertj.core.api.Assertions.assertThat(kategorien)
                .doesNotContain("URLAUBSANTRAEGE", "ZEITEN_AUTO_BEENDET", "MONATSABSCHLUSS")
                .contains("TERMINE", "MEIN_URLAUB"); // eigene Anträge braucht kein Zeiterfassungs-Recht
        org.assertj.core.api.Assertions.assertThat(BenachrichtigungService.KATEGORIEN).contains("MEIN_URLAUB");
    }

    @Test
    void werkstoffzeugnisseNurMitRecht() {
        var auth = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("max", null, List.of());
        org.assertj.core.api.Assertions.assertThat(service.quellen(1L, auth)).extracting(q -> q.typ())
                .doesNotContain("WERKSTOFFZEUGNISSE_PRUEFEN", "RECHNUNGEN_NEU_AUFTEILEN");
        given(zeugnisBenachrichtigungen.darfSehen(auth)).willReturn(true);
        given(rechnungsAufteilungBenachrichtigungen.darfSehen(auth)).willReturn(true);
        org.assertj.core.api.Assertions.assertThat(service.quellen(1L, auth)).extracting(q -> q.typ())
                .contains("WERKSTOFFZEUGNISSE_PRUEFEN", "RECHNUNGEN_NEU_AUFTEILEN");
    }

    @Test
    void ehegattengehaltNurFuerAdmins() {
        var admin = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("admin", null, List.of());
        var nutzer = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("nutzer", null, List.of());
        given(betriebsstatusService.darfSehen(admin)).willReturn(true);
        given(betriebsstatusService.darfSehen(nutzer)).willReturn(false);

        org.assertj.core.api.Assertions.assertThat(service.quellen(1L, admin).stream().map(q -> q.typ()).toList())
                .contains("EHEGATTENGEHALT_FEHLT");
        org.assertj.core.api.Assertions.assertThat(service.quellen(1L, nutzer).stream().map(q -> q.typ()).toList())
                .doesNotContain("EHEGATTENGEHALT_FEHLT");
        org.assertj.core.api.Assertions.assertThat(BenachrichtigungService.KATEGORIEN).contains("EHEGATTENGEHALT_FEHLT");
    }

    @Test
    @DisplayName("Offene Anträge sieht jeder Admin, bis er sie für sich wegklickt; sonst niemand, auch nicht mit Zeiterfassungs-Recht")
    void offeneAntraegeSiehtJederAdmin() {
        given(urlaubsantragRepository.findByStatus(org.mockito.ArgumentMatchers.eq(org.example.kalkulationsprogramm.domain.Urlaubsantrag.Status.OFFEN), any())).willReturn(new org.springframework.data.domain.PageImpl<>(List.of(antrag(1))));
        for (String name : List.of("max", "erika")) {
            given(emailGelesenService.benutzerIdFuer(org.mockito.ArgumentMatchers.argThat(a -> a != null && name.equals(a.getName()))))
                    .willReturn(java.util.Optional.of((long) name.length()));
            assertThat(offeneAntraege(name)).containsExactly("URLAUBSANTRAG:1");
        }
        given(erledigtService.erledigteSchluessel(3L)).willReturn(java.util.Set.of("URLAUBSANTRAG:1"));
        assertThat(offeneAntraege("max")).isEmpty();
        assertThat(offeneAntraege("erika")).containsExactly("URLAUBSANTRAG:1");

        var ohneAdmin = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("session", null, List.of());
        assertThat(service.quellen(1L, ohneAdmin)).extracting(q -> q.typ()).doesNotContain("URLAUBSANTRAEGE", "LANGE_KRANKHEIT", "ORGANIGRAMM");
    }

    private List<String> offeneAntraege(String admin) {
        var auth = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(admin, null,
                org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_ADMIN"));
        return service.zusammenfassung(null, auth).recentItems().stream().filter(i -> "URLAUBSANTRAG".equals(i.type()))
                .map(BenachrichtigungEintragDto::id).toList();
    }

    @Test
    void mitZeiterfassungsRecht_automatischBeendeteZeitenInDerGlocke() {
        var auth = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("session", null, List.of());

        var kategorien = service.quellen(1L, auth).stream().map(q -> q.typ()).toList();

        org.assertj.core.api.Assertions.assertThat(kategorien).contains("ZEITEN_AUTO_BEENDET");
    }

    @Test
    void abschlussHinweisNurAusSessionUndGebundeltMitKalenderlink() {
        var auth = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("session", null, List.of());
        given(monatsabschlussBerechtigungService.darfMonatAbschliessen(auth)).willReturn(true);
        var month = org.mockito.Mockito.mock(org.example.kalkulationsprogramm.repository.MonatsSaldoRepository.OffenerMonat.class);
        given(month.getJahr()).willReturn(2026); given(month.getMonat()).willReturn(8); given(month.getAnzahl()).willReturn(3);
        given(monatsSaldoRepository.findOffeneAbschlussMonate(java.time.LocalDate.now().withDayOfMonth(1), null)).willReturn(List.of(month));
        var summary = service.zusammenfassung(999L, auth);
        assertThat(summary.categories()).filteredOn(c -> c.type().equals("MONATSABSCHLUSS")).singleElement()
                .satisfies(c -> { assertThat(c.count()).as("einmal je Monat, nicht je Mitarbeiter").isEqualTo(1); assertThat(c.link()).isEqualTo("/monatsabschluss?jahr=2026&monat=8"); });
        assertThat(summary.recentItems()).filteredOn(c -> c.type().equals("MONATSABSCHLUSS")).hasSize(1);
        org.mockito.Mockito.verify(monatsSaldoRepository).findOffeneAbschlussMonate(java.time.LocalDate.now().withDayOfMonth(1), null);
    }

    @Test
    @DisplayName("Monatsabschluss: Monate vor dem Start der Zeiterfassung werden nicht verlangt")
    void abschlussHinweisErstAbStartDerZeiterfassung() {
        var auth = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("session", null, List.of());
        var start = java.time.LocalDate.of(2025, 3, 1);
        given(monatsabschlussBerechtigungService.darfMonatAbschliessen(auth)).willReturn(true);
        given(zeiterfassungEinstellungService.ersterAbschlussMonat()).willReturn(start);
        given(monatsSaldoRepository.findOffeneAbschlussMonate(any(), any())).willReturn(List.of());

        var summary = service.zusammenfassung(999L, auth);

        org.mockito.Mockito.verify(monatsSaldoRepository).findOffeneAbschlussMonate(java.time.LocalDate.now().withDayOfMonth(1), start);
        assertThat(summary.categories()).noneMatch(c -> c.type().equals("MONATSABSCHLUSS"));
    }

    @Test
    @DisplayName("Telefon: neue AB-Nachrichten und verpasste Anrufe nur mit Telefon-Recht")
    void telefonSpalteNurMitRecht() {
        var auth = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("session", null, List.of());
        var zeit = LocalDateTime.of(2026, 9, 29, 8, 14);
        given(telefonBenachrichtigungService.neueSprachnachrichten()).willReturn(List.of(
                new org.example.kalkulationsprogramm.service.telefon.TelefonBenachrichtigungService.Eintrag(
                        "SPRACHNACHRICHT", "Mustermann GmbH", "AB Nacht · heute 08:14 · 0:42", zeit, "/telefon/anrufbeantworter?nachricht=3")));
        given(telefonBenachrichtigungService.offeneVerpassteAnrufe()).willReturn(List.of(
                new org.example.kalkulationsprogramm.service.telefon.TelefonBenachrichtigungService.Eintrag(
                        "VERPASSTER_ANRUF", "0931 1234567", "Verpasst · heute 08:20", zeit.plusMinutes(6), "/telefon/anrufe?anruf=7"),
                new org.example.kalkulationsprogramm.service.telefon.TelefonBenachrichtigungService.Eintrag(
                        "VERPASSTER_ANRUF", "0931 7654321", "Verpasst · heute 08:10", zeit.minusMinutes(4), "/telefon/anrufe?anruf=6")));

        given(telefonBerechtigungService.darfTelefonSehen(auth)).willReturn(false);
        assertThat(service.zusammenfassung(null, auth).categories())
                .noneMatch(c -> c.type().equals("SPRACHNACHRICHTEN") || c.type().equals("VERPASSTE_ANRUFE"));

        given(telefonBerechtigungService.darfTelefonSehen(auth)).willReturn(true);
        var summary = service.zusammenfassung(null, auth);
        assertThat(summary.categories()).filteredOn(c -> c.type().equals("SPRACHNACHRICHTEN")).singleElement()
                .satisfies(c -> { assertThat(c.count()).isEqualTo(1); assertThat(c.link()).isEqualTo("/telefon/anrufbeantworter"); });
        assertThat(summary.categories()).filteredOn(c -> c.type().equals("VERPASSTE_ANRUFE")).singleElement()
                .satisfies(c -> assertThat(c.count()).isEqualTo(2));
        assertThat(summary.recentItems()).filteredOn(i -> i.type().equals("VERPASSTER_ANRUF")).hasSize(2);
        assertThat(summary.recentItems()).filteredOn(i -> i.type().equals("SPRACHNACHRICHT")).singleElement()
                .satisfies(i -> assertThat(i.link()).isEqualTo("/telefon/anrufbeantworter?nachricht=3"));
        assertThat(summary.totalCount()).isGreaterThanOrEqualTo(3);
    }

    @Test
    @DisplayName("Telefon-Fehler bricht die Glocke nicht")
    void telefonFehlerIstHarmlos() {
        var auth = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("session", null, List.of());
        given(telefonBerechtigungService.darfTelefonSehen(auth)).willReturn(true);
        given(telefonBenachrichtigungService.neueSprachnachrichten()).willThrow(new IllegalStateException("DB weg"));
        assertThat(service.zusammenfassung(null, auth).categories()).noneMatch(c -> c.type().equals("SPRACHNACHRICHTEN"));
    }

    @Test
    void freiUebermittelteMitarbeiterIdGibtKeinenAbschlussHinweis() {
        assertThat(service.zusammenfassung(9L, null).categories()).noneMatch(c -> c.type().equals("MONATSABSCHLUSS"));
        org.mockito.Mockito.verifyNoInteractions(monatsSaldoRepository);
    }

    @Test
    @DisplayName("Selbst gesendete (OUT) Projekt-E-Mails zählen NICHT in der Glocke")
    void outboundEmailsAreIgnoredInProjectFolder() {
        Email eingehendUngelesen = email("Anfrage Bauvorhaben",
                "kunde@example.com", EmailDirection.IN, false, EmailZuordnungTyp.PROJEKT);
        Email selbstGesendet = email("Re: Anfrage Bauvorhaben",
                "max.mustermann@firma.example", EmailDirection.OUT, false, EmailZuordnungTyp.PROJEKT);

        given(emailRepository.findProjectEmails())
                .willReturn(List.of(eingehendUngelesen, selbstGesendet));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, null);

        // Genau eine Projekt-Email-Kategorie, Counter = 1 (OUT wurde rausgefiltert).
        assertThat(summary.categories())
                .filteredOn(c -> "EMAILS_PROJECTS".equals(c.type()))
                .singleElement()
                .satisfies(c -> assertThat(c.count()).isEqualTo(1));

        // Im RecentItem-Stream ist nur die IN-Mail; das Subject der OUT-Mail
        // taucht garantiert nicht auf.
        assertThat(summary.recentItems())
                .extracting(BenachrichtigungEintragDto::title)
                .doesNotContain("Re: Anfrage Bauvorhaben");
    }

    @Test
    @DisplayName("Spam und Newsletter klingeln nie – auch nicht bei ungelesenen Mails")
    void spamUndNewsletterKlingelnNie() {
        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, null);

        assertThat(summary.categories()).noneMatch(c -> "EMAILS_SPAM".equals(c.type())
                || "EMAILS_NEWSLETTER".equals(c.type()));
    }

    @Test
    @DisplayName("Annahme vor 20 Tagen erscheint im Notification-Center (30-Tage-Fenster, vorher 7)")
    void freigabeAlterAls7TageNochSichtbar() {
        DokumentFreigabe freigabe = new DokumentFreigabe();
        freigabe.setStatus(FreigabeStatus.ACCEPTED);
        freigabe.setAkzeptiertAm(LocalDateTime.now().minusDays(20));
        freigabe.setKundeName("Max Mustermann");
        freigabe.setDokumentNummer("AB-2026-0042");
        freigabe.setDokumentArt("Auftragsbestätigung");

        given(dokumentFreigabeRepository.findKuerzlichAkzeptiert(any(LocalDateTime.class)))
                .willReturn(List.of(freigabe));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, null);

        assertThat(summary.categories())
                .filteredOn(c -> "FREIGABEN_ANGENOMMEN".equals(c.type()))
                .singleElement()
                .satisfies(c -> assertThat(c.count()).isEqualTo(1));

        assertThat(summary.recentItems())
                .filteredOn(i -> "FREIGABE_ANGENOMMEN".equals(i.type()))
                .singleElement()
                .satisfies(i -> {
                    assertThat(i.title()).contains("AB-2026-0042");
                    assertThat(i.subtitle()).contains("Max Mustermann");
                });
    }

    @Test
    @DisplayName("Glocke nennt bei einer Annahme, ob sofort begonnen werden darf")
    void freigabeNenntArbeitsbeginn() {
        DokumentFreigabe wartet = new DokumentFreigabe();
        wartet.setId(1L);
        wartet.setStatus(FreigabeStatus.ACCEPTED);
        wartet.setAkzeptiertAm(LocalDateTime.of(2026, 10, 30, 12, 26));
        wartet.setKundeName("Max Mustermann");
        wartet.setDokumentArt("Angebot");
        wartet.setDokumentNummer("AG-2026-0021");
        wartet.setVorzeitigerBeginn(false);
        DokumentFreigabe sofort = new DokumentFreigabe();
        sofort.setId(2L);
        sofort.setStatus(FreigabeStatus.ACCEPTED);
        sofort.setAkzeptiertAm(LocalDateTime.of(2026, 10, 30, 12, 0));
        sofort.setKundeName("Erika Musterfrau");
        sofort.setDokumentArt("Angebot");
        sofort.setDokumentNummer("AG-2026-0022");
        sofort.setVorzeitigerBeginn(true);
        DokumentFreigabe alt = new DokumentFreigabe();
        alt.setId(3L);
        alt.setStatus(FreigabeStatus.ACCEPTED);
        alt.setAkzeptiertAm(LocalDateTime.of(2026, 10, 30, 11, 0));
        alt.setKundeName("Moritz Muster");
        alt.setDokumentArt("Angebot");
        alt.setDokumentNummer("AG-2026-0023");

        given(dokumentFreigabeRepository.findKuerzlichAkzeptiert(any(LocalDateTime.class)))
                .willReturn(List.of(wartet, sofort, alt));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, null);

        assertThat(summary.recentItems())
                .filteredOn(i -> "FREIGABE_ANGENOMMEN".equals(i.type()))
                .extracting(i -> i.subtitle())
                .containsExactlyInAnyOrder(
                        "Von: Max Mustermann · Erst nach Ablauf der Widerrufsfrist beginnen (bis 13.11.2026).",
                        "Von: Erika Musterfrau · Sofort beginnen erlaubt.",
                        "Von: Moritz Muster");
    }

    @Test
    @DisplayName("Automatisch beendete Zeitbuchung erscheint als Prüffall in der Glocke")
    void automatischBeendeteZeitbuchungErscheintInDerGlocke() {
        // REGRESSION 29.07.2026: Der Auto-Stop schrieb geschätzte 20:00-Endezeiten in
        // die Zeitkonten, ohne dass das irgendwo sichtbar war. Die erfundenen Stunden
        // fielen erst am nächsten Morgen zufällig auf.
        Mitarbeiter mitarbeiter = new Mitarbeiter();
        mitarbeiter.setId(4711L);
        mitarbeiter.setVorname("Max");
        mitarbeiter.setNachname("Mustermann");

        Zeitbuchung buchung = new Zeitbuchung();
        buchung.setId(1903L);
        buchung.setMitarbeiter(mitarbeiter);
        buchung.setStartZeit(LocalDateTime.now().minusDays(1).withHour(16).withMinute(48));
        buchung.setEndeZeit(LocalDateTime.now().minusDays(1).withHour(20).withMinute(0));
        buchung.setAutomatischBeendet(true);

        given(zeitbuchungRepository
                .findByAutomatischBeendetTrueAndStartZeitAfterOrderByStartZeitDesc(any(LocalDateTime.class)))
                .willReturn(List.of(buchung));
        echteZeitenQuellen();

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, null);

        assertThat(summary.categories())
                .filteredOn(c -> "ZEITEN_AUTO_BEENDET".equals(c.type()))
                .singleElement()
                .satisfies(c -> {
                    assertThat(c.count()).isEqualTo(1);
                    // Handwerker-Sprache: kein "Auto-Stop", kein "Buchungszeitfenster"
                    assertThat(c.label()).isEqualTo("Zeiten ohne Feierabend");
                    assertThat(c.link()).isEqualTo("/zeitbuchungen");
                });

        assertThat(summary.recentItems())
                .filteredOn(i -> "ZEIT_AUTO_BEENDET".equals(i.type()))
                .singleElement()
                .satisfies(i -> {
                    assertThat(i.title()).contains("Max Mustermann");
                    assertThat(i.subtitle()).contains("Kein Feierabend gestempelt");
                    assertThat(i.subtitle()).contains("20:00");
                    java.time.LocalDate tag = buchung.getStartZeit().toLocalDate();
                    assertThat(i.link()).isEqualTo("/zeitbuchungen?mitarbeiterId=4711&jahr=" + tag.getYear()
                            + "&monat=" + tag.getMonthValue() + "&tag=" + tag + "&anlass=ohne-feierabend&markiert=1903");
                });
    }

    @Test
    @DisplayName("Ohne offene Prüffälle taucht die Zeiterfassungs-Kategorie gar nicht auf")
    void keineKategorieOhneAutomatischBeendeteBuchungen() {
        given(zeitbuchungRepository
                .findByAutomatischBeendetTrueAndStartZeitAfterOrderByStartZeitDesc(any(LocalDateTime.class)))
                .willReturn(List.of());
        echteZeitenQuellen();

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, null);

        assertThat(summary.categories())
                .noneMatch(c -> "ZEITEN_AUTO_BEENDET".equals(c.type()));
    }

    /** Die Zeiterfassungs-Quellen liegen in {@link ZeitenBenachrichtigungen}; hier echt, mit den Mocks oben. */
    private void echteZeitenQuellen() {
        ZeitenBenachrichtigungen echt = new ZeitenBenachrichtigungen(zeitbuchungRepository, ueberschneidungService);
        given(zeitenBenachrichtigungen.automatischBeendet()).willAnswer(inv -> echt.automatischBeendet());
    }

    @Test
    @DisplayName("Glocke: Mails aus nicht sichtbaren Postfächern fehlen, fehlende Angaben werden ersetzt")
    void glockeFiltertVerborgeneMailsUndErsetztLeereFelder() {
        Email sichtbar = email("leer", "leer", EmailDirection.IN, false, EmailZuordnungTyp.KEINE);
        sichtbar.setSubject(null);
        sichtbar.setFromAddress(null);
        sichtbar.setId(10L);
        sichtbar.setSentAt(null);
        Email verborgen = email("Persönlich an Max", "kunde@example.org", EmailDirection.IN, false, EmailZuordnungTyp.KEINE);
        verborgen.setId(20L);
        Email gelesen = email("Gelesen", "kunde@example.org", EmailDirection.IN, true, EmailZuordnungTyp.KEINE);
        gelesen.setId(30L);
        Email nichtZugeordnet = email("Bekannter Kunde", "kunde@example.org", EmailDirection.IN, false, EmailZuordnungTyp.KEINE);
        nichtZugeordnet.setId(40L);
        given(emailRepository.findUnassigned()).willReturn(List.of(nichtZugeordnet));
        given(emailRepository.findInboxFiltered()).willReturn(List.of(sichtbar, verborgen, gelesen, nichtZugeordnet));
        given(postfachSichtbarkeitService.verborgeneEmailIds(any())).willReturn(java.util.Set.of(20L));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, null);

        assertThat(summary.categories()).filteredOn(c -> "EMAILS".equals(c.type())).singleElement()
                .satisfies(c -> assertThat(c.count()).isEqualTo(1));
        assertThat(summary.recentItems()).filteredOn(i -> i.link().startsWith("/emails/inbox/")).singleElement()
                .satisfies(i -> {
                    assertThat(i.title()).isEqualTo("Kein Betreff");
                    assertThat(i.subtitle()).isEqualTo("Von: Unbekannt");
                });
    }

    @Test
    @DisplayName("Ohne Anmeldung wird nichts gefiltert – der Erledigt-Speicher bekommt keinen Benutzer")
    void ohneAnmeldungKeinBenutzer() {
        service.zusammenfassung(null, null);
        org.mockito.Mockito.verify(erledigtService).erledigteSchluessel(null);
    }

    @Test
    @DisplayName("Monatsabschluss: erledigter Monat zählt nicht, Link zeigt auf den nächsten offenen")
    void monatsabschlussErledigterMonat() {
        maxAngemeldet();
        given(monatsabschlussBerechtigungService.darfMonatAbschliessen(MAX)).willReturn(true);
        var august = org.mockito.Mockito.mock(org.example.kalkulationsprogramm.repository.MonatsSaldoRepository.OffenerMonat.class);
        given(august.getJahr()).willReturn(2026); given(august.getMonat()).willReturn(8); given(august.getAnzahl()).willReturn(3);
        var september = org.mockito.Mockito.mock(org.example.kalkulationsprogramm.repository.MonatsSaldoRepository.OffenerMonat.class);
        given(september.getJahr()).willReturn(2026); given(september.getMonat()).willReturn(9); given(september.getAnzahl()).willReturn(2);
        given(monatsSaldoRepository.findOffeneAbschlussMonate(any(), any())).willReturn(List.of(august, september));
        given(erledigtService.erledigteSchluessel(7L)).willReturn(java.util.Set.of("MONATSABSCHLUSS:2026-08"));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, MAX);

        assertThat(summary.categories()).filteredOn(c -> "MONATSABSCHLUSS".equals(c.type())).singleElement()
                .satisfies(c -> {
                    assertThat(c.count()).isEqualTo(1);
                    assertThat(c.link()).isEqualTo("/monatsabschluss?jahr=2026&monat=9");
                });
        assertThat(summary.recentItems()).filteredOn(i -> "MONATSABSCHLUSS".equals(i.type()))
                .extracting(BenachrichtigungEintragDto::id).containsExactly("MONATSABSCHLUSS:2026-09");
    }

    @Test
    @DisplayName("Ein kaputter Eintrag blockiert die Glocke nicht – die Kategorie bleibt mit Zähler")
    void kaputterEintragBlockiertNicht() {
        org.example.kalkulationsprogramm.domain.Urlaubsantrag ohneTage = antrag(5);
        ohneTage.setVonDatum(null);
        given(urlaubsantragRepository.findByStatus(org.mockito.ArgumentMatchers.eq(org.example.kalkulationsprogramm.domain.Urlaubsantrag.Status.OFFEN), any()))
                .willReturn(new org.springframework.data.domain.PageImpl<>(List.of(ohneTage)));

        BenachrichtigungZusammenfassungDto summary = service.zusammenfassung(null, MAX);

        assertThat(summary.categories()).filteredOn(c -> "URLAUBSANTRAEGE".equals(c.type())).singleElement()
                .satisfies(c -> assertThat(c.count()).isEqualTo(1));
        assertThat(summary.recentItems()).noneMatch(i -> "URLAUBSANTRAG".equals(i.type()));
    }

    @Test
    @DisplayName("Sicherung & Update: Admins sehen gescheiterte Läufe – ohne Link, mit vollem Text")
    void betriebsmeldungenFuerAdmins() {
        var admin = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated(
                "admin", null, List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN")));
        var zeit = LocalDateTime.of(2026, 10, 11, 2, 0, 17);
        given(betriebsstatusService.darfSehen(admin)).willReturn(true);
        given(betriebsstatusService.sicherung()).willReturn(java.util.Optional.of(new BetriebsstatusService.Meldung(
                "SICHERUNG:20261011-020017", "Sicherung nur teilweise", "Externe Festplatte nicht gefunden.\nZeile 2", zeit)));
        given(betriebsstatusService.nachtupdate()).willReturn(java.util.Optional.of(new BetriebsstatusService.Meldung(
                "UPDATE:20261011-030119", "Update fehlgeschlagen", "Alte Version läuft wieder.", zeit.plusHours(1))));

        var summary = service.zusammenfassung(null, admin);

        assertThat(summary.categories()).filteredOn(c -> c.type().equals("SICHERUNG")).singleElement()
                .satisfies(c -> {
                    assertThat(c.count()).isEqualTo(1);
                    assertThat(c.link()).isEmpty();
                    assertThat(c.icon()).isEqualTo("HardDrive");
                });
        assertThat(summary.categories()).anyMatch(c -> c.type().equals("UPDATE"));
        assertThat(summary.recentItems()).filteredOn(i -> i.type().equals("SICHERUNG")).singleElement()
                .satisfies(i -> {
                    assertThat(i.id()).isEqualTo("SICHERUNG:20261011-020017");
                    assertThat(i.subtitle()).isEqualTo("Externe Festplatte nicht gefunden.\nZeile 2");
                    assertThat(i.timestamp()).isEqualTo("2026-10-11T02:00:17");
                    assertThat(i.link()).isEmpty();
                });
    }

    @Test
    @DisplayName("Sicherung & Update: ohne Admin-Recht weder Zähler noch Text")
    void betriebsmeldungenNichtFuerMitarbeiter() {
        var auth = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("session", null, List.of());
        given(betriebsstatusService.darfSehen(auth)).willReturn(false);

        var summary = service.zusammenfassung(null, auth);

        assertThat(summary.categories()).noneMatch(c -> c.type().equals("SICHERUNG") || c.type().equals("UPDATE"));
        org.mockito.Mockito.verify(betriebsstatusService, org.mockito.Mockito.never()).sicherung();
        org.mockito.Mockito.verify(betriebsstatusService, org.mockito.Mockito.never()).nachtupdate();
    }

    @Test
    @DisplayName("Seite (alle=true): alle Einträge je Kategorie statt nur der jüngsten drei")
    void seiteBekommtAlleEintraege() {
        var auth = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("session", null, List.of());
        List<org.example.kalkulationsprogramm.domain.KalenderEintrag> termine = new java.util.ArrayList<>();
        for (long i = 1; i <= 8; i++) {
            termine.add(termin(i, "Termin " + i));
        }
        given(kalenderEintragRepository.findByDatumBetween(any(), any())).willReturn(termine);

        var glocke = service.zusammenfassung(null, auth);
        var seite = service.zusammenfassung(null, auth, true);

        assertThat(glocke.recentItems()).filteredOn(i -> i.type().equals("TERMIN")).hasSize(3);
        assertThat(seite.recentItems()).filteredOn(i -> i.type().equals("TERMIN")).hasSize(8);
        assertThat(seite.categories()).filteredOn(c -> c.type().equals("TERMINE")).singleElement()
                .satisfies(c -> assertThat(c.count()).isEqualTo(8));
    }

    @Test
    @DisplayName("Seite (alle=true): höchstens 100 Einträge je Kategorie, Zähler nennt trotzdem alle")
    void seiteBegrenztJeKategorie() {
        var auth = org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("session", null, List.of());
        List<org.example.kalkulationsprogramm.domain.KalenderEintrag> termine = new java.util.ArrayList<>();
        for (long i = 1; i <= 130; i++) {
            termine.add(termin(i, "Termin " + i));
        }
        given(kalenderEintragRepository.findByDatumBetween(any(), any())).willReturn(termine);

        var seite = service.zusammenfassung(null, auth, true);

        assertThat(seite.recentItems()).filteredOn(i -> i.type().equals("TERMIN"))
                .hasSize(BenachrichtigungService.SEITE_EINTRAEGE_JE_KATEGORIE);
        assertThat(seite.categories()).filteredOn(c -> c.type().equals("TERMINE")).singleElement()
                .satisfies(c -> assertThat(c.count()).isEqualTo(130));
        assertThat(service.zusammenfassung(null, auth).recentItems()).hasSizeLessThanOrEqualTo(60);
    }

    @Test
    void telefonSchluesselAusDemLink() {
        var anruf = new org.example.kalkulationsprogramm.service.telefon.TelefonBenachrichtigungService.Eintrag(
                "VERPASSTER_ANRUF", "0931 1234567", "Verpasst", LocalDateTime.now(), "/telefon/anrufe?anruf=7");
        var ohneId = new org.example.kalkulationsprogramm.service.telefon.TelefonBenachrichtigungService.Eintrag(
                "SPRACHNACHRICHT", "Max Mustermann", "AB", LocalDateTime.now(), "/telefon/anrufbeantworter");
        assertThat(BenachrichtigungService.telefonSchluessel(anruf)).isEqualTo("VERPASSTER_ANRUF:7");
        assertThat(BenachrichtigungService.telefonSchluessel(ohneId)).matches("SPRACHNACHRICHT:[0-9a-f]+");
    }
}
