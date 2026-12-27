package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.config.TelefonKonfiguration;
import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Langzeitkrankmeldung;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungStatus;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.dto.Langzeitkrankmeldung.UrlaubInKrankheitDto;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Urlaub während einer Krankheit: Mit Attest zählen die Tage nicht als Urlaub (§ 9 BUrlG). Der Urlaubstag wird zum
 * Krankheitstag und merkt sich, was er war; der Resturlaub steigt dadurch von selbst, denn das Urlaubskonto zählt nur
 * Urlaubstage. Fällt die Krankheit weg, wird daraus wieder der Urlaubstag. Gilt für lange Krankheiten und für
 * Krankheitsanträge. Läuft in der Transaktion des Aufrufers; ob ein Monat abgeschlossen ist, prüft der Aufrufer.
 */
@Component
@RequiredArgsConstructor
public class UrlaubBeiKrankheit {

    private static final String ATTEST_FEHLT = "In diesem Zeitraum liegen Urlaubstage. Bitte erst angeben, ob ein Attest vorliegt.";
    /** Notizen sieht auch der Mitarbeiter am Handy: nichts von langer Krankheit oder Attest, kein „halb“ (zählt als halber Tag). */
    private static final String NOTIZ = "Krankheit statt Urlaub";

    private final AbwesenheitRepository tage;
    private final Krankheitsstunden krankheitsstunden;
    private final KrankheitstagZuordnung zuordnung;
    private final FestgeschriebeneMonate monate;
    private final Clock clock;

    // ==================== Lesen ====================

    /** Urlaubstage im Zeitraum, an denen der Mitarbeiter laut Meldung krank ist (ohne Wiedereingliederung). */
    List<Abwesenheit> urlaubIn(Langzeitkrankmeldung meldung, LocalDate von, LocalDate bis) {
        return urlaub(meldung.getMitarbeiter().getId(), von, bis).stream()
                .filter(u -> PhasenVerlauf.istKrankheitstag(meldung, u.getDatum())).toList();
    }

    /** Je laufender Meldung ohne bestätigtes Attest die Urlaubstage bis heute; Meldungen ohne solche Tage fehlen. Eine Abfrage. */
    public Map<Long, UrlaubInKrankheitDto> wartetAufAttest(Collection<Langzeitkrankmeldung> meldungen) {
        LocalDate heute = LocalDate.now(clock.withZone(TelefonKonfiguration.ZEITZONE));
        List<Langzeitkrankmeldung> offen = meldungen.stream().filter(m -> m.getStatus() == LangzeitkrankmeldungStatus.LAUFEND
                && m.getAttestBestaetigtAm() == null && !m.getBeginn().isAfter(heute)).toList();
        if (offen.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<LocalDate>> urlaub = urlaubJeMitarbeiter(offen.stream().map(m -> m.getMitarbeiter().getId()).collect(Collectors.toSet()),
                offen.stream().map(Langzeitkrankmeldung::getBeginn).min(LocalDate::compareTo).orElseThrow(), heute);
        Map<Long, UrlaubInKrankheitDto> ergebnis = new HashMap<>();
        for (Langzeitkrankmeldung m : offen) {
            List<LocalDate> drin = urlaub.getOrDefault(m.getMitarbeiter().getId(), List.of()).stream()
                    .filter(t -> PhasenVerlauf.istKrankheitstag(m, t)).toList();
            if (!drin.isEmpty()) {
                ergebnis.put(m.getId(), new UrlaubInKrankheitDto(drin.size(), drin.getFirst(), drin.getLast()));
            }
        }
        return ergebnis;
    }

    /** Urlaubstage im Zeitraum offener Krankheitsanträge je Antrag, für die Frage nach dem Attest. Höchstens eine Abfrage. */
    public Map<Long, Integer> urlaubstageJeAntrag(Collection<Urlaubsantrag> antraege) {
        List<Urlaubsantrag> krank = antraege.stream()
                .filter(a -> a.getTyp() == Urlaubsantrag.Typ.KRANKHEIT && a.getStatus() == Urlaubsantrag.Status.OFFEN).toList();
        if (krank.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<LocalDate>> urlaub = urlaubJeMitarbeiter(krank.stream().map(a -> a.getMitarbeiter().getId()).collect(Collectors.toSet()),
                krank.stream().map(Urlaubsantrag::getVonDatum).min(LocalDate::compareTo).orElseThrow(),
                krank.stream().map(Urlaubsantrag::getBisDatum).max(LocalDate::compareTo).orElseThrow());
        return krank.stream().collect(Collectors.toMap(Urlaubsantrag::getId, a -> (int) urlaub
                .getOrDefault(a.getMitarbeiter().getId(), List.of()).stream()
                .filter(t -> !t.isBefore(a.getVonDatum()) && !t.isAfter(a.getBisDatum())).count()));
    }

    // ==================== Antrag genehmigen ====================

    /**
     * Vor dem Buchen eines Antrags: Welche seiner Tage noch zu buchen sind. Bei Krankheit über genehmigtem Urlaub
     * entscheidet das Attest: Mit Attest werden die Urlaubstage hier zu Krankheitstagen, ohne bleiben sie Urlaub.
     * Alle anderen Anträge lassen Tage aus, die das Programm schon wegen langer Krankheit eingetragen hat. Der Aufrufer
     * hat den Mitarbeiter gesperrt.
     *
     * @param attest {@code null} = noch nicht beantwortet
     * @throws UngueltigeEingabeException Urlaub liegt im Zeitraum, aber die Antwort fehlt
     */
    public List<LocalDate> nochZuBuchen(Urlaubsantrag antrag, List<LocalDate> buchungstage, Boolean attest) {
        Long mitarbeiterId = antrag.getMitarbeiter().getId();
        Set<LocalDate> belegt;
        if (antrag.getTyp() == Urlaubsantrag.Typ.KRANKHEIT) {
            List<Abwesenheit> urlaub = urlaub(mitarbeiterId, antrag.getVonDatum(), antrag.getBisDatum());
            if (!urlaub.isEmpty() && attest == null) {
                throw new UngueltigeEingabeException(ATTEST_FEHLT);
            }
            if (Boolean.TRUE.equals(attest)) {
                macheZuKrankheit(mitarbeiterId, urlaub, antrag);
            }
            belegt = urlaub.stream().filter(u -> u.getTyp() == AbwesenheitsTyp.URLAUB).map(Abwesenheit::getDatum).collect(Collectors.toSet());
        } else {
            belegt = tage.findByMitarbeiterIdAndTypAndDatumBetween(mitarbeiterId, AbwesenheitsTyp.KRANKHEIT, antrag.getVonDatum(),
                    antrag.getBisDatum()).stream().filter(Abwesenheit::isAutomatisch).map(Abwesenheit::getDatum).collect(Collectors.toSet());
        }
        return buchungstage.stream().filter(t -> !belegt.contains(t)).toList();
    }

    /**
     * Storno eines Antrags: Wo er Urlaub ersetzt hat, steht der Tag wieder da wie vorher. Hat eine lange Krankheit an
     * einem seiner Krankheitstage Urlaub ersetzt, bleibt der Tag krank und gehört nur noch zu ihr. Beides hängt danach
     * nicht mehr am Antrag, dessen übrige Tage der Aufrufer löscht.
     *
     * @return alle Tage, die der Antrag damit freigibt
     */
    Set<LocalDate> stelleUrlaubWiederHer(Urlaubsantrag antrag) {
        Set<LocalDate> frei = new TreeSet<>();
        for (Abwesenheit tag : tage.findByErsetztDurchAntragId(antrag.getId())) {
            frei.add(tag.getDatum());
            nimmZurueck(tag);
        }
        for (Abwesenheit tag : tage.findByUrlaubsantragId(antrag.getId())) {
            if (tag.isErsetztWegenLangerKrankheit()) {
                tag.setUrlaubsantrag(null);
                tag.setAutomatisch(true);
                tag.setKrankheitsstundenVorher(null);
                tag.setKrankheitsnotizVorher(null);
            } else {
                frei.add(tag.getDatum());
            }
        }
        tage.flush();
        return frei;
    }

    // ==================== Tag für Tag ====================

    /**
     * Urlaubstage werden Krankheitstage mit vollem Tagessoll (abzüglich gearbeiteter Stunden). Voll gearbeitete Tage
     * bleiben, wie sie sind, ebenso Tage, an denen schon einmal Urlaub ersetzt wurde: Den neuen hat das Büro danach
     * bewusst gebucht, und der alte Stand ginge sonst verloren.
     *
     * @param krankheitsantrag Antrag, zu dem die Tage danach gehören; {@code null} = lange Krankheit
     */
    void macheZuKrankheit(Long mitarbeiterId, List<Abwesenheit> urlaub, Urlaubsantrag krankheitsantrag) {
        if (urlaub.isEmpty()) {
            return;
        }
        LocalDate von = urlaub.getFirst().getDatum();
        LocalDate bis = urlaub.getLast().getDatum();
        Map<LocalDate, Krankheitsstunden.Luecke> luecken = krankheitsstunden.luecken(mitarbeiterId, von, bis);
        Map<LocalDate, Abwesenheit> schonKrank = tage.findByMitarbeiterIdAndTypAndDatumBetween(mitarbeiterId, AbwesenheitsTyp.KRANKHEIT, von, bis)
                .stream().collect(Collectors.toMap(Abwesenheit::getDatum, Function.identity()));
        List<Abwesenheit> krank = new ArrayList<>();
        for (Abwesenheit u : urlaub) {
            Krankheitsstunden.Luecke luecke = luecken.get(u.getDatum());
            Abwesenheit vorhanden = schonKrank.get(u.getDatum());
            if (luecke == null || (vorhanden != null && vorhanden.getErsetzteUrlaubsstunden() != null)) {
                continue;
            }
            Abwesenheit tag = vorhanden != null ? vorhanden : u;
            tag.setErsetzteUrlaubsstunden(u.getStunden());
            tag.setErsetzteUrlaubsnotiz(u.getNotiz());
            tag.setErsetzterUrlaubsantrag(u.getUrlaubsantrag());
            tag.setErsetztWegenLangerKrankheit(krankheitsantrag == null);
            tag.setErsetztDurchAntrag(krankheitsantrag);
            if (vorhanden != null) {
                // Halb krank, halb Urlaub: ein Krankheitstag bleibt, der Urlaub geht darin auf.
                tag.setKrankheitsstundenVorher(tag.getStunden());
                tag.setKrankheitsnotizVorher(tag.getNotiz());
                tag.setStunden(tag.getStunden().max(luecke.stunden()));
                tage.delete(u);
            } else {
                tag.setTyp(AbwesenheitsTyp.KRANKHEIT);
                tag.setUrlaubsantrag(krankheitsantrag);
                tag.setAutomatisch(krankheitsantrag == null);
                tag.setStunden(luecke.stunden());
            }
            tag.setNotiz(Krankheitsstunden.notiz(luecke.gearbeitet(), NOTIZ));
            krank.add(tag);
        }
        zuordnung.ordneNeueZu(krank);
        tage.flush();
        monate.rechneNeu(mitarbeiterId, krank.stream().map(Abwesenheit::getDatum).toList());
    }

    /**
     * Der Krankheitstag gilt nicht mehr, der Tag steht danach da wie vor dem Ersetzen: Urlaub kommt mit seinen Stunden
     * und seiner Notiz zurück, solange sein Antrag noch genehmigt ist. Stand daneben schon Krankheit, bleibt sie mit
     * ihrem alten Stand. War sonst nichts da, wird der Tag gelöscht.
     */
    void nimmZurueck(Abwesenheit krank) {
        boolean wiederUrlaub = urlaubGiltNoch(krank);
        if (!krank.isAutomatisch() && krank.getKrankheitsstundenVorher() != null) {
            if (wiederUrlaub) {
                Abwesenheit urlaub = new Abwesenheit();
                urlaub.setMitarbeiter(krank.getMitarbeiter());
                urlaub.setDatum(krank.getDatum());
                alsUrlaub(urlaub, krank);
                tage.save(urlaub);
            }
            krank.setStunden(krank.getKrankheitsstundenVorher());
            krank.setNotiz(krank.getKrankheitsnotizVorher());
            vergissErsetzten(krank);
        } else if (wiederUrlaub) {
            alsUrlaub(krank, krank);
        } else {
            tage.delete(krank);
        }
    }

    /** Von Hand gelöschter Krankheitstag: {@code true}, wenn er wieder Urlaub ist und deshalb stehen bleibt. */
    public boolean wiederUrlaub(Abwesenheit tag) {
        if (!urlaubGiltNoch(tag)) {
            return false;
        }
        alsUrlaub(tag, tag);
        return true;
    }

    /** Hat dieser Krankheitstag Urlaub ersetzt, der heute noch gelten würde? */
    private boolean urlaubGiltNoch(Abwesenheit krank) {
        Urlaubsantrag antrag = krank.getErsetzterUrlaubsantrag();
        return krank.getErsetzteUrlaubsstunden() != null
                && (antrag == null || antrag.getStatus() == Urlaubsantrag.Status.GENEHMIGT)
                && !tage.existsByMitarbeiterIdAndDatumAndTyp(krank.getMitarbeiter().getId(), krank.getDatum(), AbwesenheitsTyp.URLAUB);
    }

    /** Macht aus {@code tag} den Urlaubstag, den {@code krank} ersetzt hat (darf derselbe Eintrag sein). */
    private static void alsUrlaub(Abwesenheit tag, Abwesenheit krank) {
        tag.setTyp(AbwesenheitsTyp.URLAUB);
        tag.setUrlaubsantrag(krank.getErsetzterUrlaubsantrag());
        tag.setStunden(krank.getErsetzteUrlaubsstunden());
        tag.setNotiz(krank.getErsetzteUrlaubsnotiz());
        tag.setAutomatisch(false);
        tag.setLangzeitkrankmeldung(null);
        tag.setLangzeitkrankmeldungPhase(null);
        vergissErsetzten(tag);
    }

    private static void vergissErsetzten(Abwesenheit tag) {
        tag.setErsetzteUrlaubsstunden(null);
        tag.setErsetzteUrlaubsnotiz(null);
        tag.setErsetzterUrlaubsantrag(null);
        tag.setErsetztWegenLangerKrankheit(false);
        tag.setErsetztDurchAntrag(null);
        tag.setKrankheitsstundenVorher(null);
        tag.setKrankheitsnotizVorher(null);
    }

    private List<Abwesenheit> urlaub(Long mitarbeiterId, LocalDate von, LocalDate bis) {
        return tage.findByMitarbeiterIdAndTypAndDatumBetween(mitarbeiterId, AbwesenheitsTyp.URLAUB, von, bis);
    }

    private Map<Long, List<LocalDate>> urlaubJeMitarbeiter(Set<Long> mitarbeiterIds, LocalDate von, LocalDate bis) {
        return tage.findByMitarbeiterIdInAndDatumBetween(mitarbeiterIds, von, bis).stream()
                .filter(a -> a.getTyp() == AbwesenheitsTyp.URLAUB)
                .collect(Collectors.groupingBy(a -> a.getMitarbeiter().getId(), Collectors.mapping(Abwesenheit::getDatum, Collectors.toList())));
    }
}
