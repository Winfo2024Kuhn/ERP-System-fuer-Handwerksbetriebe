package org.example.kalkulationsprogramm.service.langzeitkrankmeldung;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import org.example.kalkulationsprogramm.config.TelefonKonfiguration;
import org.example.kalkulationsprogramm.domain.Abwesenheit;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Langzeitkrankmeldung;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungStatus;
import org.example.kalkulationsprogramm.domain.Urlaubsantrag;
import org.example.kalkulationsprogramm.exception.UngueltigeEingabeException;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.LangzeitkrankmeldungRepository;
import org.example.kalkulationsprogramm.service.MonatsSaldoSperre;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * Trägt die Krankheitstage einer langen Krankheit selbst ein: jeden Arbeitstag bis einschließlich heute, nie im Voraus,
 * nicht während der Wiedereingliederung und nicht in abgeschlossenen Monaten. Zwei Wege:
 * <ul>
 *   <li>{@link #nachSpeichern}: Ein Mensch hat die Meldung geändert. Tage, die nicht mehr passen, verschwinden, fehlende
 *       kommen ab Beginn dazu.</li>
 *   <li>{@link #fortschreiben}: der stündliche Lauf ({@link KrankheitstagePlaner}). Er macht nach dem zuletzt
 *       bearbeiteten Tag weiter und trägt deshalb von Hand gelöschte Tage nicht erneut ein.</li>
 * </ul>
 * Dazu {@link #nachStorno} und {@link #fuelleFreie}: Löscht das Büro einen Eintrag, der einen Krankheitstag verdeckt
 * hat (Urlaub, Krankheitsantrag), rückt die lange Krankheit an genau diesen Tagen nach.
 * <p>Alle laufen unter der Sperre des Mitarbeiters über über {@link MonatsSaldoSperre}, so kommen sich Lauf und Büro nicht in die Quere.
 */
@Component
@RequiredArgsConstructor
public class KrankheitstageEintragen {

    private static final String NOTIZ = "Automatisch eingetragen";
    private static final DateTimeFormatter MONAT = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.GERMAN);

    private final LangzeitkrankmeldungRepository meldungen;
    private final AbwesenheitRepository tage;
    private final Krankheitsstunden krankheitsstunden;
    private final KrankheitstagZuordnung zuordnung;
    private final UrlaubBeiKrankheit urlaub;
    private final FestgeschriebeneMonate monate;
    private final MonatsSaldoSperre sperre;
    private final Clock clock;

    // ==================== Speichern durch einen Menschen ====================

    /** Vor dem Ändern einer Meldung: Der stündliche Lauf wartet, bis diese Transaktion fertig ist. */
    @Transactional
    public void sperre(Long mitarbeiterId) {
        sperre.sperreMitarbeiter(mitarbeiterId);
    }

    /** @throws UngueltigeEingabeException Beginn fehlt, liegt über zwei Jahre zurück oder über ein Jahr voraus (Tippfehler) */
    public void pruefeBeginn(LocalDate beginn) {
        if (beginn == null) {
            throw new UngueltigeEingabeException("Bitte den ersten Krankheitstag angeben.");
        }
        LocalDate heute = heute();
        if (beginn.isBefore(heute.minusYears(2)) || beginn.isAfter(heute.plusYears(1))) {
            throw new UngueltigeEingabeException(
                    "Der Beginn darf höchstens zwei Jahre zurück und ein Jahr in der Zukunft liegen. Bitte prüfe das Datum.");
        }
    }

    /**
     * Nach jedem Speichern einer Meldung, in derselben Transaktion.
     *
     * @throws org.springframework.web.server.ResponseStatusException 409, wenn ein nicht mehr passender Tag in einem
     *         abgeschlossenen Monat liegt; dann wird nichts geändert
     */
    @Transactional
    public void nachSpeichern(Langzeitkrankmeldung meldung) {
        entferneUnpassende(meldung.getMitarbeiter().getId());
        LocalDate von = fruehestens(meldung);
        LocalDate bis = letzterTag(meldung);
        if (meldung.getStatus() == LangzeitkrankmeldungStatus.ABGEBROCHEN || bis.isBefore(von)) {
            return;
        }
        if (meldung.getAttestBestaetigtAm() != null) {
            gibUrlaubZurueck(meldung, meldung.getBeginn(), bis, tag -> true);
        }
        trageEin(meldung, von, bis, tag -> true);
        meldung.setKrankheitstageBis(bis);
    }

    private void entferneUnpassende(Long mitarbeiterId) {
        List<Langzeitkrankmeldung> alle = meldungen.findByMitarbeiterIdOrderByBeginnDesc(mitarbeiterId);
        List<Abwesenheit> unpassend = tage.findWegenLangerKrankheit(mitarbeiterId).stream()
                .filter(t -> alle.stream().noneMatch(m -> PhasenVerlauf.istKrankheitstag(m, t.getDatum()))).toList();
        List<LocalDate> daten = unpassend.stream().map(Abwesenheit::getDatum).toList();
        monate.pruefeOffen(mitarbeiterId, daten);
        unpassend.forEach(urlaub::nimmZurueck);
        tage.flush();
        monate.rechneNeu(mitarbeiterId, daten);
    }

    // ==================== Stündlicher Lauf ====================

    /** Meldungen, für die heute noch Tage fehlen können: laufende und beendete, deren letzter Krankheitstag noch kommt. */
    @Transactional(readOnly = true)
    public List<Long> offeneMeldungen() {
        return meldungen.findIdsZumEintragen(heute());
    }

    @Transactional
    public void fortschreiben(Long meldungId) {
        Long mitarbeiterId = meldungen.findMitarbeiterId(meldungId).orElse(null);
        if (mitarbeiterId == null) {
            return;
        }
        // Erst sperren, dann laden: So gilt der Stand, den das Büro gerade gespeichert hat.
        sperre.sperreMitarbeiter(mitarbeiterId);
        Langzeitkrankmeldung meldung = meldungen.findMitPhasenById(meldungId).orElse(null);
        if (meldung == null || meldung.getStatus() == LangzeitkrankmeldungStatus.ABGEBROCHEN) {
            return;
        }
        LocalDate bearbeitet = meldung.getKrankheitstageBis();
        LocalDate von = fruehestens(meldung);
        if (bearbeitet != null && !bearbeitet.isBefore(von)) {
            von = bearbeitet.plusDays(1);
        }
        LocalDate bis = letzterTag(meldung);
        if (meldung.getAttestBestaetigtAm() != null) {
            gibUrlaubZurueck(meldung, von, bis, tag -> true);
        }
        // Am zuletzt bearbeiteten Tag kann danach noch gestempelt worden sein.
        LocalDate abNeu = von;
        trageEin(meldung, bearbeitet != null && bearbeitet.isBefore(von) ? bearbeitet : von, bis, tag -> !tag.isBefore(abNeu));
        if (!bis.isBefore(von)) {
            meldung.setKrankheitstageBis(bis);
        }
    }

    // ==================== Büro löscht einen anderen Eintrag ====================

    /** Storno eines Antrags: Seine Kalendertage verschwinden, ersetzter Urlaub kommt zurück, lange Krankheiten rücken nach. */
    @Transactional
    public void nachStorno(Urlaubsantrag antrag) {
        Set<LocalDate> frei = urlaub.stelleUrlaubWiederHer(antrag);
        tage.deleteByUrlaubsantragId(antrag.getId());
        fuelleFreie(antrag.getMitarbeiter().getId(), frei);
    }

    /**
     * An diesen Tagen ist gerade ein Eintrag weggefallen oder wieder Urlaub geworden. Der Lauf kommt dort nicht mehr
     * vorbei, er macht erst nach {@code krankheitstageBis} weiter. Andere leere Tage bleiben leer, etwa weil das Büro den
     * Krankheitstag dort von Hand gelöscht hat. Der Aufrufer hat den Mitarbeiter gesperrt.
     */
    @Transactional
    public void fuelleFreie(Long mitarbeiterId, Set<LocalDate> frei) {
        if (frei.isEmpty()) {
            return;
        }
        LocalDate erster = Collections.min(frei);
        LocalDate letzter = Collections.max(frei);
        for (Langzeitkrankmeldung meldung : meldungen.findUeberlappende(mitarbeiterId, erster, letzter)) {
            if (meldung.getKrankheitstageBis() == null) {
                continue; // noch nie eingetragen, das macht der nächste Lauf ab Beginn
            }
            LocalDate von = Collections.max(List.of(erster, fruehestens(meldung)));
            LocalDate bis = Collections.min(List.of(letzter, meldung.getKrankheitstageBis(), letzterTag(meldung)));
            if (meldung.getAttestBestaetigtAm() != null) {
                gibUrlaubZurueck(meldung, von, bis, frei::contains);
            }
            trageEin(meldung, von, bis, frei::contains);
        }
    }

    // ==================== Hinweise ====================

    /** Je abgeschlossenem Monat ein Satz, wie viele Krankheitstage dort fehlen; meist leer. */
    @Transactional(readOnly = true)
    public List<String> hinweise(Langzeitkrankmeldung meldung) {
        LocalDate von = fruehestens(meldung);
        LocalDate bis = letzterTag(meldung);
        if (meldung.getStatus() == LangzeitkrankmeldungStatus.ABGEBROCHEN || bis.isBefore(von)) {
            return List.of();
        }
        Long mitarbeiterId = meldung.getMitarbeiter().getId();
        Set<YearMonth> zu = monate.zwischen(mitarbeiterId, von, bis);
        if (zu.isEmpty()) {
            return List.of();
        }
        Set<LocalDate> belegt = tage.findByMitarbeiterIdAndDatumBetween(mitarbeiterId, von, bis).stream()
                .map(Abwesenheit::getDatum).collect(Collectors.toSet());
        Map<YearMonth, Long> fehlend = krankheitsstunden.luecken(mitarbeiterId, von, bis).keySet().stream()
                .filter(t -> zu.contains(YearMonth.from(t)) && !belegt.contains(t) && PhasenVerlauf.istKrankheitstag(meldung, t))
                .collect(Collectors.groupingBy(YearMonth::from, TreeMap::new, Collectors.counting()));
        return fehlend.entrySet().stream().map(e -> "Der " + MONAT.format(e.getKey()) + " ist abgeschlossen. Dort "
                + (e.getValue() == 1 ? "fehlt 1 Krankheitstag." : "fehlen " + e.getValue() + " Krankheitstage.")).toList();
    }

    // ==================== Intern ====================

    LocalDate heute() {
        return LocalDate.now(clock.withZone(TelefonKonfiguration.ZEITZONE));
    }

    private static LocalDate fruehestens(Langzeitkrankmeldung meldung) {
        LocalDate ab = meldung.getKrankheitstageAb();
        return ab != null && ab.isAfter(meldung.getBeginn()) ? ab : meldung.getBeginn();
    }

    /** Letzter Krankheitstag, höchstens heute. */
    private LocalDate letzterTag(Langzeitkrankmeldung meldung) {
        LocalDate heute = heute();
        return meldung.getEnde() != null && meldung.getEnde().isBefore(heute) ? meldung.getEnde() : heute;
    }

    private void gibUrlaubZurueck(Langzeitkrankmeldung meldung, LocalDate von, LocalDate bis, Predicate<LocalDate> welche) {
        if (bis.isBefore(von)) {
            return;
        }
        Long mitarbeiterId = meldung.getMitarbeiter().getId();
        Set<YearMonth> zu = monate.zwischen(mitarbeiterId, von, bis);
        urlaub.macheZuKrankheit(mitarbeiterId, urlaub.urlaubIn(meldung, von, bis).stream()
                .filter(u -> welche.test(u.getDatum()) && !zu.contains(YearMonth.from(u.getDatum()))).toList(), null);
    }

    /**
     * Legt im Zeitraum die fehlenden Krankheitstage an, die {@code anlegen} zulässt, und rechnet schon eingetragene
     * automatische nach, falls inzwischen gestempelt wurde. Tage mit irgendeiner Abwesenheit bekommen keinen zweiten Eintrag.
     */
    private void trageEin(Langzeitkrankmeldung meldung, LocalDate start, LocalDate bis, Predicate<LocalDate> anlegen) {
        if (bis.isBefore(start)) {
            return;
        }
        Long mitarbeiterId = meldung.getMitarbeiter().getId();
        Set<YearMonth> zu = monate.zwischen(mitarbeiterId, start, bis);
        Map<LocalDate, List<Abwesenheit>> vorhanden = tage.findByMitarbeiterIdAndDatumBetween(mitarbeiterId, start, bis).stream()
                .collect(Collectors.groupingBy(Abwesenheit::getDatum));
        Map<LocalDate, Krankheitsstunden.Luecke> luecken = krankheitsstunden.luecken(mitarbeiterId, start, bis);
        List<LocalDate> geaendert = new ArrayList<>();
        List<Abwesenheit> neue = new ArrayList<>();
        for (LocalDate tag = start; !tag.isAfter(bis); tag = tag.plusDays(1)) {
            if (zu.contains(YearMonth.from(tag)) || !PhasenVerlauf.istKrankheitstag(meldung, tag)) {
                continue;
            }
            Krankheitsstunden.Luecke luecke = luecken.get(tag);
            List<Abwesenheit> amTag = vorhanden.getOrDefault(tag, List.of());
            if (amTag.isEmpty() && luecke != null && anlegen.test(tag)) {
                neue.add(krankheitstag(meldung, tag, luecke));
                geaendert.add(tag);
            } else if (amTag.size() == 1 && amTag.getFirst().isAutomatisch() && rechneNach(amTag.getFirst(), luecke)) {
                geaendert.add(tag);
            }
        }
        zuordnung.ordneNeueZu(neue);
        tage.saveAll(neue);
        tage.flush();
        monate.rechneNeu(mitarbeiterId, geaendert);
    }

    private static Abwesenheit krankheitstag(Langzeitkrankmeldung meldung, LocalDate tag, Krankheitsstunden.Luecke luecke) {
        Abwesenheit neu = new Abwesenheit();
        neu.setMitarbeiter(meldung.getMitarbeiter());
        neu.setTyp(AbwesenheitsTyp.KRANKHEIT);
        neu.setDatum(tag);
        neu.setAutomatisch(true);
        neu.setStunden(luecke.stunden());
        neu.setNotiz(Krankheitsstunden.notiz(luecke.gearbeitet(), NOTIZ));
        return neu;
    }

    /** @param luecke {@code null} = inzwischen voll gearbeitet oder kein Arbeitstag mehr, dann fällt der Tag weg */
    private boolean rechneNach(Abwesenheit tag, Krankheitsstunden.Luecke luecke) {
        if (luecke == null) {
            urlaub.nimmZurueck(tag);
            return true;
        }
        if (tag.getStunden().compareTo(luecke.stunden()) == 0) {
            return false;
        }
        tag.setStunden(luecke.stunden());
        tag.setNotiz(Krankheitsstunden.notiz(luecke.gearbeitet(), NOTIZ));
        return true;
    }
}
