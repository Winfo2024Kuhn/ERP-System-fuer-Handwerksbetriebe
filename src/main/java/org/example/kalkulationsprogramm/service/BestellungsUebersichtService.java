package org.example.kalkulationsprogramm.service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.example.kalkulationsprogramm.domain.LieferantDokument;
import org.example.kalkulationsprogramm.domain.LieferantDokumentTyp;
import org.example.kalkulationsprogramm.dto.Bestellung.BestellungsUebersichtDto;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentRef;
import org.example.kalkulationsprogramm.dto.Bestellung.DokumentenKette;
import org.example.kalkulationsprogramm.dto.Bestellung.KettenVorschlagDto;
import org.example.kalkulationsprogramm.dto.Bestellung.RechnungsVorschlagDto;
import org.example.kalkulationsprogramm.repository.LieferantDokumentProjektAnteilRepository;
import org.example.kalkulationsprogramm.repository.LieferantDokumentRepository;
import org.example.kalkulationsprogramm.service.bestelluebersicht.BestellungsKettenSuche;
import org.example.kalkulationsprogramm.service.bestelluebersicht.KettenBau;
import org.example.kalkulationsprogramm.service.bestelluebersicht.KettenBereich;
import org.example.kalkulationsprogramm.service.bestelluebersicht.PositionenZaehler;
import org.springframework.stereotype.Service;

import lombok.RequiredArgsConstructor;

/**
 * Baut die Bestellübersicht aus den Lieferanten-Dokumenten und sucht passende
 * Rechnungen zu laufenden Bestellungen.
 *
 * <p>Gruppiert die Dokumenten-Ketten nach Status:
 * <ul>
 *   <li>Offene Anfragen (nur Anfrage, keine Folgedokumente)</li>
 *   <li>Laufende Bestellungen (AB oder Lieferschein vorhanden, keine Rechnung)</li>
 *   <li>Abgeschlossen (Rechnung vorhanden, noch nicht zugeordnet)</li>
 * </ul>
 * Fertige und abgelegte Ketten ({@link KettenBereich#VERGANGEN}) liefert
 * {@link org.example.kalkulationsprogramm.service.bestelluebersicht.VergangeneBestellungenService}.
 *
 * <p>Ketten entstehen aus ALLEN Dokumenten, auch abgelegten ({@code ausgeblendet}):
 * Ohne eine abgelegte Rechnung stünde ihr Lieferschein dauerhaft unter „Rechnung fehlt“.
 *
 * <p>Ohne eigene Transaktion: Die Verknüpfungen ({@code verknuepfteDokumente},
 * {@code verknuepftVon}) laden lazy nach und brauchen den offenen EntityManager
 * des Web-Requests ({@code OpenEntityManagerInViewConfig}). Wer den Service
 * außerhalb eines Requests aufruft (Scheduler, Hintergrundjob), braucht dafür
 * eine eigene Transaktion.
 */
@Service
@RequiredArgsConstructor
public class BestellungsUebersichtService {

    /** Kartenvorschlag: nur Rechnungen von so vielen Tagen vor … */
    static final int KARTE_TAGE_VORHER = 30;
    /** … bis so vielen Tagen nach einem Bestelldokument. */
    static final int KARTE_TAGE_NACHHER = 180;
    /** Die Suchfenster zeigen höchstens so viele Vorschläge (beste zuerst). */
    static final int MAX_VORSCHLAEGE = 200;
    /**
     * „Dokument zur Kette hinzufügen“: nur Dokumente bis so viele Tage um ein
     * Kettenglied (Angebote liegen oft Monate vor der AB).
     */
    static final int SUCHE_TAGE = 365;

    private final LieferantDokumentRepository dokumentRepository;
    private final LieferantDokumentProjektAnteilRepository projektAnteilRepository;
    private final RechnungsVorschlagService rechnungsVorschlagService;
    private final KettenVorschlagService kettenVorschlagService;
    private final PositionenZaehler positionenZaehler;

    /**
     * Alle Dokumenten-Ketten gruppiert nach Status, neueste zuerst. Jede laufende
     * Bestellung bekommt die wahrscheinlichste Rechnung als Vorschlag.
     *
     * @param sichtbareTypen Dokumenttypen, die der Aufrufer laut Abteilungsrechten sehen
     *                       darf; andere Dokumente tauchen weder in Ketten noch in
     *                       Vorschlägen auf
     */
    public BestellungsUebersichtDto ladeUebersicht(Set<LieferantDokumentTyp> sichtbareTypen) {
        return ladeUebersicht(sichtbareTypen, Integer.MAX_VALUE, null);
    }

    /**
     * Wie {@link #ladeUebersicht(Set)}, aber je Gruppe nur die {@code anzahl} neuesten Ketten
     * (Seite „Bestellungen“: „Mehr laden“). Die Suche gilt für alle Ketten, auch die nicht
     * geladenen. Rechnungsvorschläge – der teure Teil – nur für die ausgelieferten Ketten.
     *
     * @param anzahl höchstens so viele Ketten je Gruppe (mindestens 1)
     * @param suche  Suchwörter, {@code null}/leer = alle
     */
    public BestellungsUebersichtDto ladeUebersicht(Set<LieferantDokumentTyp> sichtbareTypen, int anzahl, String suche) {
        int max = Math.max(anzahl, 1);
        Dokumentbestand bestand = ladeDokumente(sichtbareTypen);
        BestellungsUebersichtDto alle = gruppiereKetten(bestand);
        List<DokumentenKette> offen = gefiltert(alle.offeneAnfragen(), suche);
        List<DokumentenKette> laufend = gefiltert(alle.laufendeBestellungen(), suche);
        List<DokumentenKette> abgeschlossen = gefiltert(alle.abgeschlossen(), suche);
        LocalDate heute = LocalDate.now();
        // Angebote und laufende Bestellungen zeigt die Seite getrennt nach aktuell und alt (alt =
        // eingeklappt bzw. „Seit über 2 Monaten keine Rechnung“). Beide Teile je für sich kürzen –
        // sonst kämen die alten, die nach Datum ganz hinten stehen, erst nach vielen „Mehr laden“.
        List<DokumentenKette> offenGekuerzt = jeAlterGekuerzt(offen, max, heute);
        List<DokumentenKette> laufendGekuerzt = jeAlterGekuerzt(laufend, max, heute);
        var gesamt = new BestellungsUebersichtDto.Gesamt(offen.size(), anzahlAktuell(offen, heute),
                laufend.size(), anzahlAktuell(laufend, heute), abgeschlossen.size());

        // Das Umfeld aller gezeigten Bestellungen auf einmal vormerken – sonst eine Abfrage je Lieferant
        var speicher = rechnungsVorschlagService.neuerSpeicher(laufendGekuerzt.stream()
                .map(DokumentenKette::lieferantId).filter(Objects::nonNull).distinct()
                .flatMap(id -> bestand.dokumenteVon(id).stream()).toList());
        List<DokumentenKette> laufendMitVorschlag = laufendGekuerzt.stream()
                .map(kette -> kette.mitVorschlag(besterVorschlag(kette, bestand, speicher)))
                .toList();
        List<DokumentenKette> abgeschlossenGekuerzt = gekuerzt(abgeschlossen, max);
        positionenZaehler.trageEin(Stream.of(offenGekuerzt, laufendMitVorschlag, abgeschlossenGekuerzt)
                .flatMap(List::stream).flatMap(BestellungsUebersichtService::gezeigteBelege).toList());
        return new BestellungsUebersichtDto(offenGekuerzt, laufendMitVorschlag, abgeschlossenGekuerzt, gesamt);
    }

    /** Die Belege der Kette und die vorgeschlagene Rechnung. */
    private static Stream<DokumentRef> gezeigteBelege(DokumentenKette kette) {
        return kette.rechnungsVorschlag() == null ? kette.dokumente().stream()
                : Stream.concat(kette.dokumente().stream(), Stream.of(kette.rechnungsVorschlag().rechnung()));
    }

    private static int anzahlAktuell(List<DokumentenKette> ketten, LocalDate heute) {
        return (int) ketten.stream().filter(k -> !BestellungsKettenSuche.istAlt(k, heute)).count();
    }

    /** Die {@code max} neuesten aktuellen und die {@code max} neuesten alten Ketten, Reihenfolge bleibt. */
    private static List<DokumentenKette> jeAlterGekuerzt(List<DokumentenKette> ketten, int max, LocalDate heute) {
        int aktuell = 0;
        int alt = 0;
        List<DokumentenKette> ergebnis = new ArrayList<>();
        for (DokumentenKette kette : ketten) {
            if (BestellungsKettenSuche.istAlt(kette, heute) ? alt++ < max : aktuell++ < max) {
                ergebnis.add(kette);
            }
        }
        return ergebnis;
    }

    private static List<DokumentenKette> gefiltert(List<DokumentenKette> ketten, String suche) {
        if (suche == null || suche.isBlank()) {
            return ketten;
        }
        return ketten.stream().filter(k -> BestellungsKettenSuche.passt(k, suche)).toList();
    }

    private static List<DokumentenKette> gekuerzt(List<DokumentenKette> ketten, int max) {
        return ketten.size() <= max ? ketten : List.copyOf(ketten.subList(0, max));
    }

    /**
     * Dokumente aller Arten, bewertet gegen eine Kette – beste zuerst. Für das
     * Fenster „Dokument zur Kette hinzufügen“ (Werkstoffzeugnis, Lieferschein,
     * Rechnung … nachträglich zuordnen).
     *
     * <p>Kandidaten sind alle Dokumente desselben Lieferanten, die sich direkt an ein
     * Dokument der Kette hängen lassen – auch ausgeblendete und schon anderswo
     * verknüpfte. Die Kette selbst fehlt.
     *
     * @param dokumentIds     Dokumente der Kette; die übrigen Kettenglieder sammelt der Service
     *                        selbst. Ein einzelnes Dokument ist eine Kette aus einem Glied.
     * @param alleLieferanten auch Dokumente anderer Lieferanten
     * @param typ             nur diese Art, {@code null} = alle
     * @param sichtbareTypen  Dokumenttypen, die der Aufrufer sehen darf
     * @return leer, wenn keine der IDs zu einem sichtbaren Dokument gehört
     */
    public Optional<List<KettenVorschlagDto>> kettenVorschlaege(List<Long> dokumentIds, boolean alleLieferanten,
            LieferantDokumentTyp typ, Set<LieferantDokumentTyp> sichtbareTypen) {
        Dokumentbestand bestand = ladeDokumente(sichtbareTypen);
        List<LieferantDokument> start = dokumentIds.stream()
                .map(bestand.nachId()::get)
                .filter(Objects::nonNull)
                .toList();
        if (start.isEmpty()) {
            return Optional.empty();
        }
        Set<Long> kettenIds = new HashSet<>();
        start.forEach(d -> collectKettenIds(d, kettenIds));
        List<LieferantDokument> kette = kettenIds.stream()
                .map(bestand.nachId()::get)
                .filter(Objects::nonNull)
                .toList();
        Long lieferantId = start.stream()
                .map(d -> d.getLieferant() != null ? d.getLieferant().getId() : null)
                .filter(Objects::nonNull)
                .findFirst().orElse(null);
        Set<LieferantDokumentTyp> kettenTypen = kette.stream().map(LieferantDokument::getTyp)
                .collect(Collectors.toSet());
        List<LocalDate> kettenDaten = kette.stream()
                .map(d -> d.getGeschaeftsdaten() != null ? d.getGeschaeftsdaten().getDokumentDatum() : null)
                .filter(Objects::nonNull)
                .toList();
        // Vor dem teuren Bewerten aussieben: nur Arten, die an ein Kettenglied passen,
        // und nur aus dem Zeitfenster – sonst wüchse die Suche mit jedem Jahr.
        List<LieferantDokument> kandidaten = (alleLieferanten ? bestand.alle() : bestand.dokumenteVon(lieferantId))
                .stream()
                .filter(d -> !kettenIds.contains(d.getId()))
                .filter(d -> typ == null || d.getTyp() == typ)
                .filter(d -> passtZuEinerArt(d.getTyp(), kettenTypen))
                .filter(d -> imSuchFenster(d, kettenDaten))
                .toList();
        var vorschlaege = kettenVorschlagService.bewerte(kette, kandidaten,
                lieferantId != null ? bestand.dokumenteVon(lieferantId) : null, kettenVorschlagService.neuerSpeicher());
        int anzahl = Math.min(vorschlaege.size(), MAX_VORSCHLAEGE);
        List<KettenVorschlagDto> liste = new ArrayList<>(anzahl);
        for (int i = 0; i < anzahl; i++) {
            int quote = vorschlaege.get(i).trefferquote();
            boolean gleichauf = (i > 0 && vorschlaege.get(i - 1).trefferquote() == quote)
                    || (i + 1 < vorschlaege.size() && vorschlaege.get(i + 1).trefferquote() == quote);
            liste.add(toKettenVorschlagDto(vorschlaege.get(i), !gleichauf, bestand.sichtbar()));
        }
        return Optional.of(liste);
    }

    /** Lässt sich ein Dokument dieser Art direkt an eines der Kettenglieder hängen? */
    private static boolean passtZuEinerArt(LieferantDokumentTyp typ, Set<LieferantDokumentTyp> kettenTypen) {
        if (!KettenVorschlagService.KETTEN_TYPEN.contains(typ)) {
            return false;
        }
        List<LieferantDokumentTyp> vorgaenger = LieferantDokumentAbgleich.vorgaengerTypen(typ);
        return kettenTypen.stream().anyMatch(k -> vorgaenger.contains(k)
                || LieferantDokumentAbgleich.vorgaengerTypen(k).contains(typ));
    }

    /**
     * Dokument liegt höchstens {@link #SUCHE_TAGE} Tage von einem Kettenglied entfernt.
     * Ohne Datum (Dokument oder Kette) bleibt es im Rennen.
     */
    static boolean imSuchFenster(LieferantDokument dokument, List<LocalDate> kettenDaten) {
        LocalDate datum = dokument.getGeschaeftsdaten() != null ? dokument.getGeschaeftsdaten().getDokumentDatum() : null;
        if (datum == null || kettenDaten.isEmpty()) {
            return true;
        }
        return kettenDaten.stream().anyMatch(k -> !datum.isBefore(k.minusDays(SUCHE_TAGE))
                && !datum.isAfter(k.plusDays(SUCHE_TAGE)));
    }

    private static KettenVorschlagDto toKettenVorschlagDto(KettenVorschlagService.Vorschlag v, boolean eindeutig,
            Set<LieferantDokumentTyp> sichtbar) {
        LieferantDokument kettenDokument = v.kettenDokument();
        var kettenDaten = kettenDokument.getGeschaeftsdaten();
        return new KettenVorschlagDto(
                KettenBau.toDokumentRef(v.dokument()),
                v.dokument().getLieferant() != null ? v.dokument().getLieferant().getLieferantenname() : null,
                kettenDokument.getId(),
                kettenDokument.getTyp(),
                kettenDaten != null ? kettenDaten.getDokumentNummer() : null,
                v.trefferquote(),
                v.einschaetzung().sicher(),
                eindeutig,
                v.einschaetzung().gruende(),
                KettenVorschlagService.gehoertSchonZu(v.dokument(), sichtbar));
    }

    private RechnungsVorschlagDto besterVorschlag(DokumentenKette kette, Dokumentbestand bestand,
            LieferantDokumentAbgleich.Merkmalspeicher speicher) {
        List<LieferantDokument> bestellDokumente = kette.dokumente().stream()
                .map(ref -> bestand.nachId().get(ref.id))
                .filter(Objects::nonNull)
                .toList();
        // Auf der Karte nur Rechnungen desselben Lieferanten (auch ausgeblendete): hält
        // die Übersicht schnell. Fremde Lieferanten zeigt das Fenster „Dokument zur Kette hinzufügen“.
        if (kette.lieferantId() == null) {
            return null;
        }
        Set<Long> kettenIds = kette.dokumente().stream().map(d -> d.id).collect(Collectors.toSet());
        List<LocalDate> bestellDaten = bestellDokumente.stream()
                .filter(RechnungsVorschlagService::istBestellDokument)
                .map(d -> d.getGeschaeftsdaten() != null ? d.getGeschaeftsdaten().getDokumentDatum() : null)
                .filter(Objects::nonNull)
                .toList();
        // Nur Rechnungen im Zeitfenster bewerten – sonst wächst die Übersicht mit jedem Jahr.
        List<LieferantDokument> kandidaten = bestand.rechnungenVon(kette.lieferantId()).stream()
                .filter(r -> !kettenIds.contains(r.getId()))
                .filter(r -> imKartenFenster(r, bestellDaten))
                .toList();
        return rechnungsVorschlagService.besterVorschlag(bestellDokumente, kandidaten,
                        bestand.dokumenteVon(kette.lieferantId()), speicher)
                .map(b -> toVorschlagDto(b.vorschlag(), b.eindeutig(), bestand.sichtbar()))
                .orElse(null);
    }

    /**
     * Rechnung liegt höchstens {@link #KARTE_TAGE_VORHER} Tage vor bzw.
     * {@link #KARTE_TAGE_NACHHER} Tage nach einem Bestelldokument der Kette. Ohne
     * Datum (Rechnung oder Bestellung) bleibt sie im Rennen.
     */
    public static boolean imKartenFenster(LieferantDokument rechnung, List<LocalDate> bestellDaten) {
        LocalDate datum = rechnung.getGeschaeftsdaten() != null ? rechnung.getGeschaeftsdaten().getDokumentDatum() : null;
        if (datum == null || bestellDaten.isEmpty()) {
            return true;
        }
        return bestellDaten.stream().anyMatch(b -> !datum.isBefore(b.minusDays(KARTE_TAGE_VORHER))
                && !datum.isAfter(b.plusDays(KARTE_TAGE_NACHHER)));
    }

    private static RechnungsVorschlagDto toVorschlagDto(RechnungsVorschlagService.Vorschlag v, boolean eindeutig,
            Set<LieferantDokumentTyp> sichtbar) {
        LieferantDokument bestellung = v.bestellDokument();
        var bestellDaten = bestellung.getGeschaeftsdaten();
        return new RechnungsVorschlagDto(
                KettenBau.toDokumentRef(v.rechnung()),
                v.rechnung().getLieferant() != null ? v.rechnung().getLieferant().getLieferantenname() : null,
                bestellung.getId(),
                bestellung.getTyp(),
                bestellDaten != null ? bestellDaten.getDokumentNummer() : null,
                v.trefferquote(),
                v.einschaetzung().sicher(),
                eindeutig,
                v.einschaetzung().gruende(),
                RechnungsVorschlagService.gehoertSchonZu(v.rechnung(), sichtbar));
    }

    /**
     * Alle Lieferanten-Dokumente, einmal geladen und für die Vorschläge sortiert.
     *
     * @param nachId              alle Dokumente nach ID (auch ausgeblendete)
     * @param dokumenteJeLieferant alle Dokumente je Lieferant – das Umfeld, an dem
     *                             sich Kundennummern von Auftragsnummern unterscheiden
     * @param sichtbar             Dokumenttypen, die der Aufrufer sehen darf
     */
    private record Dokumentbestand(List<LieferantDokument> alle, Map<Long, LieferantDokument> nachId,
            Map<Long, List<LieferantDokument>> dokumenteJeLieferant,
            Set<LieferantDokumentTyp> sichtbar) {

        List<LieferantDokument> dokumenteVon(Long lieferantId) {
            return lieferantId == null ? List.of() : dokumenteJeLieferant.getOrDefault(lieferantId, List.of());
        }

        List<LieferantDokument> rechnungenVon(Long lieferantId) {
            return dokumenteVon(lieferantId).stream()
                    .filter(d -> d.getTyp() == LieferantDokumentTyp.RECHNUNG)
                    .toList();
        }
    }

    private Dokumentbestand ladeDokumente(Set<LieferantDokumentTyp> sichtbareTypen) {
        List<LieferantDokument> alle = dokumentRepository.findAll().stream()
                .filter(d -> sichtbareTypen.contains(d.getTyp()))
                .toList();
        Map<Long, LieferantDokument> nachId = new HashMap<>();
        Map<Long, List<LieferantDokument>> jeLieferant = new HashMap<>();
        for (LieferantDokument d : alle) {
            nachId.put(d.getId(), d);
            if (d.getLieferant() != null && d.getLieferant().getId() != null) {
                jeLieferant.computeIfAbsent(d.getLieferant().getId(), k -> new ArrayList<>()).add(d);
            }
        }
        return new Dokumentbestand(alle, nachId, jeLieferant, sichtbareTypen);
    }

    /** Die Ketten des Bestands, nach Status gruppiert und neueste zuerst – noch ohne Vorschläge. */
    private BestellungsUebersichtDto gruppiereKetten(Dokumentbestand bestand) {
        // IDs aller bereits zugeordneten Dokumente
        Set<Long> zugeordneteDokumentIds = projektAnteilRepository.findAll().stream()
                .map(a -> a.getDokument().getId())
                .collect(Collectors.toSet());

        // Ketten aus ALLEN Dokumenten: Die abgelegte (ausgeblendete) Rechnung gehört
        // zu ihrem Lieferschein, sonst stünde der ewig unter „Rechnung fehlt“.
        List<DokumentenKette> alleKetten = KettenBau.buildKetten(bestand.alle());

        List<DokumentenKette> offeneAnfragen = new ArrayList<>();
        List<DokumentenKette> laufendeBestellungen = new ArrayList<>();
        List<DokumentenKette> abgeschlossen = new ArrayList<>();

        for (DokumentenKette kette : alleKetten) {
            // Status je Dokument: Bei mehreren Rechnungen (Teilrechnungen) zeigt die
            // Oberfläche, welche noch offen ist, und ordnet jede einzeln zu.
            kette.dokumente().forEach(d -> d.zugeordnet = zugeordneteDokumentIds.contains(d.id));
            switch (KettenBereich.von(kette.dokumente())) {
                case RECHNUNG_ZUORDNEN -> abgeschlossen.add(kette);
                case LAUFEND -> laufendeBestellungen.add(kette);
                case ANFRAGE -> offeneAnfragen.add(kette);
                case VERGANGEN, KEINE -> { /* Vergangene zeigt VergangeneBestellungenService, der Rest gehört nicht her */ }
            }
        }

        offeneAnfragen.sort(KettenBau.NEUESTE_ZUERST);
        laufendeBestellungen.sort(KettenBau.NEUESTE_ZUERST);
        abgeschlossen.sort(KettenBau.NEUESTE_ZUERST);
        return new BestellungsUebersichtDto(
                offeneAnfragen, laufendeBestellungen, abgeschlossen);
    }

    private static void collectKettenIds(LieferantDokument start, Set<Long> collected) {
        LieferantDokumentKette.sammle(start).forEach(d -> collected.add(d.getId()));
    }
}
