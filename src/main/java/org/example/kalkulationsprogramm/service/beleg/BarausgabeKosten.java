package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKategorie;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.FrontendUserProfile;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentProjektAnteil;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.repository.KostenstelleRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.repository.ProjektRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentZuordnungService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Projekt oder Kostenstelle, die man in der Kasse gleich mit auswählt: immer eins davon mit 100 %. Aufteilen geht unter
 * Bestellungen ({@link BelegkostenZuordnung}). Steht der Beleg schon als Lieferanten-Dokument in der Kette, wird dort
 * zugeordnet, denn dort zählen seine Kosten ({@link BelegDokumente}). Läuft in der Transaktion des Aufrufers.
 */
@Component
@RequiredArgsConstructor
public class BarausgabeKosten {

    private final ProjektRepository projekte;
    private final KostenstelleRepository kostenstellen;
    private final BelegKostenstellenAnteilRepository anteile;
    private final LieferantDokumentRepository dokumente;
    private final BelegDokumente belegDokumente;
    private final BelegKostenAnzeige anzeige;
    private final LieferantDokumentZuordnungService dokumentZuordnung;

    /** Geprüfte Auswahl; beides leer heißt: keine Zuordnung. */
    public record Ziel(Projekt projekt, Kostenstelle kostenstelle) {

        boolean leer() {
            return projekt == null && kostenstelle == null;
        }

        private boolean istAlles(LieferantDokumentProjektAnteil anteil) {
            return Integer.valueOf(100).equals(anteil.getProzent())
                    && Objects.equals(id(projekt), id(anteil.getProjekt()))
                    && Objects.equals(id(kostenstelle), id(anteil.getKostenstelle()));
        }

        private static Long id(Projekt projekt) {
            return projekt == null ? null : projekt.getId();
        }

        private static Long id(Kostenstelle kostenstelle) {
            return kostenstelle == null ? null : kostenstelle.getId();
        }

        private String name() {
            return projekt != null ? projekt.getBauvorhaben() : kostenstelle != null ? kostenstelle.getBezeichnung() : null;
        }
    }

    /**
     * @throws IllegalArgumentException beides gewählt, unbekannt oder Kostenstelle nicht mehr aktiv (400)
     */
    public Ziel pruefe(Long projektId, Long kostenstelleId) {
        if (projektId != null && kostenstelleId != null) {
            throw new IllegalArgumentException("Wähl entweder ein Projekt oder eine Kostenstelle.");
        }
        Projekt projekt = projektId == null ? null : projekte.findById(projektId).orElseThrow(
                () -> new IllegalArgumentException("Dieses Projekt gibt es nicht mehr. Wähl es neu aus."));
        Kostenstelle kostenstelle = kostenstelleId == null ? null : kostenstellen.findById(kostenstelleId)
                .filter(Kostenstelle::isAktiv).orElseThrow(() -> new IllegalArgumentException(
                        "Diese Kostenstelle gibt es nicht mehr. Wähl sie neu aus."));
        return new Ziel(projekt, kostenstelle);
    }

    /**
     * Ordnet den ganzen Beleg zu, was vorher dort stand, fällt weg. Steht er als Lieferanten-Dokument in der Kette,
     * gilt dasselbe wie unter Bestellungen: Auch eine genehmigte Rechnung lässt sich zuordnen, denn die Genehmigung
     * sagt nur, dass der Betrag stimmt. Was dort jemand für eine schon vorhandene Rechnung oder fürs Lager entschieden
     * hat, überschreibt die Kasse aber nicht ({@link #bleibtWieEsIst}).
     *
     * @return Zeile für den Verlauf; {@code null}, wenn sich nichts geändert hat
     * @throws IllegalArgumentException keine Barausgabe oder eine, die keine Kosten trägt (400)
     * @throws ResponseStatusException  409 beim stornierten Beleg und bei Kosten, die unter Bestellungen festgelegt sind
     */
    public String ordneZu(Beleg beleg, Ziel ziel, Mitarbeiter wer) {
        pruefeTraegtKosten(beleg, ziel);
        BelegDokumente.Stand stand = belegDokumente.zu(beleg);
        String vorher = beschreibung(anzeige.zuordnungen(List.of(beleg), Map.of(beleg.getId(), stand))
                .get(beleg.getId()));
        FrontendUserProfile profil = dokumentZuordnung.zugeordnetVon(wer, null);
        LieferantDokument dokument = stand.mitKosten();
        if (dokument != null && bleibtWieEsIst(dokument, ziel, dokument == stand.doppel())) {
            return null;
        }
        // Reste am Beleg fallen immer weg, sonst zählten sie nach einer späteren Änderung doppelt.
        anteile.deleteAll(anteile.findByBelegId(beleg.getId()));
        beleg.setKostenstelle(null);
        if (dokument != null) {
            ordneDokumentZu(dokument, ziel, profil);
        } else if (ziel.projekt() != null) {
            anteile.save(alles(beleg, ziel.projekt(), profil));
        } else {
            beleg.setKostenstelle(ziel.kostenstelle());
        }
        BelegAenderungen aenderung = new BelegAenderungen();
        aenderung.merke("Kosten für", vorher, ziel.name());
        return aenderung.leer() ? null : aenderung.text();
    }

    private static void pruefeTraegtKosten(Beleg beleg, Ziel ziel) {
        if (beleg.getBelegKategorie() != BelegKategorie.KASSE_AUSGABE) {
            throw new IllegalArgumentException("Projekt oder Kostenstelle wählst du hier nur bei Bargeld.");
        }
        if (beleg.istStorniert() || beleg.getStornoFuerBelegId() != null) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Dieser Beleg wurde storniert und trägt keine Kosten mehr.");
        }
        if (!ziel.leer() && !beleg.istKostenrelevant()) {
            throw new IllegalArgumentException("Dieser Kassenvorgang trägt keine Kosten. Lass Projekt und "
                    + "Kostenstelle leer.");
        }
    }

    /** Dieselbe Wahl noch einmal, oder keine bei etwas, das die Kasse nicht wegnehmen darf: Es bleibt alles stehen. */
    private static boolean bleibtWieEsIst(LieferantDokument dokument, Ziel ziel, boolean schonVorhanden) {
        Set<LieferantDokumentProjektAnteil> bisher = dokument.getProjektAnteile();
        if (bisher.size() == 1 && ziel.istAlles(bisher.iterator().next())) {
            return true;
        }
        boolean fuersLager = dokument.getGeschaeftsdaten() != null
                && Boolean.TRUE.equals(dokument.getGeschaeftsdaten().getLagerbestellung());
        if (ziel.leer()) {
            return fuersLager || schonVorhanden;
        }
        if (fuersLager) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Diese Rechnung ist als Lagerbestellung markiert. "
                    + "Nimm das zuerst unter Bestellungen zurück, dann kannst du Projekt oder Kostenstelle wählen.");
        }
        if (schonVorhanden && !bisher.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Die Kosten dieser Rechnung sind unter Bestellungen "
                    + "schon zugeordnet. Ändere sie dort und lass Projekt und Kostenstelle hier, wie sie waren.");
        }
        return false;
    }

    private void ordneDokumentZu(LieferantDokument dokument, Ziel ziel, FrontendUserProfile profil) {
        // Erst die geladenen Anteile lösen, sonst legte Hibernate die gelöschten beim Speichern wieder an.
        dokument.getProjektAnteile().clear();
        dokumente.saveAndFlush(dokument);
        Long id = dokument.getGeschaeftsdaten().getId();
        if (ziel.leer()) {
            dokumentZuordnung.hebeZuordnungAuf(id);
            return;
        }
        dokumentZuordnung.speichereAnteile(id, List.of(new LieferantDokumentZuordnungService.Anteil(
                ziel.projekt() == null ? null : ziel.projekt().getId(),
                ziel.kostenstelle() == null ? null : ziel.kostenstelle().getId(),
                null, BigDecimal.valueOf(100), null, null)), profil);
    }

    private static BelegKostenstellenAnteil alles(Beleg beleg, Projekt projekt, FrontendUserProfile profil) {
        BelegKostenstellenAnteil anteil = new BelegKostenstellenAnteil();
        anteil.setBeleg(beleg);
        anteil.setProjekt(projekt);
        anteil.setProzent(100);
        anteil.setZugeordnetVon(profil);
        anteil.setStreckungStartJahr((beleg.getBelegDatum() != null ? beleg.getBelegDatum() : LocalDate.now()).getYear());
        anteil.berechneAnteil(beleg.getBuchungsbetragNetto(), beleg.getBuchungsbetragBrutto());
        return anteil;
    }

    private static String beschreibung(BelegDto.Zuordnung zuordnung) {
        if (zuordnung == null) {
            return null;
        }
        return zuordnung.anzahl() > 1 ? "Aufteilung auf " + zuordnung.anzahl()
                : zuordnung.projektName() != null ? zuordnung.projektName() : zuordnung.kostenstelleName();
    }
}
