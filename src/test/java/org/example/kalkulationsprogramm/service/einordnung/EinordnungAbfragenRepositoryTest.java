package org.example.kalkulationsprogramm.service.einordnung;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;

import org.example.kalkulationsprogramm.domain.Email;
import org.example.kalkulationsprogramm.domain.EmailDirection;
import org.example.kalkulationsprogramm.domain.SteuerberaterKontakt;
import org.example.kalkulationsprogramm.repository.EmailRepository;
import org.example.kalkulationsprogramm.repository.SpamUrteilRepository;
import org.example.kalkulationsprogramm.service.einordnung.SpamUrteil.SpamUrteilArt;
import org.example.kalkulationsprogramm.service.einordnung.SpamUrteil.UrteilQuelle;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;

import jakarta.persistence.EntityManager;

/**
 * Abfragen der Einordnungs-Nachläufe und des Spam-Urteils (H2, Schema aus den Entities).
 * Nur Dummy-Daten.
 */
@DataJpaTest
class EinordnungAbfragenRepositoryTest {

    private static final LocalDateTime ALT = LocalDateTime.of(2026, 9, 1, 8, 0);
    private static final LocalDateTime CUTOFF = LocalDateTime.of(2026, 10, 13, 3, 10);

    @Autowired private EmailRepository emailRepository;
    @Autowired private SpamUrteilRepository spamUrteilRepository;
    @Autowired private EntityManager entityManager;

    private Email eingang(String messageId, EinordnungKategorie kategorie) {
        Email e = new Email();
        e.setMessageId(messageId);
        e.setFromAddress("max.mustermann@example.com");
        e.setDirection(EmailDirection.IN);
        e.setSentAt(ALT);
        if (kategorie != null) {
            EinordnungTestHilfe.setzeKategorie(e, kategorie);
        }
        return emailRepository.save(e);
    }

    @Test
    void automatischerSpamEinerAdresseOhneGrossKleinschreibungUndAbDerId() {
        Email spam1 = eingang("<spam1@example.org>", EinordnungKategorie.SPAM);
        Email vonHand = eingang("<hand@example.org>", null);
        EinordnungTestHilfe.setzeKategorie(vonHand, EinordnungKategorie.SPAM, EinordnungQuelle.HAND);
        eingang("<news@example.org>", EinordnungKategorie.NEWSLETTER);
        Email anderer = eingang("<anderer@example.org>", EinordnungKategorie.SPAM);
        anderer.setFromAddress("erika.musterfrau@example.com");
        Email spam2 = eingang("<spam2@example.org>", EinordnungKategorie.SPAM);
        spam2.setFromAddress("Max.Mustermann@Example.com");
        entityManager.flush();

        assertThat(emailRepository.findIdsAutomatischerSpamVon("max.mustermann@example.com", 0L,
                PageRequest.of(0, 10))).containsExactly(spam1.getId(), spam2.getId());
        assertThat(emailRepository.findIdsAutomatischerSpamVon("max.mustermann@example.com", spam1.getId(),
                PageRequest.of(0, 10))).containsExactly(spam2.getId());
        assertThat(emailRepository.findIdsAutomatischerSpamVon("max.mustermann@example.com", 0L,
                PageRequest.of(0, 1))).containsExactly(spam1.getId());
    }

    @Test
    void nachlaufLaedtMitZeilensperre() {
        Email offen = eingang("<sperre@example.org>", null);
        entityManager.flush();
        entityManager.clear();

        assertThat(emailRepository.findByIdZumEinordnen(offen.getId())).get()
                .extracting(Email::getMessageId).isEqualTo("<sperre@example.org>");
    }

    @Test
    void kontaktschutzLaedtDieSeiteGesperrtNachIdSortiert() {
        Email b = eingang("<seite-b@example.org>", EinordnungKategorie.SPAM);
        Email a = eingang("<seite-a@example.org>", EinordnungKategorie.SPAM);
        entityManager.flush();
        entityManager.clear();

        assertThat(emailRepository.findAllByIdZumEinordnen(java.util.List.of(a.getId(), b.getId())))
                .extracting(Email::getId).containsExactly(b.getId(), a.getId());
    }

    @Test
    void ohneEinordnungNurMailsOhneKategorieAbDerId() {
        Email offen1 = eingang("<offen1@example.org>", null);
        eingang("<fertig@example.org>", EinordnungKategorie.POSTEINGANG);
        Email offen2 = eingang("<offen2@example.org>", null);
        entityManager.flush();

        assertThat(emailRepository.findIdsOhneEinordnung(0L, PageRequest.of(0, 10)))
                .containsExactly(offen1.getId(), offen2.getId());
        assertThat(emailRepository.findIdsOhneEinordnung(offen1.getId(), PageRequest.of(0, 10)))
                .containsExactly(offen2.getId());
        assertThat(emailRepository.findIdsOhneEinordnung(0L, PageRequest.of(0, 1)))
                .containsExactly(offen1.getId());
    }

    @Test
    void stillesUrteilNurFuerUnauffaelligeAltePosteingangsMails() {
        Email kandidat = eingang("<kandidat@example.org>", EinordnungKategorie.POSTEINGANG);
        Email neu = eingang("<neu@example.org>", EinordnungKategorie.POSTEINGANG);
        neu.setSentAt(CUTOFF.plusDays(1));
        eingang("<spam@example.org>", EinordnungKategorie.SPAM);
        eingang("<newsletter@example.org>", EinordnungKategorie.NEWSLETTER);
        Email geloescht = eingang("<geloescht@example.org>", EinordnungKategorie.POSTEINGANG);
        geloescht.setDeletedAt(ALT.plusDays(1));
        Email mitUrteil = eingang("<urteil@example.org>", EinordnungKategorie.POSTEINGANG);
        spamUrteilRepository.save(new SpamUrteil(mitUrteil, SpamUrteilArt.SPAM, UrteilQuelle.HAND, ALT));
        Email ausgang = eingang("<ausgang@example.org>", EinordnungKategorie.POSTEINGANG);
        ausgang.setDirection(EmailDirection.OUT);
        SteuerberaterKontakt kanzlei = new SteuerberaterKontakt();
        kanzlei.setName("Mustermann Steuerberatung");
        kanzlei.setEmail("kanzlei@example.com");
        entityManager.persist(kanzlei);
        Email zugeordnet = eingang("<lohn@example.org>", EinordnungKategorie.POSTEINGANG);
        zugeordnet.assignToSteuerberater(kanzlei);
        entityManager.flush();

        assertThat(emailRepository.findIdsPosteingangOhneUrteilVor(CUTOFF, 0L, PageRequest.of(0, 10)))
                .containsExactly(kandidat.getId());
        assertThat(emailRepository.findIdsPosteingangOhneUrteilVor(CUTOFF, kandidat.getId(), PageRequest.of(0, 10)))
                .isEmpty();
    }

    @Test
    void einUrteilJeMailUndAuffindbarUeberDieMail() {
        Email mail = eingang("<urteil@example.org>", EinordnungKategorie.SPAM);
        spamUrteilRepository.save(new SpamUrteil(mail, SpamUrteilArt.SPAM, UrteilQuelle.HAND, ALT));
        entityManager.flush();
        entityManager.clear();

        SpamUrteil gelesen = spamUrteilRepository.findByEmailId(mail.getId()).orElseThrow();
        assertThat(gelesen.getUrteil()).isEqualTo(SpamUrteilArt.SPAM);
        assertThat(gelesen.getQuelle()).isEqualTo(UrteilQuelle.HAND);
        assertThat(emailRepository.findById(mail.getId()).orElseThrow().isSpam()).isTrue();
    }

    @Test
    void stillesUrteilWirdGenauEinmalEingefuegtUndUeberschreibtKeinUrteilVonHand() {
        Email ohneUrteil = eingang("<still@example.org>", EinordnungKategorie.POSTEINGANG);
        Email vonHand = eingang("<hand@example.org>", EinordnungKategorie.SPAM);
        spamUrteilRepository.save(new SpamUrteil(vonHand, SpamUrteilArt.SPAM, UrteilQuelle.HAND, ALT));
        entityManager.flush();

        assertThat(spamUrteilRepository.urteileStillFallsOhneUrteil(ohneUrteil.getId(), CUTOFF)).isEqualTo(1);
        assertThat(spamUrteilRepository.urteileStillFallsOhneUrteil(ohneUrteil.getId(), CUTOFF))
                .as("zweiter Aufruf fügt nichts ein und wirft nicht").isZero();
        assertThat(spamUrteilRepository.urteileStillFallsOhneUrteil(vonHand.getId(), CUTOFF)).isZero();
        entityManager.clear();

        SpamUrteil still = spamUrteilRepository.findByEmailId(ohneUrteil.getId()).orElseThrow();
        assertThat(still.getUrteil()).isEqualTo(SpamUrteilArt.KEIN_SPAM);
        assertThat(still.getQuelle()).isEqualTo(UrteilQuelle.STILL);
        assertThat(still.getErstelltAm()).isEqualTo(CUTOFF);
        assertThat(spamUrteilRepository.findByEmailId(vonHand.getId()).orElseThrow().getQuelle())
                .isEqualTo(UrteilQuelle.HAND);
    }
}
