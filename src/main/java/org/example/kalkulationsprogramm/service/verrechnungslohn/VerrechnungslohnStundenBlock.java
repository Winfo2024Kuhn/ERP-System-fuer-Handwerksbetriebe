package org.example.kalkulationsprogramm.service.verrechnungslohn;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.AbwesenheitsTyp;
import org.example.kalkulationsprogramm.domain.Feiertag;
import org.example.kalkulationsprogramm.domain.LangzeitkrankmeldungPhaseTyp;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.ProjektArt;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.DatenLuecke;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.LueckenArt;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.MitarbeiterStundenZeile;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.Modus;
import org.example.kalkulationsprogramm.repository.AbwesenheitRepository;
import org.example.kalkulationsprogramm.repository.ZeitbuchungRepository;
import org.example.kalkulationsprogramm.service.FeiertagService;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.Year;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Stunden-Block des Stundensatz-Rechners: verkaufbare Stunden je Mitarbeiter. RUECKWIRKEND aus
 * Zeitbuchungen auf produktiven Projekten, HOCHRECHNUNG aus Jahressoll minus Urlaub, Krankheit
 * und interner Quote. Krankengeld-/Wiedereingliederungstage sind aus dem Soll ausgeklammert.
 * Mit dem Schalter „keine verkaufbaren Stunden“ (nur Büro) ist verkäuflich immer 0 und es gibt für
 * die Person keine Hinweise zu Zeitbuchungen oder Arbeitszeiten; Soll, Urlaub und Krankheit bleiben.
 * Hat der Geschäftsführer seine produktiven Stunden pro Woche angegeben, rechnet der Block damit
 * statt mit dem Zeitkonto und ohne interne Quote (Fachregel 11, {@link KalkulatorischesTagessoll}).
 * Im laufenden Jahr gilt ab 20 gebuchten Stunden der eigene interne Anteil aus den Zeitbuchungen
 * statt der eingestellten Quote (Fachregel 12, {@link InternerAnteil}).
 */
@Component
@RequiredArgsConstructor
public class VerrechnungslohnStundenBlock {

    private static final BigDecimal KRANKHEITSTAGE_DEFAULT = new BigDecimal("8.00");
    private static final List<ProjektArt> PRODUKTIVE_PROJEKTARTEN =
            Arrays.stream(ProjektArt.values()).filter(ProjektArt::isProduktiv).toList();
    private static final List<ProjektArt> UNPRODUKTIVE_PROJEKTARTEN =
            Arrays.stream(ProjektArt.values()).filter(p -> !p.isProduktiv()).toList();

    private final AbwesenheitRepository abwesenheitRepository;
    private final ZeitbuchungRepository zeitbuchungRepository;
    private final FeiertagService feiertagService;

    /** Ganztägige Feiertage des eingestellten Bundeslands an Werktagen (Mo–Fr). */
    public Set<LocalDate> feiertage(int jahr) {
        List<Feiertag> feiertage = feiertagService.getFeiertageForJahr(jahr);
        Set<LocalDate> resultat = new HashSet<>();
        for (Feiertag f : feiertage) {
            DayOfWeek dow = f.getDatum().getDayOfWeek();
            if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) {
                continue;
            }
            if (!f.isHalbTag()) {
                resultat.add(f.getDatum());
            }
        }
        return resultat;
    }

    /**
     * @param interneQuote Anteil interner Arbeitszeit (0–1); wirkt nur in der HOCHRECHNUNG,
     *                     rückwirkend kommen die internen Stunden aus den Zeitbuchungen
     */
    public MitarbeiterStundenZeile berechne(MitarbeiterJahr mj, Set<LocalDate> feiertage, BigDecimal interneQuote,
                                            List<DatenLuecke> luecken) {
        Mitarbeiter ma = mj.mitarbeiter();
        LocalDate jahresStart = mj.jahresStart();
        LocalDate jahresEnde = mj.jahresEnde();
        boolean gf = Boolean.TRUE.equals(ma.getIstGeschaeftsfuehrer());
        // Fachregel 11: nur Geschäftsführer haben eine Wochenangabe; ein alter Wert bei anderen zählt nicht.
        BigDecimal wochenstunden = gf ? ma.getProduktiveStundenProWoche() : null;
        MitarbeiterStundenZeile zeile = new MitarbeiterStundenZeile();
        zeile.setMitarbeiterId(ma.getId());
        zeile.setName(mj.name());
        zeile.setIstGeschaeftsfuehrer(gf);
        zeile.setProduktiveStundenProWoche(wochenstunden);
        boolean nurBuero = Boolean.TRUE.equals(ma.getKeineVerkaufbarenStunden());
        zeile.setKeineVerkaufbarenStunden(nurBuero);
        // Wer nur im Büro arbeitet, bekommt keine Hinweise zu Zeitbuchungen oder Arbeitszeiten.
        List<DatenLuecke> hinweise = nurBuero ? new ArrayList<>() : luecken;

        KalkulatorischesTagessoll tagessoll = wochenstunden != null
                ? KalkulatorischesTagessoll.ausWochenstunden(wochenstunden)
                : KalkulatorischesTagessoll.ausZeitkonto(mj.versionen());
        BigDecimal[] sollUndAusgeklammert = tagessoll.jahresSoll(jahresStart, jahresEnde, feiertage, mj.ausgeklammert());
        BigDecimal jahresSoll = sollUndAusgeklammert[0];
        zeile.setAusgeklammerteStunden(sollUndAusgeklammert[1]);
        if (wochenstunden == null && mj.versionen().size() < Year.of(mj.jahr()).length()) {
            zeile.setSollIstDefault(true);
            hinweise.add(gf ? produktiveStundenFehlen(mj) : arbeitszeitenFehlen(mj));
        }
        zeile.setSollstunden(jahresSoll);
        // Zaehlt weiterhin ALLE Feiertage des Jahres, auch in ausgeklammerten Phasen -- reine
        // Anzeigegroesse ohne Rechenwirkung (Nachbesserung Abschnitt 2, Befund 5).
        zeile.setFeiertagsstunden(tagessoll.feiertagsstunden(feiertage));
        zeile.setAusgeklammerteTage(mj.ausgeklammert().size());

        BigDecimal urlaub = nz(abwesenheitRepository.sumStundenByMitarbeiterIdAndTypAndDatumBetween(
                ma.getId(), AbwesenheitsTyp.URLAUB, jahresStart, jahresEnde));
        // Krankengeld-/Wiedereingliederungstage sind schon aus dem Soll raus und duerfen nicht
        // zusaetzlich als Krankheitsstunden abgezogen werden (Task 13).
        BigDecimal krank = nz(abwesenheitRepository.sumStundenOhnePhasenTypen(
                ma.getId(), AbwesenheitsTyp.KRANKHEIT, jahresStart, jahresEnde,
                List.of(LangzeitkrankmeldungPhaseTyp.KRANKENGELD, LangzeitkrankmeldungPhaseTyp.WIEDEREINGLIEDERUNG)));

        BigDecimal stundenProTag = tagessoll.stundenProArbeitstag(jahresStart, jahresEnde);
        if (urlaub.compareTo(BigDecimal.ZERO) == 0 && ma.getJahresUrlaub() != null) {
            // Bewusst ohne ausgeklammert-Schutz: Der Urlaubsanspruch laeuft waehrend einer
            // Langzeitkrankheit weiter (Nachbesserung Abschnitt 2, Befund 5).
            urlaub = BigDecimal.valueOf(ma.getJahresUrlaub()).multiply(stundenProTag);
            zeile.setUrlaubIstDefault(true);
        }
        // Der 8-Tage-Standard greift nur, wenn wirklich keine Krankheitsdaten vorliegen (Task 13).
        if (krank.compareTo(BigDecimal.ZERO) == 0 && mj.ausgeklammert().isEmpty()) {
            krank = KRANKHEITSTAGE_DEFAULT.multiply(stundenProTag);
            zeile.setKrankheitIstDefault(true);
        }
        zeile.setUrlaubsstunden(urlaub);
        zeile.setKrankheitsstunden(krank);
        verkaeuflich(mj, zeile, new BigDecimal[]{jahresSoll, urlaub, krank}, interneQuote, wochenstunden != null, hinweise);
        if (nurBuero) {
            zeile.setVerkaeuflicheStunden(BigDecimal.ZERO.setScale(2));
            zeile.setStundenAusWochenangabe(false);
            uebernimm(zeile, InternerAnteil.KEINE);
        }
        return zeile;
    }

    /**
     * @param sollUrlaubKrank  [Jahressoll, Urlaubs-, Krankheitsstunden]
     * @param mitWochenangabe  Geschäftsführer mit produktiven Stunden pro Woche (Fachregel 11): keine
     *                         internen Stunden; rückwirkend nur ohne jede Zeitbuchung aus der Wochenangabe
     */
    private void verkaeuflich(MitarbeiterJahr mj, MitarbeiterStundenZeile zeile, BigDecimal[] sollUrlaubKrank,
                              BigDecimal interneQuote, boolean mitWochenangabe, List<DatenLuecke> luecken) {
        Long id = mj.mitarbeiter().getId();
        BigDecimal produktiv = nz(zeitbuchungRepository.sumStundenByMitarbeiterAndProjektArtAndZeitraum(
                id, mj.jahresStart().atStartOfDay(), mj.jahresEnde().plusDays(1).atStartOfDay(), PRODUKTIVE_PROJEKTARTEN));
        BigDecimal gebuchtIntern = nz(zeitbuchungRepository.sumStundenByMitarbeiterAndProjektArtAndZeitraum(
                id, mj.jahresStart().atStartOfDay(), mj.jahresEnde().plusDays(1).atStartOfDay(), UNPRODUKTIVE_PROJEKTARTEN));
        boolean ohneBuchungen = produktiv.signum() == 0 && gebuchtIntern.signum() == 0;
        if (mj.modus() == Modus.RUECKWIRKEND && !(ohneBuchungen && mitWochenangabe)) {
            if (ohneBuchungen) {
                luecken.add(mj.luecke(LueckenArt.ZEITBUCHUNGEN_FEHLEN, "Keine Zeitbuchungen in " + mj.jahr()
                        + " - Mitarbeiter wird mit 0 verkäuflichen Stunden gerechnet"));
            }
            uebernimm(zeile, InternerAnteil.rueckwirkend(produktiv, gebuchtIntern));
            zeile.setInterneStunden(gebuchtIntern);
            zeile.setVerkaeuflicheStunden(produktiv.setScale(2, RoundingMode.HALF_UP));
            return;
        }
        BigDecimal ohneAbwesenheit = sollUrlaubKrank[0].subtract(sollUrlaubKrank[1]).subtract(sollUrlaubKrank[2])
                .max(BigDecimal.ZERO);
        InternerAnteil anteil = mitWochenangabe ? InternerAnteil.KEINE
                : InternerAnteil.hochrechnung(produktiv, gebuchtIntern, interneQuote);
        zeile.setStundenAusWochenangabe(mitWochenangabe);
        uebernimm(zeile, anteil);
        // Fachregel 12: der eigene Anteil wirkt auf die Stunden nach Urlaub und Krankheit, die
        // eingestellte Quote wie bisher auf das ganze Soll.
        BigDecimal basis = anteil.standard() ? sollUrlaubKrank[0] : ohneAbwesenheit;
        BigDecimal interne = basis.multiply(anteil.anteil()).setScale(2, RoundingMode.HALF_UP);
        zeile.setInterneStunden(interne);
        zeile.setVerkaeuflicheStunden(ohneAbwesenheit.subtract(interne).max(BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP));
    }

    private static void uebernimm(MitarbeiterStundenZeile zeile, InternerAnteil anteil) {
        zeile.setInterneQuelle(anteil.quelle());
        zeile.setInterneAnteilProzent(anteil.prozent());
        zeile.setInterneIstDefault(anteil.standard());
    }

    private static DatenLuecke arbeitszeitenFehlen(MitarbeiterJahr mj) {
        return mj.luecke(LueckenArt.ARBEITSZEITEN_FEHLEN, "Keine Arbeitszeiten hinterlegt für Teile von "
                + mj.jahr() + " - dort wird kalkulatorisch mit 8 h pro Werktag gerechnet (kein Zeitkonto)");
    }

    /** Fachregel 11: Geschäftsführer ohne Wochenangabe und ohne volles Zeitkonto. */
    private static DatenLuecke produktiveStundenFehlen(MitarbeiterJahr mj) {
        return mj.luecke(LueckenArt.PRODUKTIVE_STUNDEN_FEHLEN, "Bitte beim Mitarbeiter angeben, wie viele Stunden "
                + "pro Woche " + mj.name() + " selbst produktiv arbeitet (Baustelle, Werkstatt). Bis dahin rechnet "
                + "das Programm mit 8 h pro Werktag.");
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }
}
