package org.example.kalkulationsprogramm.service.fassung;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.AusgelesenePosition;
import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentErsetzung;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentenKette;
import org.example.kalkulationsprogramm.dto.Bestellung.FassungsVorschlag;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich;
import org.example.kalkulationsprogramm.service.fassung.FassungsVergleich.Stand;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * Fragt nach, wenn eine Auftragsbestätigung vermutlich die neue Version einer älteren mit anderer Nummer ist. Es
 * bleibt bei der Frage: Erst die Bestätigung ({@link FassungService}) ändert etwas.
 *
 * <p>Die Merkmale und Punkte kommen aus dem {@link LieferantDokumentAbgleich}; {@link FassungsIndizien} entscheidet,
 * ob sie für eine Frage reichen.
 */
@Service
@RequiredArgsConstructor
public class FassungsVorschlagService {

    /** So viele Fragen je Kette. */
    static final int MAX_JE_KETTE = 3;

    private final LieferantDokumentAbgleich abgleich;
    private final LieferantDokumentVerknuepfungSperreRepository sperren;
    private final NummernPruefung artikel;

    /**
     * Die offenen Bestellungen, unter denen gesucht wird.
     *
     * @param offene    laufende Ketten und „Rechnung zuordnen“; {@code ersetztDurchId} ist eingetragen
     * @param nachId    ihre Dokumente
     * @param antworten bisherige Antworten, danach wird nicht noch einmal gefragt
     */
    public record Umfeld(Collection<DokumentenKette> offene, Map<Long, LieferantDokument> nachId,
            Collection<LieferantDokumentErsetzung> antworten, LieferantDokumentAbgleich.Merkmalspeicher speicher) {
    }

    private record Beleg(DokumentRef ref, LieferantDokument dokument, String kette, boolean geliefert) {

        Long lieferantId() {
            return dokument.getLieferant() == null ? null : dokument.getLieferant().getId();
        }
    }

    private record Paar(Beleg neu, Beleg alt, FassungsIndizien indizien) {
    }

    /** Die Fragen zu den gezeigten Ketten, nach Ketten-ID. Jede alte AB kommt höchstens einmal vor. */
    public Map<String, List<FassungsVorschlag>> suche(Collection<DokumentenKette> gezeigte, Umfeld umfeld) {
        Map<Long, List<Beleg>> jeLieferant = umfeld.offene().stream().flatMap(k -> geltendeAbs(k, umfeld.nachId()))
                .filter(b -> b.lieferantId() != null).collect(Collectors.groupingBy(Beleg::lieferantId));
        Set<String> beantwortet = umfeld.antworten().stream()
                .flatMap(a -> Stream.of(paar(a.getNeuDokumentId(), a.getAltDokumentId()),
                        paar(a.getAltDokumentId(), a.getNeuDokumentId()))).collect(Collectors.toSet());
        Set<String> gezeigt = gezeigte.stream().map(DokumentenKette::id).collect(Collectors.toSet());

        List<Paar> paare = new ArrayList<>();
        for (List<Beleg> belege : jeLieferant.values()) {
            for (Beleg neu : belege) {
                if (gezeigt.contains(neu.kette())) {
                    paare.addAll(paare(neu, belege, beantwortet, umfeld.speicher()));
                }
            }
        }
        return jeKette(besteJeAlter(ohneGesperrte(paare)));
    }

    private static Stream<Beleg> geltendeAbs(DokumentenKette kette, Map<Long, LieferantDokument> nachId) {
        return kette.dokumente().stream()
                .filter(d -> d.typ == LieferantDokumentTyp.AUFTRAGSBESTAETIGUNG && d.ersetztDurchId == null
                        && !d.ausgeblendet)
                .filter(d -> nachId.containsKey(d.id) && nachId.get(d.id).getGeschaeftsdaten() != null)
                .map(d -> new Beleg(d, nachId.get(d.id), kette.id(), geliefert(d.id, kette, nachId, new HashSet<>())));
    }

    /** Hängt an der AB oder einer ihrer früheren Fassungen schon ein Lieferschein oder eine Rechnung? */
    private static boolean geliefert(Long id, DokumentenKette kette, Map<Long, LieferantDokument> nachId,
            Set<Long> gesehen) {
        LieferantDokument dokument = nachId.get(id);
        if (dokument == null || !gesehen.add(id)) {
            return false;
        }
        return dokument.getVerknuepftVon().stream().anyMatch(d -> d.getTyp() == LieferantDokumentTyp.LIEFERSCHEIN
                || d.getTyp() == LieferantDokumentTyp.RECHNUNG)
                || kette.dokumente().stream().filter(d -> id.equals(d.ersetztDurchId))
                        .anyMatch(d -> geliefert(d.id, kette, nachId, gesehen));
    }

    private List<Paar> paare(Beleg neu, List<Beleg> belege, Set<String> beantwortet,
            LieferantDokumentAbgleich.Merkmalspeicher speicher) {
        record Kandidat(Beleg alt, LieferantDokumentAbgleich.Fassungsbezug bezug) {
        }
        List<Kandidat> kandidaten = belege.stream()
                .filter(alt -> istAelter(alt.ref(), neu.ref()) && !gleicheNummer(alt, neu))
                .map(alt -> new Kandidat(alt, abgleich.fassungsbezug(neu.dokument(), alt.dokument(), speicher)))
                .toList();
        // Steht die Bestellnummer auf vielen ABs, ist es meist die Kundennummer.
        boolean trennscharf = kandidaten.stream().filter(k -> k.bezug().gleicheBestellnummer()).count()
                < LieferantDokumentAbgleich.MAX_DOKUMENTE_JE_BESTELLNUMMER;
        return kandidaten.stream()
                .filter(k -> !beantwortet.contains(paar(neu.ref().id, k.alt().ref().id)))
                .map(k -> new Paar(neu, k.alt(),
                        FassungsIndizien.von(neu.dokument(), k.alt().dokument(), k.bezug(), trennscharf)))
                .filter(p -> p.indizien().reichen(p.alt().geliefert())).toList();
    }

    private static boolean gleicheNummer(Beleg a, Beleg b) {
        return Fassungen.gleicheNummer(Fassungen.Beleg.von(a.ref()), Fassungen.Beleg.von(b.ref()));
    }

    private static boolean istAelter(DokumentRef a, DokumentRef b) {
        if (a.dokumentDatum != null && b.dokumentDatum != null && !a.dokumentDatum.isEqual(b.dokumentDatum)) {
            return a.dokumentDatum.isBefore(b.dokumentDatum);
        }
        return a.id < b.id;
    }

    private List<Paar> ohneGesperrte(List<Paar> paare) {
        if (paare.isEmpty()) {
            return paare;
        }
        Set<Long> ids = paare.stream().flatMap(p -> Stream.of(p.neu().ref().id, p.alt().ref().id))
                .collect(Collectors.toSet());
        Set<String> gesperrt = sperren.findeZwischen(ids).stream()
                .flatMap(s -> Stream.of(paar(s.getDokumentId(), s.getVerknuepftId()),
                        paar(s.getVerknuepftId(), s.getDokumentId()))).collect(Collectors.toSet());
        return paare.stream().filter(p -> !gesperrt.contains(paar(p.neu().ref().id, p.alt().ref().id))).toList();
    }

    /** Je alter AB nur die am besten passende neue; bei Gleichstand die zeitlich nächste. */
    private static Collection<Paar> besteJeAlter(List<Paar> paare) {
        Comparator<Paar> besser = Comparator.comparingInt((Paar p) -> p.indizien().punkte())
                .thenComparing(FassungsVorschlagService::abstand, Comparator.reverseOrder())
                .thenComparing(p -> p.neu().ref().id, Comparator.reverseOrder());
        return paare.stream().collect(Collectors.toMap(p -> p.alt().ref().id, p -> p,
                (a, b) -> besser.compare(a, b) >= 0 ? a : b)).values();
    }

    private static long abstand(Paar p) {
        LocalDate neu = p.neu().ref().dokumentDatum;
        LocalDate alt = p.alt().ref().dokumentDatum;
        return neu == null || alt == null ? Long.MAX_VALUE : ChronoUnit.DAYS.between(alt, neu);
    }

    private Map<String, List<FassungsVorschlag>> jeKette(Collection<Paar> paare) {
        Map<String, List<Paar>> jeKette = paare.stream().collect(Collectors.groupingBy(p -> p.neu().kette()));
        jeKette.replaceAll((id, liste) -> liste.stream().sorted(Comparator
                .comparingInt((Paar p) -> p.indizien().punkte()).reversed().thenComparing(p -> p.alt().ref().id))
                .limit(MAX_JE_KETTE).toList());
        Map<Long, List<AusgelesenePosition>> positionen = artikel.positionen(jeKette.values().stream()
                .flatMap(List::stream).flatMap(p -> Stream.of(p.neu().ref().id, p.alt().ref().id))
                .filter(Objects::nonNull).collect(Collectors.toSet()));
        Map<String, List<FassungsVorschlag>> ergebnis = new HashMap<>();
        jeKette.forEach((id, liste) -> ergebnis.put(id, liste.stream()
                .map(p -> new FassungsVorschlag(p.neu().ref(), p.alt().ref(),
                        FassungsUnterschiede.texte(stand(p.neu(), positionen), stand(p.alt(), positionen)),
                        p.indizien().gruende()))
                .toList()));
        return ergebnis;
    }

    private static Stand stand(Beleg beleg, Map<Long, List<AusgelesenePosition>> positionen) {
        return Stand.von(beleg.dokument(), positionen.get(beleg.ref().id));
    }

    private static String paar(Long a, Long b) {
        return a + ":" + b;
    }
}
