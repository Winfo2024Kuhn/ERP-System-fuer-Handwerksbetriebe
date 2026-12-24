package org.example.kalkulationsprogramm.service.stornoneuauflage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokument;
import org.example.kalkulationsprogramm.domain.AusgangsGeschaeftsDokumentTyp;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentErstellenDto;
import org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentResponseDto;
import org.example.kalkulationsprogramm.repository.AusgangsGeschaeftsDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.AusgangsGeschaeftsDokumentService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

/**
 * Storno → neue Rechnung gegen eine echte Datenbank, ohne umschließende Test-Transaktion (wie im
 * Betrieb). Ruft die Services in derselben Reihenfolge wie die Controller.
 */
// Eigene In-Memory-Datenbank: Die geteilte "testdb" wird per create-drop von jedem Spring-Kontext beim
// Schließen geleert. Räumt der Kontext-Cache einen anderen Kontext ab, fehlten sonst hier die Tabellen.
@SpringBootTest(properties = { "spring.jpa.hibernate.ddl-auto=create-drop", "file.mail-attachment-dir=attachments",
        "file.upload-dir=target/test-storno-neuauflage-uploads",
        "spring.datasource.url=jdbc:h2:mem:storno-neuauflage-it;DB_CLOSE_DELAY=-1" })
class StornoNeuauflageIntegrationTest {

    private static final String POSITIONEN = "{\"blocks\":["
            + "{\"id\":\"vor\",\"type\":\"TEXT\",\"textbausteinRolle\":\"VOR\",\"content\":\"Sehr geehrter Herr Mustermann\"},"
            + "{\"id\":\"a\",\"type\":\"SERVICE\",\"pos\":\"1\",\"title\":\"Geländer Edelstahl\",\"quantity\":2,\"unit\":\"Stk\",\"price\":500}]}";

    @Autowired AusgangsGeschaeftsDokumentService dokumentService;
    @Autowired AusgangsGeschaeftsDokumentRepository dokumentRepository;
    @Autowired ProjektRepository projektRepository;
    @Autowired StornoNeuauflageService neuauflage;
    @Autowired org.springframework.transaction.support.TransactionTemplate transaktion;

    /** Lesen wie im Betrieb (dort hält Open-Session-in-View die Sitzung für Projekt/Kunde offen). */
    private AusgangsGeschaeftsDokumentResponseDto lies(Long id) {
        return transaktion.execute(status -> dokumentService.findById(id));
    }

    private Projekt projekt() {
        Projekt p = new Projekt();
        p.setBauvorhaben("Geländer Max Mustermann");
        p.setAuftragsnummer("P-" + UUID.randomUUID().toString().substring(0, 8));
        p.setAnlegedatum(LocalDate.of(2026, 11, 2));
        p.setBruttoPreis(BigDecimal.ZERO);
        return projektRepository.save(p);
    }

    private AusgangsGeschaeftsDokument anlegen(AusgangsGeschaeftsDokumentTyp typ, Long projektId, Long vorgaengerId,
            BigDecimal netto, String positionen) {
        AusgangsGeschaeftsDokumentErstellenDto dto = new AusgangsGeschaeftsDokumentErstellenDto();
        dto.setTyp(typ);
        dto.setProjektId(projektId);
        dto.setVorgaengerId(vorgaengerId);
        dto.setBetreff("Geländer Max Mustermann");
        dto.setBetragNetto(netto);
        dto.setPositionenJson(positionen);
        return dokumentService.erstellen(dto, null, "127.0.0.1");
    }

    private AusgangsGeschaeftsDokument auftragsbestaetigung(Long projektId) {
        return anlegen(AusgangsGeschaeftsDokumentTyp.AUFTRAGSBESTAETIGUNG, projektId, null,
                new BigDecimal("1000.00"), POSITIONEN);
    }

    /** Buchen und stornieren, wie es der Editor und der Storno-Knopf tun. */
    private AusgangsGeschaeftsDokument buchenUndStornieren(Long id) {
        dokumentService.buchen(id, null, "127.0.0.1");
        return dokumentService.stornierenMitHinweisen(id, null, "127.0.0.1", "Tippfehler").storno();
    }

    private static void erwarteStatus(Runnable aufruf, HttpStatus status) {
        assertThatThrownBy(aufruf::run).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode()).isEqualTo(status));
    }

    @Test
    @DisplayName("Teilrechnung über den vollen Restbetrag → Storno → neue Rechnung geht durch; ein zweites Mal 409; nach Löschen wieder frei")
    void teilrechnungVollerRestbetrag() {
        Long projektId = projekt().getId();
        AusgangsGeschaeftsDokument ab = auftragsbestaetigung(projektId);
        AusgangsGeschaeftsDokument teil = anlegen(AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG, projektId, ab.getId(),
                new BigDecimal("1000.00"), POSITIONEN);
        // Beim Anlegen an der AB fallen die Standard-Textbausteine weg; der Editor speichert sie wieder mit.
        org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentUpdateDto bearbeitet =
                new org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentUpdateDto();
        bearbeitet.setPositionenJson(POSITIONEN);
        dokumentService.aktualisieren(teil.getId(), bearbeitet);
        buchenUndStornieren(teil.getId());

        AusgangsGeschaeftsDokument neu = neuauflage.neuAusStorno(teil.getId(), null, "127.0.0.1");

        AusgangsGeschaeftsDokument geladen = dokumentRepository.findById(neu.getId()).orElseThrow();
        assertThat(geladen.getTyp()).isEqualTo(AusgangsGeschaeftsDokumentTyp.TEILRECHNUNG);
        assertThat(geladen.getDokumentNummer()).isNotEqualTo(teil.getDokumentNummer()).startsWith("TR-");
        assertThat(geladen.getDatum()).isEqualTo(LocalDate.now());
        assertThat(geladen.isGebucht()).isFalse();
        assertThat(geladen.isStorniert()).isFalse();
        assertThat(geladen.getVersandDatum()).isNull();
        assertThat(geladen.getBetragNetto()).isEqualByComparingTo("1000.00");
        assertThat(geladen.getPositionenJson()).isEqualTo(POSITIONEN);

        AusgangsGeschaeftsDokumentResponseDto neuDto = lies(neu.getId());
        assertThat(neuDto.getVorgaengerId()).isEqualTo(ab.getId());
        assertThat(neuDto.getErsatzFuerId()).isEqualTo(teil.getId());
        assertThat(neuDto.getErsatzFuerNummer()).isEqualTo(teil.getDokumentNummer());
        AusgangsGeschaeftsDokumentResponseDto altDto = lies(teil.getId());
        assertThat(altDto.getErsetztDurchId()).isEqualTo(neu.getId());
        assertThat(altDto.getErsetztDurchNummer()).isEqualTo(geladen.getDokumentNummer());

        List<AusgangsGeschaeftsDokumentResponseDto> liste = transaktion.execute(status -> dokumentService.findByProjekt(projektId));
        assertThat(liste).filteredOn(d -> d.getId().equals(teil.getId()))
                .singleElement().satisfies(d -> assertThat(d.getErsetztDurchNummer()).isEqualTo(geladen.getDokumentNummer()));
        assertThat(liste).filteredOn(d -> d.getId().equals(neu.getId()))
                .singleElement().satisfies(d -> assertThat(d.getErsatzFuerNummer()).isEqualTo(teil.getDokumentNummer()));

        assertThatThrownBy(() -> neuauflage.neuAusStorno(teil.getId(), null, "127.0.0.1"))
                .isInstanceOfSatisfying(ResponseStatusException.class, e -> {
                    assertThat(e.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getReason()).isEqualTo("Zu dieser Rechnung gibt es schon die neue Rechnung "
                            + geladen.getDokumentNummer() + ". Bitte diese öffnen.");
                });

        dokumentService.loeschen(neu.getId(), "Doch anders", null, "127.0.0.1");
        assertThat(lies(teil.getId()).getErsetztDurchId()).isNull();
        AusgangsGeschaeftsDokument nochmal = neuauflage.neuAusStorno(teil.getId(), null, "127.0.0.1");
        assertThat(nochmal.getId()).isNotEqualTo(neu.getId());
    }

    @Test
    @DisplayName("Nur eine Rechnung, kein Angebot/AB davor, über die ID der Stornorechnung: die stornierte zählt nicht als Basisdokument")
    void eigenstaendigeRechnungOhneVorgaenger() {
        Long projektId = projekt().getId();
        AusgangsGeschaeftsDokument rechnung = anlegen(AusgangsGeschaeftsDokumentTyp.RECHNUNG, projektId, null,
                new BigDecimal("1000.00"), POSITIONEN);
        AusgangsGeschaeftsDokument stornoBeleg = buchenUndStornieren(rechnung.getId());

        AusgangsGeschaeftsDokument neu = neuauflage.neuAusStorno(stornoBeleg.getId(), null, "127.0.0.1");

        AusgangsGeschaeftsDokument geladen = dokumentRepository.findById(neu.getId()).orElseThrow();
        assertThat(geladen.getVorgaenger()).isNull();
        assertThat(geladen.getTyp()).isEqualTo(AusgangsGeschaeftsDokumentTyp.RECHNUNG);
        assertThat(geladen.getProjekt().getId()).isEqualTo(projektId);
        assertThat(geladen.getBetragNetto()).isEqualByComparingTo("1000.00");
        List<AusgangsGeschaeftsDokumentResponseDto> liste =
                transaktion.execute(status -> dokumentService.findByProjekt(projektId));
        assertThat(liste).filteredOn(d -> d.getId().equals(stornoBeleg.getId())).singleElement().satisfies(d -> {
            assertThat(d.getErsetztDurchId()).isEqualTo(neu.getId());
            assertThat(d.getErsetztDurchNummer()).isEqualTo(geladen.getDokumentNummer());
        });
        assertThat(liste).filteredOn(d -> d.getId().equals(rechnung.getId())).singleElement()
                .satisfies(d -> assertThat(d.getErsetztDurchId()).isEqualTo(neu.getId()));
        erwarteStatus(() -> neuauflage.neuAusStorno(stornoBeleg.getId(), null, null), HttpStatus.CONFLICT);
    }

    @Test
    @DisplayName("Einfache Rechnung über dem Auftragswert (Zusatzleistungen): Ersatz geht trotzdem, Betrag bleibt")
    void einfacheRechnungUeberRestbetrag() {
        Long projektId = projekt().getId();
        AusgangsGeschaeftsDokument ab = auftragsbestaetigung(projektId);
        // wie der Dialog: einfache Rechnung ohne Betrag, der Editor speichert danach mehr Leistungen
        AusgangsGeschaeftsDokument rechnung = anlegen(AusgangsGeschaeftsDokumentTyp.RECHNUNG, projektId, ab.getId(),
                null, null);
        String mehr = POSITIONEN.replace("\"quantity\":2", "\"quantity\":3");
        org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentUpdateDto bearbeitet =
                new org.example.kalkulationsprogramm.dto.AusgangsGeschaeftsDokument.AusgangsGeschaeftsDokumentUpdateDto();
        bearbeitet.setPositionenJson(mehr);
        bearbeitet.setBetragNetto(new BigDecimal("1500.00"));
        dokumentService.aktualisieren(rechnung.getId(), bearbeitet);
        buchenUndStornieren(rechnung.getId());

        AusgangsGeschaeftsDokument neu = neuauflage.neuAusStorno(rechnung.getId(), null, "127.0.0.1");

        AusgangsGeschaeftsDokument geladen = dokumentRepository.findById(neu.getId()).orElseThrow();
        assertThat(geladen.getBetragNetto()).isEqualByComparingTo("1500.00");
        assertThat(geladen.getBetragBrutto()).isEqualByComparingTo("1785.00");
        assertThat(geladen.getPositionenJson()).isEqualTo(mehr);
        assertThat(lies(neu.getId()).getVorgaengerId()).isEqualTo(ab.getId());
    }

    @Test
    @DisplayName("Ersatz wird selbst storniert: dient wieder als Vorlage (eigene Kette)")
    void ketteUeberZweiStornos() {
        Long projektId = projekt().getId();
        AusgangsGeschaeftsDokument ab = auftragsbestaetigung(projektId);
        AusgangsGeschaeftsDokument erste = anlegen(AusgangsGeschaeftsDokumentTyp.RECHNUNG, projektId, ab.getId(),
                new BigDecimal("1000.00"), POSITIONEN);
        buchenUndStornieren(erste.getId());
        AusgangsGeschaeftsDokument zweite = neuauflage.neuAusStorno(erste.getId(), null, "127.0.0.1");
        buchenUndStornieren(zweite.getId());

        AusgangsGeschaeftsDokument dritte = neuauflage.neuAusStorno(zweite.getId(), null, "127.0.0.1");

        AusgangsGeschaeftsDokumentResponseDto mitte = lies(zweite.getId());
        assertThat(mitte.getErsatzFuerId()).isEqualTo(erste.getId());
        assertThat(mitte.getErsetztDurchId()).isEqualTo(dritte.getId());
        assertThat(lies(dritte.getId()).getVorgaengerId()).isEqualTo(ab.getId());
    }

    @Test
    @DisplayName("Abschlagsrechnung: Ersatz behält Nr. 1, der nächste neue Abschlag wird Nr. 2")
    void abschlagsrechnungBehaeltNummer() {
        Long projektId = projekt().getId();
        AusgangsGeschaeftsDokument ab = auftragsbestaetigung(projektId);
        AusgangsGeschaeftsDokument abschlag = anlegen(AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, projektId,
                ab.getId(), new BigDecimal("300.00"), null);
        buchenUndStornieren(abschlag.getId());

        AusgangsGeschaeftsDokument neu = neuauflage.neuAusStorno(abschlag.getId(), null, "127.0.0.1");

        AusgangsGeschaeftsDokument geladen = dokumentRepository.findById(neu.getId()).orElseThrow();
        assertThat(geladen.getAbschlagsNummer()).isEqualTo(1);
        assertThat(geladen.getBetragNetto()).isEqualByComparingTo("300.00");

        AusgangsGeschaeftsDokument naechster = anlegen(AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, projektId,
                ab.getId(), new BigDecimal("200.00"), null);
        assertThat(naechster.getAbschlagsNummer()).isEqualTo(2);
        var verlauf = dokumentService.getAbrechnungsverlauf(ab.getId());
        assertThat(verlauf.getBereitsAbgerechnet()).isEqualByComparingTo("500.00");
        assertThat(verlauf.getPositionen()).extracting(p -> p.getAbschlagsNummer() + (p.isStorniert() ? "s" : ""))
                .containsExactly("1s", "1", "2");
    }

    @Test
    @DisplayName("Schlussrechnung: Ersatz entsteht als Entwurf, der Betrag rechnet sich aus Positionen minus Abschlägen")
    void schlussrechnung() {
        Long projektId = projekt().getId();
        AusgangsGeschaeftsDokument ab = auftragsbestaetigung(projektId);
        AusgangsGeschaeftsDokument abschlag = anlegen(AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, projektId,
                ab.getId(), new BigDecimal("300.00"), null);
        dokumentService.buchen(abschlag.getId(), null, "127.0.0.1");
        AusgangsGeschaeftsDokument schluss = anlegen(AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, projektId,
                ab.getId(), new BigDecimal("700.00"), POSITIONEN);
        buchenUndStornieren(schluss.getId());

        AusgangsGeschaeftsDokument neu = neuauflage.neuAusStorno(schluss.getId(), null, "127.0.0.1");

        AusgangsGeschaeftsDokumentResponseDto dto = lies(neu.getId());
        assertThat(dto.getTyp()).isEqualTo(AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG);
        assertThat(dto.isBearbeitbar()).isTrue();
        assertThat(dto.getBetragNetto()).isEqualByComparingTo("700.00");
        assertThat(dto.getErsatzFuerNummer()).isEqualTo(schluss.getDokumentNummer());
    }

    @Test
    @DisplayName("Schlussrechnung storniert, danach ein weiterer Abschlag: Ersatz trägt den aktuellen Restbetrag, nicht den alten")
    void schlussrechnungNachWeiteremAbschlag() {
        Long projektId = projekt().getId();
        AusgangsGeschaeftsDokument ab = auftragsbestaetigung(projektId);
        AusgangsGeschaeftsDokument abschlag = anlegen(AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, projektId,
                ab.getId(), new BigDecimal("300.00"), null);
        dokumentService.buchen(abschlag.getId(), null, "127.0.0.1");
        AusgangsGeschaeftsDokument schluss = anlegen(AusgangsGeschaeftsDokumentTyp.SCHLUSSRECHNUNG, projektId,
                ab.getId(), new BigDecimal("700.00"), POSITIONEN);
        buchenUndStornieren(schluss.getId());
        AusgangsGeschaeftsDokument abschlag2 = anlegen(AusgangsGeschaeftsDokumentTyp.ABSCHLAGSRECHNUNG, projektId,
                ab.getId(), new BigDecimal("200.00"), null);
        dokumentService.buchen(abschlag2.getId(), null, "127.0.0.1");

        AusgangsGeschaeftsDokument neu = neuauflage.neuAusStorno(schluss.getId(), null, "127.0.0.1");

        AusgangsGeschaeftsDokument geladen = dokumentRepository.findById(neu.getId()).orElseThrow();
        assertThat(geladen.getBetragNetto()).isEqualByComparingTo("500.00");
        assertThat(geladen.getBetragBrutto()).isEqualByComparingTo("595.00");
        assertThat(lies(neu.getId()).getBetragNetto()).isEqualByComparingTo("500.00");
    }

    @Test
    @DisplayName("Nicht stornierte Rechnung → 400, Gutschrift → 400, unbekannte ID → 404")
    void fehlerfaelle() {
        Long projektId = projekt().getId();
        AusgangsGeschaeftsDokument ab = auftragsbestaetigung(projektId);
        AusgangsGeschaeftsDokument rechnung = anlegen(AusgangsGeschaeftsDokumentTyp.RECHNUNG, projektId, ab.getId(),
                new BigDecimal("1000.00"), POSITIONEN);
        dokumentService.buchen(rechnung.getId(), null, "127.0.0.1");

        erwarteStatus(() -> neuauflage.neuAusStorno(rechnung.getId(), null, null), HttpStatus.BAD_REQUEST);
        erwarteStatus(() -> neuauflage.neuAusStorno(ab.getId(), null, null), HttpStatus.BAD_REQUEST);
        erwarteStatus(() -> neuauflage.neuAusStorno(Long.MAX_VALUE, null, null), HttpStatus.NOT_FOUND);
    }
}
