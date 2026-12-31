package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.BelegKostenstellenAnteil;
import org.example.kalkulationsprogramm.domain.Kostenstelle;
import org.example.kalkulationsprogramm.domain.Projekt;
import org.example.kalkulationsprogramm.dto.Projekt.ProjektEingangsrechnungDto;
import org.example.kalkulationsprogramm.repository.BelegKostenstellenAnteilRepository;
import org.example.kalkulationsprogramm.service.nachkalkulation.Lieferantenanteile;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Belege ohne eigenes Lieferanten-Dokument (Kassenbon, Ersatzbeleg), deren Kosten auf ein Projekt gehen, als Zeilen
 * seiner Eingangsrechnungen. Beträge wie dort: netto des Belegs mal Prozent.
 */
@Service
@RequiredArgsConstructor
public class ProjektBelegkosten {

    private final BelegKostenstellenAnteilRepository anteile;
    private final BelegZugriff zugriff;

    /** Die Adresse der Datei steht nur dabei, wenn der Aufrufer Belege sehen darf. */
    @Transactional(readOnly = true)
    public List<ProjektEingangsrechnungDto> zeilen(Long projektId, String token, Authentication auth) {
        List<BelegKostenstellenAnteil> amProjekt = anteile.findZuProjekt(projektId);
        if (amProjekt.isEmpty()) {
            return List.of();
        }
        Map<Long, List<BelegKostenstellenAnteil>> alle = anteile
                .findByBelegIds(amProjekt.stream().map(a -> a.getBeleg().getId()).distinct().toList()).stream()
                .collect(Collectors.groupingBy(a -> a.getBeleg().getId()));
        boolean mitDatei = zugriff.darfSehen(zugriff.aufrufer(token, auth));
        return amProjekt.stream().map(a -> zeile(a, alle.get(a.getBeleg().getId()), mitDatei)).toList();
    }

    /**
     * Vor dem Löschen eines Projekts: Kosten aus Belegen gingen sonst verloren, die Datenbank lehnt es ohnehin ab. Belege,
     * deren Kosten nicht mehr zählen, lassen sich nicht umordnen; dann verlangt die Meldung das auch nicht.
     *
     * @throws ResponseStatusException 409 mit einer Meldung, was zu tun ist
     */
    @Transactional(readOnly = true)
    public void pruefeLoeschbar(Long projektId) {
        long alle = anteile.zaehleBelegeAmProjekt(projektId);
        if (alle == 0) {
            return;
        }
        long anzahl = anteile.zaehleBelegeMitKostenAmProjekt(projektId);
        if (anzahl > 0) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An diesem Projekt hängen noch Kosten aus "
                    + anzahl + (anzahl == 1 ? " Beleg. Ordne ihn" : " Belegen. Ordne sie")
                    + " zuerst einem anderen Projekt oder einer Kostenstelle zu.");
        }
        throw new ResponseStatusException(HttpStatus.CONFLICT, "Zu diesem Projekt "
                + (alle == 1 ? "gehört noch 1 alter Beleg, dessen Kosten nicht mehr zählen. Damit er"
                        : "gehören noch " + alle + " alte Belege, deren Kosten nicht mehr zählen. Damit sie")
                + " nachvollziehbar " + (alle == 1 ? "bleibt" : "bleiben") + ", lässt es sich nicht löschen.");
    }

    private static ProjektEingangsrechnungDto zeile(BelegKostenstellenAnteil anteil,
                                                    List<BelegKostenstellenAnteil> alle, boolean mitDatei) {
        Beleg beleg = anteil.getBeleg();
        ProjektEingangsrechnungDto dto = new ProjektEingangsrechnungDto();
        dto.id = anteil.getId();
        dto.belegId = beleg.getId();
        dto.dokumentNummer = beleg.getBelegNummer();
        dto.dateiname = beleg.getOriginalDateiname();
        dto.dokumentDatum = beleg.getBelegDatum() != null ? beleg.getBelegDatum()
                : beleg.getUploadDatum().toLocalDate();
        dto.gesamtbetrag = beleg.getBuchungsbetragNetto();
        dto.prozent = anteil.getProzent();
        dto.berechneterBetrag = betrag(anteil);
        dto.beschreibung = anteil.getBeschreibung() != null ? anteil.getBeschreibung() : beleg.getBeschreibung();
        if (beleg.getLieferant() != null) {
            dto.lieferantId = beleg.getLieferant().getId();
            dto.lieferantName = beleg.getLieferant().getLieferantenname();
        } else {
            dto.lieferantName = beleg.getGegenpartei();
        }
        dto.pdfUrl = mitDatei && beleg.getGespeicherterDateiname() != null
                ? "/api/buchhaltung/belege/" + beleg.getId() + "/datei" : null;
        dto.zugeordnetAm = anteil.getZugeordnetAm();
        dto.zugeordnetVonName = zugeordnetVon(anteil);
        dto.alleZuordnungen = alle.stream().map(ProjektBelegkosten::zuordnung).toList();
        dto.dokumentenKette = List.of();
        return dto;
    }

    private static ProjektEingangsrechnungDto.AnteilDto zuordnung(BelegKostenstellenAnteil anteil) {
        ProjektEingangsrechnungDto.AnteilDto dto = new ProjektEingangsrechnungDto.AnteilDto();
        Projekt projekt = anteil.getProjekt();
        if (projekt != null) {
            dto.projektId = projekt.getId();
            dto.projektName = projekt.getBauvorhaben();
            dto.projektNummer = projekt.getAuftragsnummer();
        }
        Kostenstelle kostenstelle = anteil.getKostenstelle();
        if (kostenstelle != null) {
            dto.kostenstelleId = kostenstelle.getId();
            dto.kostenstelleName = kostenstelle.getBezeichnung();
        }
        dto.prozent = anteil.getProzent();
        dto.berechneterBetrag = betrag(anteil);
        dto.beschreibung = anteil.getBeschreibung();
        dto.zugeordnetAm = anteil.getZugeordnetAm();
        dto.zugeordnetVonName = zugeordnetVon(anteil);
        return dto;
    }

    private static BigDecimal betrag(BelegKostenstellenAnteil anteil) {
        return Lieferantenanteile.betrag(anteil.getBeleg().getDokumentTyp(),
                anteil.getBeleg().getBuchungsbetragNetto(), anteil.getProzent(), anteil.getBerechneterBetrag());
    }

    private static String zugeordnetVon(BelegKostenstellenAnteil anteil) {
        return anteil.getZugeordnetVon() == null ? null : anteil.getZugeordnetVon().getDisplayName();
    }
}
