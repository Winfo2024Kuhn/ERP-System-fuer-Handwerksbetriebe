package org.example.kalkulationsprogramm.service.organigramm;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.stream.IntStream;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterArt;
import org.example.kalkulationsprogramm.domain.MitarbeiterPosition;
import org.example.kalkulationsprogramm.domain.Organigramm;
import org.example.kalkulationsprogramm.dto.Organigramm.IdName;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammBausteineDto;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammDto;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammDto.Aenderungen;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammInhalt;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammKarteAnzeige;
import org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammStandZeile;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import jakarta.persistence.LockModeType;

/** Speichern, Laden und Stände des Organigramms. Läuft mit H2 und über DatenbankKompatibilitaetOrganigrammTest mit PostgreSQL. */
@Timeout(60)
public class OrganigrammServiceTest extends OrganigrammTestBasis {

    private static void status(Runnable aufruf, HttpStatus status, String text) {
        assertThatThrownBy(aufruf::run).isInstanceOfSatisfying(ResponseStatusException.class, e -> {
            assertThat(e.getStatusCode()).isEqualTo(status);
            assertThat(e.getReason()).contains(text);
        });
    }

    private static OrganigrammKarteAnzeige karte(OrganigrammDto dto, String id) {
        return dto.inhalt().karten().stream().filter(k -> k.id().equals(id)).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("Noch nichts gespeichert: Version 0, kein Inhalt, Firmenfarbe trotzdem da, PDF 404")
    void nochNichts() {
        OrganigrammDto dto = organigramm.lade(true);
        assertThat(dto.vorhanden()).isFalse();
        assertThat(dto.version()).isZero();
        assertThat(dto.inhalt()).isNull();
        assertThat(dto.geaendertAm()).isNull();
        assertThat(dto.firma()).isEqualTo(new OrganigrammDto.Firma("Muster Metallbau GmbH", "#500010", false));
        assertThat(dto.aenderungen()).isEqualTo(Aenderungen.KEINE);
        assertThat(organigramm.seitDemSpeichern()).isEmpty();
        status(organigramm::pdf, HttpStatus.NOT_FOUND, "noch kein");
        status(() -> staende.festhalten(null, "Max"), HttpStatus.NOT_FOUND, "noch kein");
    }

    @Test
    @DisplayName("Erstes Speichern ergibt Version 1, jedes weitere zählt hoch; ein alter Stand bekommt 409")
    void versionen() {
        OrganigrammDto erstes = speichere(0, blatt());
        assertThat(erstes.version()).isEqualTo(1);
        assertThat(erstes.geaendertVon()).isEqualTo("Erika Musterfrau");
        assertThat(karte(erstes, "k-1").stammName()).isEqualTo("Max Mustermann");
        assertThat(speichere(1, blatt()).version()).isEqualTo(organigramm.lade(false).version());

        assertThatThrownBy(() -> speichere(0, blatt())).isInstanceOf(OrganigrammVeraltetException.class);
        status(() -> speichere(0, blatt()), HttpStatus.CONFLICT, "inzwischen");
        assertThatThrownBy(() -> organigramm.speichere(
                new org.example.kalkulationsprogramm.dto.Organigramm.OrganigrammSpeichernDto(null, blatt(), null), "Max"))
                .isInstanceOf(UngueltigeEingabeException.class);
    }

    @Test
    @DisplayName("Vor dem ersten Speichern passt nur Version 0")
    void falscheErsteVersion() {
        status(() -> speichere(3, blatt()), HttpStatus.CONFLICT, "inzwischen");
        assertThat(organigramm.lade(true).vorhanden()).isFalse();
    }

    @Test
    @DisplayName("Im gespeicherten Inhalt steht kein Name eines Mitarbeiters")
    void keineNamen() {
        speichere(0, blatt());
        Organigramm zeile = tx.execute(s -> em.find(Organigramm.class, Organigramm.EINZIGE_ID));
        assertThat(zeile.getInhalt() + zeile.getMerker()).doesNotContain("Mustermann").doesNotContain("Musterfrau");
    }

    @Test
    @DisplayName("Max scheidet aus: Karte wird zur offenen Stelle, kommt er zurück, steht sein Name wieder da")
    void ausscheidenUndRueckkehr() {
        speichere(0, blatt());
        setzeAktiv(max, false);

        OrganigrammDto ohneMax = organigramm.lade(true);
        assertThat(karte(ohneMax, "k-1").offen()).isTrue();
        assertThat(karte(ohneMax, "k-1").stammName()).isNull();
        assertThat(karte(ohneMax, "k-1").stammRolle()).isEqualTo("Werkstattleiter " + kennung);
        assertThat(ohneMax.aenderungen().ausgeschieden()).isEqualTo(1);
        assertThat(organigramm.lade(false).aenderungen()).as("nur für Admins").isEqualTo(Aenderungen.KEINE);

        setzeAktiv(max, true);
        assertThat(karte(organigramm.lade(true), "k-1").stammName()).isEqualTo("Max Mustermann");
        assertThat(organigramm.lade(true).aenderungen()).isEqualTo(Aenderungen.KEINE);
    }

    @Test
    @DisplayName("Neuer Mitarbeiter und neue Abteilung stehen bis zum nächsten Speichern in den Änderungen")
    void neues() {
        speichere(0, blatt());
        tx.executeWithoutResult(s -> {
            em.persist(neu("Anna", kennung));
            Mitarbeiter webseite = neu("Webseite", kennung);
            webseite.setArt(MitarbeiterArt.SYSTEM);
            em.persist(webseite);
            neueAbteilung("Montage " + kennung);
        });
        Aenderungen a = organigramm.lade(true).aenderungen();
        assertThat(a.neueMitarbeiter()).extracting(IdName::name).containsExactly("Anna " + kennung);
        assertThat(a.neueAbteilungen()).extracting(IdName::name).containsExactly("Montage " + kennung);

        assertThat(speichere(1, blatt()).aenderungen()).isEqualTo(Aenderungen.KEINE);
    }

    @Test
    @DisplayName("Gelöschte Abteilung: Karte behält ihren Namen, auch nach erneutem Speichern")
    void abteilungGeloescht() {
        speichere(0, blatt());
        loescheWerkstatt();
        OrganigrammDto dto = organigramm.lade(true);
        assertThat(karte(dto, "k-2").stammFehlt()).isTrue();
        assertThat(dto.aenderungen().entfallen()).isEqualTo(1);
        OrganigrammDto erneut = speichere(1, blatt());
        assertThat(karte(erneut, "k-2").stammName()).isEqualTo("Werkstatt " + kennung);
        assertThat(erneut.aenderungen().entfallen()).isZero();
    }

    @Test
    @DisplayName("Unbekannte Mitarbeiter lehnt Speichern und Vorschau ab, gespeichert wird nichts")
    void unbekannt() {
        OrganigrammInhalt fremd = OrganigrammTestdaten.blatt(OrganigrammTestdaten.mitarbeiter("k-1", Long.MAX_VALUE));
        assertThatThrownBy(() -> speichere(0, fremd)).isInstanceOf(UngueltigeEingabeException.class);
        assertThatThrownBy(() -> organigramm.pdfEntwurf(fremd)).isInstanceOf(UngueltigeEingabeException.class);
        assertThat(organigramm.lade(true).vorhanden()).isFalse();
    }

    @Test
    @DisplayName("PDF: Entwurf speichert nichts, gespeichertes Blatt und Stand liefern je eine PDF")
    void pdf() {
        assertThat(new String(organigramm.pdfEntwurf(blatt()), 0, 5)).isEqualTo("%PDF-");
        assertThat(organigramm.lade(true).vorhanden()).isFalse();
        speichere(0, blatt());
        assertThat(new String(organigramm.pdf(), 0, 5)).isEqualTo("%PDF-");
        OrganigrammStandZeile stand = staende.festhalten("Q1", "Max");
        assertThat(staende.pdf(stand.id()).nummer()).isEqualTo(1);
        assertThat(new String(staende.pdf(stand.id()).pdf(), 0, 5)).isEqualTo("%PDF-");
    }

    @Test
    @DisplayName("Bausteine: nur aktive Menschen mit Position und Abteilung, dazu Abteilungen und Positionen")
    void bausteine() {
        setzeAktiv(erika, false);
        OrganigrammBausteineDto b = organigramm.bausteine();
        assertThat(b.mitarbeiter()).filteredOn(p -> p.id().equals(max)).singleElement().satisfies(p -> {
            assertThat(p.name()).isEqualTo("Max Mustermann");
            assertThat(p.positionId()).isEqualTo(werkstattleiter);
            assertThat(p.abteilungen()).extracting(IdName::id).containsExactly(werkstatt);
        });
        assertThat(b.mitarbeiter()).extracting(OrganigrammBausteineDto.Person::id).doesNotContain(erika);
        assertThat(b.abteilungen()).contains(new IdName(werkstatt, "Werkstatt " + kennung));
        assertThat(b.positionen()).contains(new IdName(werkstattleiter, "Werkstattleiter " + kennung));
    }

    // ── Stände ────────────────────────────────────────────────────────────

    @Test
    @DisplayName("Ein Stand behält die Namen von damals, auch wenn sich danach alles ändert")
    void standFriertEin() {
        speichere(0, blatt());
        OrganigrammStandZeile stand = staende.festhalten("  Stand\u0000Januar  ", "Erika Musterfrau");
        assertThat(stand.nummer()).isEqualTo(1);
        assertThat(stand.notiz()).isEqualTo("Stand Januar");
        assertThat(stand.anzahlKarten()).isEqualTo(2);

        tx.executeWithoutResult(s -> {
            em.find(Mitarbeiter.class, max).setAktiv(false);
            em.find(MitarbeiterPosition.class, werkstattleiter).setName("Meister " + kennung);
        });
        OrganigrammKarteAnzeige damals = staende.lade(stand.id()).inhalt().karten().getFirst();
        assertThat(damals.stammName()).isEqualTo("Max Mustermann");
        assertThat(damals.stammRolle()).isEqualTo("Werkstattleiter " + kennung);
        assertThat(damals.offen()).isFalse();
    }

    @Test
    @DisplayName("Liste: neueste zuerst, höchstens 100 je Seite; zu lange Notiz 400, unbekannter Stand 404")
    void liste() {
        speichere(0, blatt());
        staende.festhalten(null, "Max");
        staende.festhalten("zwei", "Max");
        assertThat(staende.liste(0, 1000).eintraege()).extracting(OrganigrammStandZeile::nummer).containsExactly(2, 1);
        assertThat(staende.liste(0, 1000).seitenGroesse()).isEqualTo(100);
        assertThat(staende.liste(1, 1).eintraege()).extracting(OrganigrammStandZeile::nummer).containsExactly(1);
        assertThat(staende.liste(1, 1).gesamt()).isEqualTo(2);
        assertThatThrownBy(() -> staende.festhalten("x".repeat(201), "Max")).isInstanceOf(UngueltigeEingabeException.class);
        status(() -> staende.lade(-1L), HttpStatus.NOT_FOUND, "gibt es nicht");
    }

    @Test
    @DisplayName("Wiederherstellen: sichert vorher den abweichenden Stand und nutzt danach die heutigen Namen")
    void wiederherstellen() {
        speichere(0, blatt());
        Long erster = staende.festhalten("alt", "Max").id();
        OrganigrammInhalt neu = OrganigrammTestdaten.blatt(OrganigrammTestdaten.mitarbeiter("k-9", erika));
        long version = speichere(1, neu).version();
        setzeAktiv(max, false);

        status(() -> stelleWiederHer(erster, version - 1, bausteineGeladen()), HttpStatus.CONFLICT, "inzwischen");
        assertThat(staende.liste(0, 25).gesamt()).isEqualTo(1);

        OrganigrammDto dto = stelleWiederHer(erster, version, bausteineGeladen());
        assertThat(dto.version()).isEqualTo(version + 1);
        assertThat(karte(dto, "k-1").offen()).isTrue();
        assertThat(dto.aenderungen()).isEqualTo(Aenderungen.KEINE);
        List<OrganigrammStandZeile> alle = staende.liste(0, 25).eintraege();
        assertThat(alle).extracting(OrganigrammStandZeile::nummer).containsExactly(2, 1);
        assertThat(alle.getFirst().notiz()).isEqualTo("Vor dem Wiederherstellen von Stand 1");
        assertThat(staende.lade(alle.getFirst().id()).inhalt().alsInhalt()).isEqualTo(neu);
    }

    @Test
    @DisplayName("Wiederherstellen ohne Änderung seit dem neuesten Stand legt keinen doppelten Stand an")
    void wiederherstellenOhneSicherung() {
        speichere(0, blatt());
        Long stand = staende.festhalten(null, "Max").id();
        stelleWiederHer(stand, 1, bausteineGeladen());
        assertThat(staende.liste(0, 25).gesamt()).isEqualTo(1);
    }

    @Test
    @DisplayName("Wiederherstellen einer inzwischen gelöschten Abteilung: Name von damals bleibt auf der Karte")
    void wiederherstellenGeloeschtes() {
        speichere(0, blatt());
        Long stand = staende.festhalten(null, "Max").id();
        speichere(1, OrganigrammTestdaten.blatt(OrganigrammTestdaten.mitarbeiter("k-9", erika)));
        loescheWerkstatt();
        OrganigrammDto dto = stelleWiederHer(stand, 2, bausteineGeladen());
        assertThat(karte(dto, "k-2").stammName()).isEqualTo("Werkstatt " + kennung);
        assertThat(karte(dto, "k-2").stammFehlt()).isTrue();
    }

    // ── Gleichzeitig ──────────────────────────────────────────────────────

    private static Object versuche(Supplier<Object> aufruf) {
        try {
            return aufruf.get();
        } catch (RuntimeException e) {
            return e;
        }
    }

    @Test
    @DisplayName("Zwei speichern gleichzeitig zum ersten Mal: Einer gewinnt, der andere bekommt 409")
    void gleichzeitigErstes() {
        List<Object> ergebnisse = gleichzeitig(2, () -> speichere(0, blatt()));
        assertThat(ergebnisse).filteredOn(OrganigrammDto.class::isInstance).hasSize(1);
        assertThat(ergebnisse).filteredOn(ResponseStatusException.class::isInstance).singleElement()
                .isInstanceOf(OrganigrammVeraltetException.class);
        assertThat(organigramm.lade(true).version()).isEqualTo(1);
    }

    @Test
    @DisplayName("Die Zeile ist gesperrt: Es gilt als belegt, nicht als veraltet")
    void gesperrt() {
        speichere(0, blatt());
        var bekannt = bausteineGeladen();
        Object ergebnis = tx.execute(s -> {
            em.find(Organigramm.class, Organigramm.EINZIGE_ID, LockModeType.PESSIMISTIC_WRITE);
            return CompletableFuture.supplyAsync(() -> versuche(() -> speichere(1, blatt(), bekannt))).join();
        });
        assertThat(ergebnis).isInstanceOf(ConcurrencyFailureException.class);
        assertThat(organigramm.lade(true).version()).isEqualTo(1);
    }

    @Test
    @DisplayName("Gleichzeitig festgehaltene Stände bekommen verschiedene Nummern")
    void gleichzeitigeNummern() {
        speichere(0, blatt());
        gleichzeitig(3, () -> staende.festhalten(null, "Max"));
        assertThat(staende.liste(0, 25).eintraege()).extracting(OrganigrammStandZeile::nummer).containsExactly(3, 2, 1);
    }

    private static List<Object> gleichzeitig(int anzahl, Supplier<Object> aufruf) {
        List<CompletableFuture<Object>> laeufe = IntStream.range(0, anzahl)
                .mapToObj(i -> CompletableFuture.supplyAsync(() -> versuche(aufruf))).toList();
        return laeufe.stream().map(CompletableFuture::join).toList();
    }
}
