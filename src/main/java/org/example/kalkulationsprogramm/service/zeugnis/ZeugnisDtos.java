package org.example.kalkulationsprogramm.service.zeugnis;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ZeugnisMerkmale;
import org.example.kalkulationsprogramm.domain.ZeugnisZeile;
import org.example.kalkulationsprogramm.dto.GespeichertePosition;
import org.example.kalkulationsprogramm.dto.LieferbelegPosition;
import org.example.kalkulationsprogramm.dto.Seite;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.PositionRef;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Zeile;
import org.example.kalkulationsprogramm.dto.WerkstoffzeugnisDto.Zuordnung;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZuordnung.Ergebnis;
import org.example.kalkulationsprogramm.service.zeugnis.ZeugnisZuordnung.Herkunft;
import org.example.kalkulationsprogramm.util.PersonenName;
import org.springframework.data.domain.Pageable;

/** Macht aus Zeilen und Positionen die Antworten und lässt weg, was der Angemeldete nicht sehen darf. */
final class ZeugnisDtos {

    private static final int MAX_VORSCHLAEGE = 10;
    private static final String BASIS = "/api/werkstoffzeugnisse/";

    private ZeugnisDtos() {
    }

    static Zeile zeile(ZeugnisZeile z, Ergebnis ergebnis, ZeugnisSicht sicht) {
        ZeugnisMerkmale m = z.getMerkmale();
        boolean vonHand = ergebnis.herkunft() == Herkunft.HAND;
        return new Zeile(z.getId(), m.getBezeichnung(), m.getWerkstoff(), m.getCharge(), m.getAbmessung(),
                m.getArtikelnummer(), m.getMenge(), m.getEinheit(), z.isVonHand(), z.isPlatzhalter(),
                new Zuordnung(ergebnis.stand().name(), ergebnis.herkunft() == null ? null
                        : ergebnis.herkunft().name(), vonHand ? name(z.getEntschiedenVon()) : null,
                        vonHand ? z.getEntschiedenAm() : null, positionen(ergebnis.positionen(), sicht),
                        positionen(ergebnis.vorschlaege(), sicht).stream().limit(MAX_VORSCHLAEGE).toList()));
    }

    private static List<PositionRef> positionen(List<LieferbelegPosition> positionen, ZeugnisSicht sicht) {
        return positionen.stream().filter(p -> sicht.darf(p.typ())).map(p -> position(p, p.ware().menge())).toList();
    }

    static PositionRef position(LieferbelegPosition p, BigDecimal menge) {
        GespeichertePosition w = p.ware();
        return new PositionRef(p.id(), p.dokumentId(), p.typ(), p.dokumentNummer(), p.positionNr(), w.bezeichnung(),
                w.externeArtikelnummer(), w.werkstoff(), w.abmessung(), w.charge(), menge, w.mengeneinheit());
    }

    static String name(Mitarbeiter m) {
        return m == null ? null : PersonenName.vollerName(m.getVorname(), m.getNachname());
    }

    /** Verschiedene Werte mehrerer Zeilen mit Komma verbunden; {@code null}, wenn keine einen hat. */
    static String verbunden(List<ZeugnisZeile> zeilen, Function<ZeugnisMerkmale, String> feld) {
        String text = zeilen.stream().map(z -> feld.apply(z.getMerkmale())).filter(Objects::nonNull)
                .map(String::strip).filter(t -> !t.isEmpty()).distinct().collect(Collectors.joining(", "));
        return text.isEmpty() ? null : text;
    }

    static String teilPdf(Long teilId) {
        return BASIS + "teile/" + teilId + "/pdf";
    }

    /** Eine Seite aus einer schon gerechneten Liste. */
    static <T> Seite<T> seite(List<T> alle, Pageable seite) {
        int von = (int) Math.min(seite.getOffset(), alle.size());
        int bis = Math.min(von + seite.getPageSize(), alle.size());
        return new Seite<>(alle.subList(von, bis), alle.size(), seite.getPageNumber(), seite.getPageSize());
    }
}
