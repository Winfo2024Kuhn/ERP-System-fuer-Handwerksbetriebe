package org.example.kalkulationsprogramm.service.lieferantansprechpartner;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailAttachment;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.EmailZuordnungTyp;
import org.example.kalkulationsprogramm.domain.LieferantAnsprechpartner;
import org.example.kalkulationsprogramm.domain.Lieferanten;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.KiTagesverbrauchRepository;
import org.example.kalkulationsprogramm.repository.LieferantAnsprechpartnerRepository;
import org.example.kalkulationsprogramm.repository.LieferantenRepository;
import org.example.kalkulationsprogramm.service.EigeneMailDomains;
import org.example.kalkulationsprogramm.service.EmailAttachmentProcessingService;
import org.example.kalkulationsprogramm.service.LieferantEmailResolver;
import org.example.kalkulationsprogramm.service.LieferantMailRueckwirkung;
import org.example.kalkulationsprogramm.service.SystemSettingsService;
import org.example.kalkulationsprogramm.service.lieferantansprechpartner.AnsprechpartnerMailNachlauf.Ergebnis;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;

import jakarta.persistence.EntityManager;

/**
 * Der einmalige Nachlauf gegen eine echte (H2-)Datenbank mit der echten Mail-Zuordnung und dem echten
 * KI-Tageszähler. Die Anhang-Verarbeitung (KI) ist ein Mock. Alle Firmen und Personen sind Dummy-Daten.
 */
@DataJpaTest
@Import({ LieferantEmailResolver.class, EigeneMailDomains.class })
class AnsprechpartnerMailNachlaufIntegrationTest {

    @Autowired private LieferantenRepository lieferanten;
    @Autowired private LieferantAnsprechpartnerRepository ansprechpartner;
    @Autowired private EmailRepository emails;
    @Autowired private KiTagesverbrauchRepository verbrauch;
    @Autowired private LieferantEmailResolver resolver;
    @Autowired private EntityManager em;

    private final EmailAttachmentProcessingService anhaenge = mock(EmailAttachmentProcessingService.class);
    private final SystemSettingsService einstellungen = mock(SystemSettingsService.class);
    /** system_setting im Speicher: get/save wie die echte Tabelle. */
    private final Map<String, String> gespeichert = new HashMap<>();
    private AnsprechpartnerMailNachlauf nachlauf;
    private int naechsteId;

    @BeforeEach
    void setUp() {
        when(einstellungen.get(anyString(), any()))
                .thenAnswer(a -> gespeichert.getOrDefault(a.getArgument(0), a.getArgument(1)));
        doAnswer(a -> gespeichert.put(a.getArgument(0), a.getArgument(1)))
                .when(einstellungen).save(anyString(), anyString(), anyString());
        nachlauf = nachlaufMit(verbrauch);
    }

    private AnsprechpartnerMailNachlauf nachlaufMit(KiTagesverbrauchRepository zaehler) {
        return new AnsprechpartnerMailNachlauf(resolver, ansprechpartner, lieferanten,
                new LieferantMailRueckwirkung(emails, anhaenge, resolver), einstellungen, zaehler,
                Clock.systemDefaultZone());
    }

    @Test
    @DisplayName("Bestehender Ansprechpartner mit zweiter Domain: alte Rechnungs-Mail wird zugeordnet und eingelesen")
    void ordnetAlteMailZuUndLiestAnhangEin() {
        Lieferanten musterstahl = lieferant("Musterstahl GmbH", "info@musterstahl.example");
        ansprechpartnerMit(musterstahl, "max@musterstahl-handel.example", "Innendienst");
        Email rechnung = eingang("buchhaltung@musterstahl-handel.example", "Rechnung 4711");
        rechnung.addAttachment(pdf("Rechnung-4711.pdf"));
        emails.save(rechnung);

        assertThat(lauf()).isEqualTo(Ergebnis.ERLEDIGT);

        Email geladen = emails.findById(rechnung.getId()).orElseThrow();
        assertThat(geladen.getZuordnungTyp()).isEqualTo(EmailZuordnungTyp.LIEFERANT);
        assertThat(geladen.getLieferant().getId()).isEqualTo(musterstahl.getId());
        verify(anhaenge, atLeastOnce()).processLieferantAttachments(argThat(m -> m.getId().equals(rechnung.getId())));
    }

    @Test
    @DisplayName("Handelsvertreter: nur Mails seiner genauen Adresse, nicht die seiner Kollegen")
    void vertreterNurGenaueAdresse() {
        Lieferanten musterstahl = lieferant("Musterstahl GmbH", "info@musterstahl.example");
        ansprechpartnerMit(musterstahl, "max@vertretung-muster.example", "Vertreter");
        Email vonMax = emails.save(eingang("max@vertretung-muster.example", "Preisliste"));
        Email vonKollegin = emails.save(eingang("erika@vertretung-muster.example", "Angebot anderer Hersteller"));

        assertThat(lauf()).isEqualTo(Ergebnis.ERLEDIGT);

        assertThat(emails.findById(vonMax.getId()).orElseThrow().getZuordnungTyp())
                .isEqualTo(EmailZuordnungTyp.LIEFERANT);
        assertThat(emails.findById(vonKollegin.getId()).orElseThrow().getZuordnungTyp())
                .isEqualTo(EmailZuordnungTyp.KEINE);
        verify(anhaenge, never()).processLieferantAttachments(argThat(m -> m.getId().equals(vonKollegin.getId())));
    }

    @Test
    @DisplayName("Anhang scheitert immer (Datei fehlt): Nachlauf wird trotzdem fertig und zieht dafür nicht erneut Budget ab")
    void scheiternderAnhangBlockiertNicht() {
        Lieferanten musterstahl = lieferant("Musterstahl GmbH", "info@musterstahl.example");
        ansprechpartnerMit(musterstahl, "max@musterstahl-handel.example", "Innendienst");
        Email kaputt = eingang("buchhaltung@musterstahl-handel.example", "Rechnung 4711");
        kaputt.addAttachment(pdf("Rechnung-4711.pdf"));
        emails.save(kaputt);
        Email heil = eingang("buchhaltung@musterstahl-handel.example", "Rechnung 4712");
        heil.addAttachment(pdf("Rechnung-4712.pdf"));
        emails.save(heil);
        doThrow(new IllegalStateException("Datei fehlt")).when(anhaenge)
                .processLieferantAttachments(argThat(m -> m.getId().equals(kaputt.getId())));
        KiTagesverbrauchRepository knapp = mock(KiTagesverbrauchRepository.class);
        when(knapp.reserviere(eq(AnsprechpartnerMailNachlauf.ZAEHLER), any(), anyInt()))
                .thenReturn(true, false, true);
        nachlauf = nachlaufMit(knapp);

        assertThat(lauf()).isEqualTo(Ergebnis.TAGESGRENZE); // kaputte Mail versucht, dann Grenze
        assertThat(lauf()).isEqualTo(Ergebnis.ERLEDIGT); // kaputte Mail ohne Budget übersprungen
        assertThat(lauf()).isEqualTo(Ergebnis.SCHON_ERLEDIGT);

        verify(anhaenge, times(1)).processLieferantAttachments(argThat(m -> m.getId().equals(kaputt.getId())));
        verify(anhaenge, times(1)).processLieferantAttachments(argThat(m -> m.getId().equals(heil.getId())));
        verify(knapp, times(3)).reserviere(eq(AnsprechpartnerMailNachlauf.ZAEHLER), any(), anyInt());
        assertThat(emails.findById(kaputt.getId()).orElseThrow().getZuordnungTyp())
                .isEqualTo(EmailZuordnungTyp.LIEFERANT);
    }

    private Ergebnis lauf() {
        em.flush();
        Ergebnis ergebnis = nachlauf.nachholenFallsNoetig();
        em.flush();
        em.clear();
        return ergebnis;
    }

    private Lieferanten lieferant(String name, String adresse) {
        Lieferanten l = new Lieferanten();
        l.setLieferantenname(name);
        l.setIstAktiv(true);
        l.setKundenEmails(new ArrayList<>(List.of(adresse)));
        return lieferanten.save(l);
    }

    private void ansprechpartnerMit(Lieferanten lieferant, String adresse, String aufgabe) {
        LieferantAnsprechpartner a = new LieferantAnsprechpartner();
        a.setLieferant(lieferant);
        a.setVorname("Max");
        a.setNachname("Mustermann");
        a.setAufgabe(aufgabe);
        a.setEmail(adresse);
        ansprechpartner.save(a);
    }

    private Email eingang(String von, String betreff) {
        Email email = new Email();
        email.setMessageId("<nachlauf-" + (++naechsteId) + "@example.com>");
        email.setDirection(EmailDirection.IN);
        email.setFromAddress(von);
        email.extractSenderDomain();
        email.setRecipient("info@musterbetrieb.example");
        email.setSubject(betreff);
        email.setSentAt(LocalDateTime.of(2026, 9, 1, 8, 0).plusHours(naechsteId));
        return email;
    }

    private static EmailAttachment pdf(String name) {
        EmailAttachment a = new EmailAttachment();
        a.setOriginalFilename(name);
        a.setMimeType("application/pdf");
        a.setAiProcessed(false);
        return a;
    }
}
