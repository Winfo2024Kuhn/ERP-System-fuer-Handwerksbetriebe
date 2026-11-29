package org.example.kalkulationsprogramm.service.verrechnungslohn;

import lombok.RequiredArgsConstructor;
import org.example.kalkulationsprogramm.domain.Beschaeftigungsart;
import org.example.kalkulationsprogramm.domain.Firmeninformation;
import org.example.kalkulationsprogramm.domain.Krankenkasse;
import org.example.kalkulationsprogramm.domain.Lohnart;
import org.example.kalkulationsprogramm.domain.Mitarbeiter;
import org.example.kalkulationsprogramm.domain.MitarbeiterStundenlohn;
import org.example.kalkulationsprogramm.domain.SvSatz;
import org.example.kalkulationsprogramm.domain.SvSatzTyp;
import org.example.kalkulationsprogramm.domain.ZeitkontoVersion;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.DatenLuecke;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.LohnQuelle;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.LueckenArt;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.MitarbeiterLohnZeile;
import org.example.kalkulationsprogramm.dto.Verrechnungslohn.VerrechnungslohnErgebnisDto.Modus;
import org.example.kalkulationsprogramm.repository.FirmeninformationRepository;
import org.example.kalkulationsprogramm.repository.LohnabrechnungRepository;
import org.example.kalkulationsprogramm.repository.MitarbeiterStundenlohnRepository;
import org.example.kalkulationsprogramm.repository.SvSatzRepository;
import org.example.kalkulationsprogramm.service.lohn.MitarbeiterMonatslohn;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Year;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Lohn-Block des Stundensatz-Rechners: Jahres-Lohnkosten je Mitarbeiter (Brutto, AG-Anteil
 * Sozialversicherung, BG-Beitrag, Geschäftsführer kalkulatorisch). RUECKWIRKEND aus
 * Lohnabrechnungen, HOCHRECHNUNG aus den vorliegenden Lohnabrechnungen des Jahres hochgerechnet
 * ({@link LohnabrechnungenJahr}, eine Abfrage für alle Personen im {@link LohnKontext}), ohne
 * Abrechnungen aus Stammstundenlohn × Sollstunden. Bei Lohnart Monatslohn oder Minijob-Grenze ist
 * das Brutto die Summe der zwölf Monatslöhne aus {@link MitarbeiterMonatslohn} (nur, wenn es keine
 * Lohnabrechnungen gibt).
 */
@Component
@RequiredArgsConstructor
public class VerrechnungslohnLohnBlock {

    private final MitarbeiterStundenlohnRepository stundenlohnRepository;
    private final LohnabrechnungRepository lohnabrechnungRepository;
    private final SvSatzRepository svSatzRepository;
    private final FirmeninformationRepository firmeninformationRepository;
    private final MitarbeiterMonatslohn mitarbeiterMonatslohn;

    /**
     * Was für alle Mitarbeiter eines Jahres einmal geladen wird.
     *
     * @param abrechnungen Lohnabrechnungen des Jahres je Mitarbeiter-ID (eine Aggregat-Abfrage)
     */
    public record LohnKontext(SvKontext sv, BigDecimal bgSatz, Map<Long, LohnabrechnungenJahr> abrechnungen) {
    }

    public LohnKontext kontext(int jahr) {
        Firmeninformation firma = firmeninformationRepository.findById(1L).orElse(null);
        return new LohnKontext(ladeSvKontext(LocalDate.of(jahr, 1, 1)), ermittleBgSatz(firma),
                ladeAbrechnungen(jahr));
    }

    private Map<Long, LohnabrechnungenJahr> ladeAbrechnungen(int jahr) {
        Map<Long, LohnabrechnungenJahr> jeMitarbeiter = new HashMap<>();
        for (Object[] zeile : lohnabrechnungRepository.summeUndMonateJeMitarbeiter(jahr)) {
            if (zeile == null || zeile.length < 3 || zeile[0] == null) continue;
            jeMitarbeiter.put((Long) zeile[0], new LohnabrechnungenJahr((BigDecimal) zeile[1],
                    zeile[2] == null ? 0 : ((Number) zeile[2]).intValue()));
        }
        return jeMitarbeiter;
    }

    public MitarbeiterLohnZeile berechne(MitarbeiterJahr mj, LohnKontext kontext, List<DatenLuecke> luecken) {
        Mitarbeiter ma = mj.mitarbeiter();
        MitarbeiterLohnZeile zeile = new MitarbeiterLohnZeile();
        zeile.setMitarbeiterId(ma.getId());
        zeile.setName(mj.name());
        zeile.setIstGeschaeftsfuehrer(Boolean.TRUE.equals(ma.getIstGeschaeftsfuehrer()));
        zeile.setBeschaeftigungsart(ma.getBeschaeftigungsart() != null ? ma.getBeschaeftigungsart().name() : null);

        // Krankengeld-/Wiedereingliederungstage fallen anteilig aus den
        // Lohnkosten heraus (Task 13). Lohnkosten sind eine Jahressumme ohne
        // Tagesaufloesung -- exakt tageweise geht hier nicht (anders als beim
        // Jahressoll im Stunden-Block), deshalb der Kalendertage-Faktor.
        BigDecimal jahresTage = BigDecimal.valueOf(Year.of(mj.jahr()).length());
        BigDecimal anwesenheitsFaktor = jahresTage.subtract(BigDecimal.valueOf(mj.ausgeklammert().size()))
                .divide(jahresTage, 4, RoundingMode.HALF_UP);
        zeile.setAusgeklammerteTage(mj.ausgeklammert().size());
        zeile.setAnwesenheitsFaktor(anwesenheitsFaktor);

        if (zeile.isIstGeschaeftsfuehrer()) {
            return geschaeftsfuehrer(ma, zeile, kontext, anwesenheitsFaktor);
        }

        BigDecimal brutto = ermittleBrutto(mj, zeile, kontext, luecken);
        zeile.setBruttoJahr(brutto);
        BigDecimal agSv = berechneAgAnteilSv(brutto, ma, kontext.sv());
        BigDecimal bg = berechneBg(brutto, kontext.bgSatz());
        zeile.setAgAnteilSv(agSv);
        zeile.setBgBeitrag(bg);
        BigDecimal summeVorFaktor = brutto.add(agSv).add(bg);
        // Bei Quelle LOHNABRECHNUNG(_HOCHGERECHNET) stammt das Brutto aus echten Lohnabrechnungen --
        // der Ausfall waehrend des Krankengeldbezugs steckt schon in der Zahl; der anwesenheitsFaktor
        // wuerde ein zweites Mal kuerzen (Nachbesserung Abschnitt 2, Befund 1). Bei den anderen
        // Quellen (Stundenlohn/kalkulatorisch) bleibt der Faktor noetig.
        boolean ausAbrechnungen = zeile.getQuelle() == LohnQuelle.LOHNABRECHNUNG
                || zeile.getQuelle() == LohnQuelle.LOHNABRECHNUNG_HOCHGERECHNET;
        BigDecimal gesamtkosten = ausAbrechnungen
                ? summeVorFaktor
                : summeVorFaktor.multiply(anwesenheitsFaktor);
        zeile.setGesamtkosten(gesamtkosten.setScale(2, RoundingMode.HALF_UP));
        return zeile;
    }

    private MitarbeiterLohnZeile geschaeftsfuehrer(Mitarbeiter ma, MitarbeiterLohnZeile zeile, LohnKontext kontext,
                                                   BigDecimal anwesenheitsFaktor) {
        BigDecimal kalk = nz(ma.getKalkulatorischerLohnMonat()).multiply(BigDecimal.valueOf(12));
        BigDecimal vorteil = nz(ma.getGeldwertVorteilMonat()).multiply(BigDecimal.valueOf(12));
        zeile.setBruttoJahr(kalk);
        zeile.setGeldwerterVorteilJahr(vorteil);
        zeile.setQuelle(LohnQuelle.KALKULATORISCH);
        BigDecimal gesamt = kalk.add(vorteil);
        // Fremd-GF mit SV-Pflicht: AG-Anteile auf Brutto plus geldwerten Vorteil
        // (Firmenwagen etc. sind in DE i.d.R. SV-pflichtig).
        if (ma.getBeschaeftigungsart() == Beschaeftigungsart.GF_SV_PFLICHTIG) {
            BigDecimal svBasis = kalk.add(vorteil);
            BigDecimal agSv = berechneAgAnteilSv(svBasis, ma, kontext.sv());
            BigDecimal bg = berechneBg(svBasis, kontext.bgSatz());
            zeile.setAgAnteilSv(agSv);
            zeile.setBgBeitrag(bg);
            gesamt = gesamt.add(agSv).add(bg);
        }
        // Der GF-Lohn ist immer KALKULATORISCH und kennt den Krankheitsausfall nicht -- der Faktor
        // muss hier immer greifen (Nachbesserung Abschnitt 2, Befund 2).
        gesamt = gesamt.multiply(anwesenheitsFaktor);
        zeile.setGesamtkosten(gesamt.setScale(2, RoundingMode.HALF_UP));
        return zeile;
    }

    private BigDecimal ermittleBrutto(MitarbeiterJahr mj, MitarbeiterLohnZeile zeile, LohnKontext kontext,
                                      List<DatenLuecke> luecken) {
        Mitarbeiter ma = mj.mitarbeiter();
        boolean festerLohn = MitarbeiterMonatslohn.hatFestenMonatslohn(ma);
        LohnabrechnungenJahr abrechnungen = kontext.abrechnungen().get(ma.getId());
        if (mj.modus() == Modus.HOCHRECHNUNG && abrechnungen != null && abrechnungen.zaehlt()) {
            // Echte Abrechnungen gehen vor Stundenlohn, festem Monatslohn und Minijob-Grenze.
            zeile.setQuelle(LohnQuelle.LOHNABRECHNUNG_HOCHGERECHNET);
            zeile.setLohnabrechnungenMonate(abrechnungen.monate());
            return abrechnungen.bruttoJahr();
        }
        if (mj.modus() == Modus.RUECKWIRKEND) {
            BigDecimal sum = nz(lohnabrechnungRepository.sumBruttolohnByMitarbeiterIdAndJahr(ma.getId(), mj.jahr()));
            long anzahl = lohnabrechnungRepository.countByMitarbeiterIdAndJahr(ma.getId(), mj.jahr());
            if (sum.compareTo(BigDecimal.ZERO) > 0 && anzahl >= 12) {
                zeile.setQuelle(LohnQuelle.LOHNABRECHNUNG);
                return sum;
            }
            if (sum.compareTo(BigDecimal.ZERO) > 0 && anzahl > 0) {
                luecken.add(mj.luecke(LueckenArt.LOHNABRECHNUNGEN_UNVOLLSTAENDIG,
                        "Nur " + anzahl + " von 12 Lohnabrechnungen vorhanden - Brutto wird hochgerechnet"));
                BigDecimal hoch = sum.multiply(BigDecimal.valueOf(12)).divide(BigDecimal.valueOf(anzahl), 2, RoundingMode.HALF_UP);
                zeile.setQuelle(LohnQuelle.LOHNABRECHNUNG);
                zeile.setBruttoIstDefault(true);
                return hoch;
            }
            if (!festerLohn) {
                luecken.add(mj.luecke(LueckenArt.LOHNABRECHNUNGEN_FEHLEN,
                        "Keine Lohnabrechnungen für " + mj.jahr() + " - Stammstundenlohn als Default"));
            }
        }
        if (festerLohn) {
            // Fester Monatslohn bzw. Minijob-Grenze: der Betrag steht fest, also kein "≈"-Default.
            // Monat für Monat summiert, damit eine neue Grenze zum 1.1. richtig wirkt.
            zeile.setQuelle(ma.getLohnart() == Lohnart.MINIJOB_GRENZE ? LohnQuelle.MINIJOB_GRENZE : LohnQuelle.FESTER_MONATSLOHN);
            return mitarbeiterMonatslohn.jahresSumme(ma, mj.jahr());
        }
        BigDecimal hochgerechnet = hochrechnungAusStundenlohn(ma, mj.jahr(), mj.versionen());
        zeile.setQuelle(mj.modus() == Modus.RUECKWIRKEND ? LohnQuelle.STAMMSTUNDENLOHN : LohnQuelle.STUNDENLOHN_HOCHRECHNUNG);
        zeile.setBruttoIstDefault(true);
        return hochgerechnet;
    }

    private BigDecimal hochrechnungAusStundenlohn(Mitarbeiter ma, int jahr, Map<LocalDate, ZeitkontoVersion> versionen) {
        LocalDate stichtag = LocalDate.of(jahr, 1, 1);
        Optional<MitarbeiterStundenlohn> versionOpt = stundenlohnRepository
                .findFirstByMitarbeiterIdAndGueltigAbLessThanEqualOrderByGueltigAbDesc(ma.getId(), stichtag.plusYears(1).minusDays(1));
        BigDecimal stundenlohn = versionOpt.map(MitarbeiterStundenlohn::getStundenlohn)
                .orElse(nz(ma.getStundenlohn()));
        BigDecimal jahresSoll = jahresSollstunden(jahr, versionen);
        return stundenlohn.multiply(jahresSoll).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Lohnschätzung behält 52 Wochen bei. Wochenmodelle werden nach ihrer
     * Gültigkeitsdauer im abgefragten Jahr gewichtet, nicht nach dem heutigen Konto.
     * Ein ganzjähriges Modell liefert dadurch exakt den bisherigen 52-Wochen-Wert.
     */
    private static BigDecimal jahresSollstunden(int jahr, Map<LocalDate, ZeitkontoVersion> versionen) {
        BigDecimal gewichteteWochenstunden = BigDecimal.ZERO;
        for (LocalDate d = LocalDate.of(jahr, 1, 1); d.getYear() == jahr; d = d.plusDays(1)) {
            ZeitkontoVersion v = versionen.get(d);
            BigDecimal wochenstunden = v == null ? BigDecimal.ZERO : v.getWochenstunden();
            // Bestehende kalkulatorische Lohnannahme für fehlende/Null-Wochen erhalten.
            if (wochenstunden.signum() <= 0) wochenstunden = new BigDecimal("40.00");
            gewichteteWochenstunden = gewichteteWochenstunden.add(wochenstunden);
        }
        return gewichteteWochenstunden.multiply(BigDecimal.valueOf(52))
                .divide(BigDecimal.valueOf(Year.of(jahr).length()), 8, RoundingMode.HALF_UP);
    }

    private BigDecimal berechneAgAnteilSv(BigDecimal brutto, Mitarbeiter ma, SvKontext sv) {
        if (brutto == null || brutto.compareTo(BigDecimal.ZERO) <= 0) return BigDecimal.ZERO;
        Beschaeftigungsart art = ma.getBeschaeftigungsart() != null ? ma.getBeschaeftigungsart() : Beschaeftigungsart.REGULAER;
        if (art == Beschaeftigungsart.GF_SV_FREI) {
            return BigDecimal.ZERO;
        }
        if (art == Beschaeftigungsart.MINIJOB) {
            BigDecimal gesamtProzent = sv.minijobAgKv.add(sv.minijobAgRv).add(sv.minijobAgPauschal)
                    .add(sv.u1).add(sv.u2).add(sv.insolvenzgeldUmlage);
            return prozentVon(brutto, gesamtProzent);
        }
        BigDecimal kvAg = sv.kvGesamt.divide(BigDecimal.valueOf(2), 4, RoundingMode.HALF_UP);
        BigDecimal pvAg = sv.pvGesamt.divide(BigDecimal.valueOf(2), 4, RoundingMode.HALF_UP);
        BigDecimal rvAg = sv.rvGesamt.divide(BigDecimal.valueOf(2), 4, RoundingMode.HALF_UP);
        BigDecimal avAg = sv.avGesamt.divide(BigDecimal.valueOf(2), 4, RoundingMode.HALF_UP);
        BigDecimal kkZusatzAg = ermittleKkZusatzAgAnteil(ma);
        BigDecimal gesamtProzent = kvAg.add(pvAg).add(rvAg).add(avAg).add(kkZusatzAg)
                .add(sv.u1).add(sv.u2).add(sv.insolvenzgeldUmlage);
        return prozentVon(brutto, gesamtProzent);
    }

    private static BigDecimal ermittleKkZusatzAgAnteil(Mitarbeiter ma) {
        Krankenkasse kk = ma.getKrankenkasse();
        if (kk == null || kk.getZusatzbeitragProzent() == null) {
            return BigDecimal.ZERO;
        }
        return kk.getZusatzbeitragProzent().divide(BigDecimal.valueOf(2), 4, RoundingMode.HALF_UP);
    }

    private static BigDecimal berechneBg(BigDecimal brutto, BigDecimal bgProzent) {
        if (brutto == null || brutto.compareTo(BigDecimal.ZERO) <= 0 || bgProzent == null) return BigDecimal.ZERO;
        return prozentVon(brutto, bgProzent);
    }

    private static BigDecimal ermittleBgSatz(Firmeninformation firma) {
        if (firma == null) return BigDecimal.ZERO;
        if (firma.getBgSatzOverride() != null) {
            return firma.getBgSatzOverride();
        }
        if (firma.getGewerk() != null && firma.getGewerk().getBgSatzProzent() != null) {
            return firma.getGewerk().getBgSatzProzent();
        }
        return BigDecimal.ZERO;
    }

    private SvKontext ladeSvKontext(LocalDate stichtag) {
        SvKontext k = new SvKontext();
        k.kvGesamt = lookupSvProzent(SvSatzTyp.KV_GESAMT, stichtag);
        k.pvGesamt = lookupSvProzent(SvSatzTyp.PV_GESAMT, stichtag);
        k.rvGesamt = lookupSvProzent(SvSatzTyp.RV_GESAMT, stichtag);
        k.avGesamt = lookupSvProzent(SvSatzTyp.AV_GESAMT, stichtag);
        k.minijobAgKv = lookupSvProzent(SvSatzTyp.MINIJOB_AG_KV, stichtag);
        k.minijobAgRv = lookupSvProzent(SvSatzTyp.MINIJOB_AG_RV, stichtag);
        k.minijobAgPauschal = lookupSvProzent(SvSatzTyp.MINIJOB_AG_PAUSCHALSTEUER, stichtag);
        k.u1 = lookupSvProzent(SvSatzTyp.U1_UMLAGE, stichtag);
        k.u2 = lookupSvProzent(SvSatzTyp.U2_UMLAGE, stichtag);
        k.insolvenzgeldUmlage = lookupSvProzent(SvSatzTyp.INSOLVENZGELDUMLAGE, stichtag);
        return k;
    }

    private BigDecimal lookupSvProzent(SvSatzTyp typ, LocalDate stichtag) {
        return svSatzRepository
                .findFirstBySatzTypAndGueltigAbLessThanEqualOrderByGueltigAbDesc(typ, stichtag)
                .map(SvSatz::getProzent)
                .orElse(BigDecimal.ZERO);
    }

    private static BigDecimal nz(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private static BigDecimal prozentVon(BigDecimal basis, BigDecimal prozent) {
        if (basis == null || prozent == null) return BigDecimal.ZERO;
        return basis.multiply(prozent).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    /** Sozialversicherungs-Sätze zum Jahresbeginn (Prozent). */
    public static final class SvKontext {
        BigDecimal kvGesamt = BigDecimal.ZERO;
        BigDecimal pvGesamt = BigDecimal.ZERO;
        BigDecimal rvGesamt = BigDecimal.ZERO;
        BigDecimal avGesamt = BigDecimal.ZERO;
        BigDecimal minijobAgKv = BigDecimal.ZERO;
        BigDecimal minijobAgRv = BigDecimal.ZERO;
        BigDecimal minijobAgPauschal = BigDecimal.ZERO;
        BigDecimal u1 = BigDecimal.ZERO;
        BigDecimal u2 = BigDecimal.ZERO;
        BigDecimal insolvenzgeldUmlage = BigDecimal.ZERO;
    }
}
