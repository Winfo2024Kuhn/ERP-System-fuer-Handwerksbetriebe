package org.example.kalkulationsprogramm.service.beleg;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beleg;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantGeschaeftsdokument;
import org.example.kalkulationsprogramm.domain.Sachkonto;
import org.example.kalkulationsprogramm.dto.BelegDto;
import org.example.kalkulationsprogramm.repository.SachkontoRepository;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** Lädt für eine Seite Belege alles, was am Beleg selbst nicht steht, mit einer festen Zahl von Abfragen. */
@Component
@RequiredArgsConstructor
public class BelegZusatzLader {

    private final BelegDokumente dokumente;
    private final BelegKostenAnzeige kosten;
    private final ScanZahlstand zahlstand;
    private final SachkontoRepository sachkonten;

    /** Läuft in der Transaktion des Aufrufers. */
    public BelegListenZusatz lade(List<Beleg> belege) {
        if (belege.isEmpty()) {
            return new BelegListenZusatz(Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of());
        }
        Map<Long, BelegDokumente.Stand> staende = dokumente.zu(belege);
        Map<Long, LieferantGeschaeftsdokument> eingangsrechnungen = new HashMap<>();
        Map<Long, BelegPlatz> plaetze = new HashMap<>();
        Map<Long, BelegDto.VorhandenesDokument> vorhandene = new HashMap<>();
        Map<Long, BelegDto.ZahlstandVorschlag> zahlstandVorschlaege = new HashMap<>();
        for (Beleg beleg : belege) {
            BelegDokumente.Stand stand = staende.get(beleg.getId());
            LieferantGeschaeftsdokument eigene = rechnung(stand.eigenes());
            if (eigene != null) {
                eingangsrechnungen.put(beleg.getId(), eigene);
            } else if (zahlstand.vorschlag(beleg) instanceof BelegDto.ZahlstandVorschlag vorschlag) {
                zahlstandVorschlaege.put(beleg.getId(), vorschlag);
            }
            if (stand.doppel() != null) {
                vorhandene.put(beleg.getId(), VorhandenesDokumentAnzeige.von(beleg, stand.doppel()));
            }
            plaetze.put(beleg.getId(), zahlstand.platz(beleg, eigene != null ? eigene : rechnung(stand.doppel())));
        }
        return new BelegListenZusatz(eingangsrechnungen, sachkontoBezeichnungen(belege), plaetze,
                vorhandene, zahlstandVorschlaege, kosten.zuordnungen(belege, staende));
    }

    /** Nur Rechnung und Gutschrift sind Eingangsrechnungen; es zählt die Art am Lieferanten-Dokument. */
    private static LieferantGeschaeftsdokument rechnung(LieferantDokument dokument) {
        return dokument != null && KettenStand.istZahlbar(dokument.getTyp()) ? dokument.getGeschaeftsdaten() : null;
    }

    /** Bezeichnungen der KI-vorgeschlagenen Sachkonten, eine Abfrage. */
    private Map<Long, String> sachkontoBezeichnungen(List<Beleg> belege) {
        List<Long> ids = belege.stream().map(Beleg::getKiVorgeschlagenerSachkontoId).filter(Objects::nonNull)
                .distinct().toList();
        if (ids.isEmpty()) {
            return Map.of();
        }
        return sachkonten.findAllById(ids).stream().filter(s -> s.getBezeichnung() != null)
                .collect(Collectors.toMap(Sachkonto::getId, Sachkonto::getBezeichnung, (a, b) -> a));
    }
}
