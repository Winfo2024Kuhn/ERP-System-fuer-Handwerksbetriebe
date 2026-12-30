package org.example.kalkulationsprogramm.service.bestelluebersicht;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentErsetzung;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentenKette;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich.Merkmalspeicher;
import org.example.kalkulationsprogramm.service.fassung.Fassungen;
import org.example.kalkulationsprogramm.service.fassung.FassungsKennzeichen;
import org.example.kalkulationsprogramm.service.fassung.FassungsVorschlagService;
import org.example.kalkulationsprogramm.service.gutschrift.GutschriftVorschlagService;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Was die Bestellübersicht zu ihren Ketten noch sagt: welche Fassung überholt ist, ob eine Auftragsbestätigung eine
 * ältere ersetzt und zu welcher Rechnung eine Gutschrift gehört.
 */
@Component
@RequiredArgsConstructor
public class KettenHinweise {

    private final FassungsKennzeichen kennzeichen;
    private final FassungsVorschlagService fassungen;
    private final GutschriftVorschlagService gutschriften;

    /** Trägt die überholten Fassungen ein und liefert die bisherigen Antworten auf „Neue Version?“. */
    public List<LieferantDokumentErsetzung> trageFassungenEin(Collection<DokumentenKette> ketten) {
        return kennzeichen.trageEin(ketten);
    }

    /** Überholte Fassungen zählen beim Bewerten nicht mehr selbst; nennt jemand ihre Nummer, gilt das für die neue. */
    public static void merkeUeberholte(Collection<DokumentenKette> ketten, Map<Long, LieferantDokument> nachId,
            Merkmalspeicher speicher) {
        for (DokumentenKette kette : ketten) {
            Map<Long, Fassungen.Nachfolger> nachfolger = new HashMap<>();
            kette.dokumente().stream().filter(d -> d.ersetztDurchId != null).forEach(d -> nachfolger.put(d.id,
                    new Fassungen.Nachfolger(d.ersetztDurchId, d.ersetzungBestaetigt)));
            nachfolger.keySet().forEach(id ->
                    speicher.ueberholt(nachId.get(id), Fassungen.geltende(id, nachfolger)));
        }
    }

    public List<DokumentenKette> mitFassungsVorschlaegen(List<DokumentenKette> gezeigte,
            FassungsVorschlagService.Umfeld umfeld) {
        var fragen = fassungen.suche(gezeigte, umfeld);
        return gezeigte.stream().map(k -> fragen.containsKey(k.id())
                ? k.mitFassungsVorschlaegen(fragen.get(k.id())) : k).toList();
    }

    public List<DokumentenKette> mitGutschriftVorschlaegen(List<DokumentenKette> gezeigte, Dokumentbestand bestand,
            Merkmalspeicher speicher) {
        var vorschlaege = gutschriften.suche(gezeigte, bestand, speicher);
        return gezeigte.stream().map(k -> vorschlaege.containsKey(k.id())
                ? k.mitGutschriftVorschlaegen(vorschlaege.get(k.id())) : k).toList();
    }

    /** Alle Belege, die eine Kette zeigt: ihre eigenen und die in den Vorschlägen. */
    public static Stream<DokumentRef> gezeigteBelege(DokumentenKette kette) {
        return Stream.of(kette.dokumente().stream(),
                Stream.ofNullable(kette.rechnungsVorschlag()).map(v -> v.rechnung()),
                kette.fassungsVorschlaege().stream().flatMap(v -> Stream.of(v.neu(), v.alt())),
                kette.gutschriftVorschlaege().stream().flatMap(v -> v.optionen().stream()).map(o -> o.rechnung()))
                .flatMap(s -> s);
    }
}
