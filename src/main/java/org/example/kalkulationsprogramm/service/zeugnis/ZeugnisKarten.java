package org.example.kalkulationsprogramm.service.zeugnis;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.domain.ZeugnisMerkmale;
import org.example.kalkulationsprogramm.domain.ZeugnisProjekt;
import org.example.kalkulationsprogramm.domain.ZeugnisTeil;
import org.example.kalkulationsprogramm.domain.ZeugnisZeile;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.BelegRef;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.ProjektZeugnis;
import org.example.kalkulationsprogramm.repository.BelegnetzRepository;
import org.example.kalkulationsprogramm.service.zeugnis.ProjektZeugnisRechner.Eintrag;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/** Zeugnisse für Projektordner und Suche, mit den Nummern ihrer Belege, soweit der Angemeldete sie sehen darf. */
@Component
@RequiredArgsConstructor
class ZeugnisKarten {

    private final BelegnetzRepository belege;

    List<ProjektZeugnis> zu(List<Eintrag> eintraege, ZeugnisSicht sicht) {
        List<Long> ids = eintraege.stream().flatMap(e -> Stream.of(e.lieferscheinId(), e.rechnungId()))
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, String> nummern = new HashMap<>();
        if (!ids.isEmpty()) {
            belege.findeKnoten(ids).forEach(k -> nummern.put(k.id(), k.nummer()));
        }
        return eintraege.stream().map(e -> karte(e, nummern, sicht)).toList();
    }

    private static ProjektZeugnis karte(Eintrag e, Map<Long, String> nummern, ZeugnisSicht sicht) {
        ZeugnisTeil teil = e.teil();
        LieferantDokument dokument = e.dokument();
        ZeugnisProjekt vonHand = e.vonHand();
        List<ZeugnisZeile> zeilen = e.zeilen().stream().filter(z -> !z.isPlatzhalter()).toList();
        String material = ZeugnisDtos.verbunden(zeilen, ZeugnisMerkmale::getBezeichnung);
        return new ProjektZeugnis(teil.getId(), dokument.getId(), material == null ? teil.getBezeichnung() : material,
                ZeugnisDtos.verbunden(zeilen, ZeugnisMerkmale::getWerkstoff),
                ZeugnisDtos.verbunden(zeilen, ZeugnisMerkmale::getCharge),
                ZeugnisDtos.verbunden(zeilen, ZeugnisMerkmale::getAbmessung), teil.getArt(),
                dokument.getLieferant().getId(), dokument.getLieferant().getLieferantenname(),
                ref(e.lieferscheinId(), LieferantDokumentTyp.LIEFERSCHEIN, nummern, sicht),
                ref(e.rechnungId(), LieferantDokumentTyp.RECHNUNG, nummern, sicht),
                ProjektZeugnisRechner.datum(dokument), vonHand != null,
                vonHand == null ? null : ZeugnisDtos.name(vonHand.getHinzugefuegtVon()),
                vonHand == null ? null : vonHand.getHinzugefuegtAm(), ZeugnisDtos.teilPdf(teil.getId()));
    }

    private static BelegRef ref(Long id, LieferantDokumentTyp typ, Map<Long, String> nummern, ZeugnisSicht sicht) {
        return id == null || !sicht.darf(typ) ? null : new BelegRef(id, nummern.get(id));
    }
}
