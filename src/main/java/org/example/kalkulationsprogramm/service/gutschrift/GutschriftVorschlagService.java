package org.example.kalkulationsprogramm.service.gutschrift;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Bestellung.AufteilungsZiel;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentenKette;
import org.example.kalkulationsprogramm.dto.Bestellung.GutschriftVorschlag;
import org.example.kalkulationsprogramm.dto.Bestellung.GutschriftVorschlag.GutschriftOption;
import org.example.kalkulationsprogramm.repository.LieferantDokumentVerknuepfungSperreRepository;
import org.example.kalkulationsprogramm.service.KettenVorschlagService;
import org.example.kalkulationsprogramm.service.LieferantDokumentAbgleich.Merkmalspeicher;
import org.example.kalkulationsprogramm.service.RechnungsVorschlagService;
import org.example.kalkulationsprogramm.service.bestelluebersicht.Dokumentbestand;
import org.example.kalkulationsprogramm.service.bestelluebersicht.KettenBau;
import org.example.kalkulationsprogramm.service.bestelluebersicht.KettenBereich;
import org.example.kalkulationsprogramm.service.gutschrift.GutschriftAufteilung.Beleg;
import org.example.kalkulationsprogramm.util.ProjektKennzeichen;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * Schlägt zu jeder offenen Gutschrift die passenden Rechnungen vor und gleich mit, wohin ihr Betrag geht. Es bleibt
 * beim Vorschlag: Zugeordnet wird erst, wenn jemand bestätigt ({@link GutschriftService}).
 *
 * <p>Bewertet wird mit denselben Merkmalen wie überall ({@link KettenVorschlagService#bewerte}).
 */
@Service
@RequiredArgsConstructor
public class GutschriftVorschlagService {

    /** So viele Rechnungen stehen höchstens zur Auswahl. */
    static final int MAX_OPTIONEN = 5;

    private final KettenVorschlagService bewertung;
    private final LieferantDokumentVerknuepfungSperreRepository sperren;
    private final GutschriftBelege belege;

    private record Treffer(LieferantDokument rechnung, boolean verbunden, boolean sicher, List<String> gruende) {
    }

    /** Eine offene Gutschrift mit ihren möglichen Rechnungen. */
    private record Suche(String ketteId, LieferantDokument gutschrift, List<LieferantDokument> verbundene,
            List<LieferantDokument> kandidaten) {
    }

    /** Je Kette ein Vorschlag für jede offene Gutschrift, auch wenn keine Rechnung passt. */
    public Map<String, List<GutschriftVorschlag>> suche(Collection<DokumentenKette> gezeigte, Dokumentbestand bestand,
            Merkmalspeicher speicher) {
        List<Suche> suchen = ohneGesperrte(gezeigte.stream().flatMap(k -> k.dokumente().stream()
                .filter(d -> d.typ == LieferantDokumentTyp.GUTSCHRIFT && KettenBereich.istOffen(d))
                .map(d -> suche(k.id(), bestand.nachId().get(d.id), bestand))).toList());

        Map<Long, List<Treffer>> treffer = new HashMap<>();
        suchen.forEach(s -> treffer.put(s.gutschrift().getId(), treffer(s, bestand, speicher)));
        Map<Long, Beleg> geladen = belege.lade(suchen.stream()
                .filter(s -> !treffer.get(s.gutschrift().getId()).isEmpty())
                .flatMap(s -> Stream.concat(Stream.of(s.gutschrift()),
                        treffer.get(s.gutschrift().getId()).stream().map(Treffer::rechnung))).toList());

        Map<String, List<GutschriftVorschlag>> ergebnis = new HashMap<>();
        for (Suche s : suchen) {
            var daten = s.gutschrift().getGeschaeftsdaten();
            ergebnis.computeIfAbsent(s.ketteId(), k -> new ArrayList<>()).add(new GutschriftVorschlag(
                    s.gutschrift().getId(), daten == null ? null : daten.getDokumentNummer(),
                    optionen(s.gutschrift(), treffer.get(s.gutschrift().getId()), geladen)));
        }
        return ergebnis;
    }

    private static Suche suche(String ketteId, LieferantDokument gutschrift, Dokumentbestand bestand) {
        List<LieferantDokument> verbundene = GutschriftKandidaten.verbundene(gutschrift);
        if (gutschrift.getGeschaeftsdaten() == null) {
            return new Suche(ketteId, gutschrift, List.of(), List.of());
        }
        if (!verbundene.isEmpty()) {
            return new Suche(ketteId, gutschrift, verbundene.stream().filter(r -> r.getGeschaeftsdaten() != null
                    && bestand.nachId().containsKey(r.getId())).toList(), List.of());
        }
        Long lieferantId = gutschrift.getLieferant() == null ? null : gutschrift.getLieferant().getId();
        return new Suche(ketteId, gutschrift, List.of(), bestand.rechnungenVon(lieferantId).stream()
                .filter(r -> GutschriftKandidaten.moeglich(gutschrift, r)).toList());
    }

    /** „Gehört nicht zu dieser Rechnung“ und von Hand Gelöstes nicht noch einmal vorschlagen; eine Abfrage für alle. */
    private List<Suche> ohneGesperrte(List<Suche> suchen) {
        List<Long> gutschriften = suchen.stream().filter(s -> !s.kandidaten().isEmpty())
                .map(s -> s.gutschrift().getId()).toList();
        if (gutschriften.isEmpty()) {
            return suchen;
        }
        Set<String> gesperrt = new HashSet<>();
        sperren.findeZuDokumenten(gutschriften).forEach(s -> {
            gesperrt.add(s.getDokumentId() + ":" + s.getVerknuepftId());
            gesperrt.add(s.getVerknuepftId() + ":" + s.getDokumentId());
        });
        return suchen.stream().map(s -> new Suche(s.ketteId(), s.gutschrift(), s.verbundene(), s.kandidaten().stream()
                .filter(r -> !gesperrt.contains(s.gutschrift().getId() + ":" + r.getId())).toList())).toList();
    }

    private List<Treffer> treffer(Suche s, Dokumentbestand bestand, Merkmalspeicher speicher) {
        if (!s.verbundene().isEmpty()) {
            return s.verbundene().stream().sorted(Comparator.comparing(LieferantDokument::getId)).limit(MAX_OPTIONEN)
                    .map(r -> verbunden(s.gutschrift(), r)).toList();
        }
        if (s.kandidaten().isEmpty()) {
            return List.of();
        }
        var bewertet = bewertung.bewerte(List.of(s.gutschrift()), s.kandidaten(),
                bestand.dokumenteVon(s.gutschrift().getLieferant().getId()), speicher);
        var passende = bewertet.stream()
                .filter(v -> v.trefferquote() >= RechnungsVorschlagService.MIN_QUOTE_KARTE).limit(MAX_OPTIONEN).toList();
        if (passende.isEmpty()) {
            // Kein Hinweis außer der Zeit: nur anbieten, wenn es gar keine Verwechslung geben kann
            var zeitnahe = bewertet.stream()
                    .filter(v -> GutschriftKandidaten.zeitnah(s.gutschrift(), v.dokument())).toList();
            passende = zeitnahe.size() == 1 ? zeitnahe : List.of();
        }
        return passende.stream().map(v -> new Treffer(v.dokument(), false, v.einschaetzung().sicher(),
                v.einschaetzung().gruende())).toList();
    }

    /** Bleibt immer zur Auswahl; „sicher“ nur, wenn alle Gutschriften zusammen in die Rechnung passen. */
    private static Treffer verbunden(LieferantDokument gutschrift, LieferantDokument rechnung) {
        String grund = "Schon mit dieser Rechnung verbunden";
        return GutschriftKandidaten.passtInDenRest(gutschrift, rechnung)
                ? new Treffer(rechnung, true, true, List.of(grund))
                : new Treffer(rechnung, true, false, List.of(grund, "Höher als der Rest der Rechnung"));
    }

    private static List<GutschriftOption> optionen(LieferantDokument gutschrift, List<Treffer> treffer,
            Map<Long, Beleg> geladen) {
        record Option(Treffer treffer, GutschriftAufteilung.Ergebnis ergebnis) {
            boolean koennteSicherSein() {
                return treffer.sicher() && !ergebnis.ziele().isEmpty();
            }
        }
        List<Option> optionen = treffer.stream().map(t -> new Option(t, GutschriftAufteilung.von(
                geladen.get(gutschrift.getId()), geladen.get(t.rechnung().getId())))).toList();
        boolean eindeutig = optionen.stream().filter(o -> o.treffer().sicher()).count() == 1;
        return optionen.stream().map(o -> new GutschriftOption(
                ref(geladen.get(o.treffer().rechnung().getId())), o.treffer().verbunden(),
                eindeutig && o.koennteSicherSein(), o.treffer().gruende(), o.ergebnis().art(),
                o.ergebnis().ziele().stream().map(GutschriftVorschlagService::alsDto).toList(),
                o.ergebnis().hinweis(), o.ergebnis().stand())).toList();
    }

    private static DokumentRef ref(Beleg rechnung) {
        DokumentRef ref = KettenBau.toDokumentRef(rechnung.dokument());
        ref.zugeordnet = !rechnung.anteile().isEmpty();
        return ref;
    }

    private static AufteilungsZiel alsDto(GutschriftAufteilung.Zielbetrag z) {
        var projekt = z.vorlage().getProjekt();
        var kostenstelle = z.vorlage().getKostenstelle();
        return new AufteilungsZiel(z.ziel().projektId(), projekt == null ? null : projekt.getBauvorhaben(),
                ProjektKennzeichen.auftragsnummer(projekt), ProjektKennzeichen.kunde(projekt),
                z.ziel().kostenstelleId(), kostenstelle == null ? null : kostenstelle.getBezeichnung(), z.betrag());
    }
}
