/**
 * Erfolgsrechnung der Erfolgsanalyse: nur echtes Geld.
 * „Bleibt übrig“ = gestellte Kundenrechnungen (netto) − Skonto & Nachlässe − Eingangsrechnungen
 * − Kassenbons & Barausgaben − gezahlte Löhne − feste Kosten. Kassenbons & Barausgaben sind geprüfte Belege ohne Lieferantenrechnung,
 * der Server schließt Doppeltes aus.
 * Den Umsatz liefert der Server schon netto (gebuchte oder verschickte Rechnungen nach Rechnungsdatum,
 * Gutschriften und Stornos verrechnet); hier wird nichts mehr zurückgerechnet.
 * Stunden × Stundensatz zählt hier nicht (das ist die Nachkalkulation je Projekt).
 */
import type { MonatsumsatzDto } from './erfolgsanalyseTypen';

export interface ErfolgsSumme {
    /** Umsatz netto. */
    netto: number;
    /** Skonto & Nachlässe, netto: mindert „Bleibt übrig“, zählt aber nicht als Ausgabe. */
    kundenabzuege: number;
    /** Eingangsrechnungen netto. */
    einkauf: number;
    /** Kassenbons & Barausgaben ohne Lieferantenrechnung. */
    belegausgaben: number;
    /** `null`, wenn die Lohnzahlen nicht sichtbar sind (kein Admin). */
    loehne: number | null;
    /** Feste Kosten ohne Rechnung; `null` = nicht sichtbar (zählt dann wie 0). */
    festeKosten: number | null;
    ausgaben: number | null;
    bleibtUebrig: number | null;
}

const umsatzVon = (m: MonatsumsatzDto) => m.diesesJahr || 0;
const belegausgabenVon = (m: MonatsumsatzDto) => m.belegausgaben || 0;
const kundenabzuegeVon = (m: MonatsumsatzDto) => m.kundenabzuege || 0;
const festeKostenVon = (m: MonatsumsatzDto) => m.festeKosten ?? 0;

/**
 * Bis zu welchem Monat ein Jahr zählt: im laufenden Jahr der aktuelle Monat, in früheren
 * Jahren alle zwölf, in künftigen keiner. Sonst zögen feste Kosten künftiger Monate
 * „Bleibt übrig“ schon heute nach unten.
 */
export function letzterGezaehlterMonat(jahr: number, heute: Date = new Date()): number {
    if (jahr < heute.getFullYear()) return 12;
    if (jahr > heute.getFullYear()) return 0;
    return heute.getMonth() + 1;
}

/** Summen für das Jahr bis `letzterMonat` (`monat` = null) oder genau einen Monat. */
export function berechneErfolg(monate: MonatsumsatzDto[], monat: number | null, letzterMonat = 12): ErfolgsSumme {
    const relevant = monat == null ? monate.filter(m => m.monat <= letzterMonat) : monate.filter(m => m.monat === monat);

    const netto = relevant.reduce((s, m) => s + umsatzVon(m), 0);
    const kundenabzuege = relevant.reduce((s, m) => s + kundenabzuegeVon(m), 0);
    const einkauf = relevant.reduce((s, m) => s + (m.lieferantenkosten || 0), 0);
    const belegausgaben = relevant.reduce((s, m) => s + belegausgabenVon(m), 0);
    const loehne = relevant.some(m => m.lohnkosten === null)
        ? null
        : relevant.reduce((s, m) => s + (m.lohnkosten ?? 0), 0);
    const festeKostenSumme = relevant.reduce((s, m) => s + festeKostenVon(m), 0);
    const festeKosten = relevant.some(m => m.festeKosten == null) ? null : festeKostenSumme;
    const ausgaben = loehne === null ? null : einkauf + belegausgaben + loehne + festeKostenSumme;

    return {
        netto,
        kundenabzuege,
        einkauf,
        belegausgaben,
        loehne,
        festeKosten,
        ausgaben,
        bleibtUebrig: ausgaben === null ? null : netto - kundenabzuege - ausgaben,
    };
}

/**
 * „Bleibt übrig“ je Monat in der Reihenfolge der Eingabe; `null`, wo die Lohnzahl fehlt
 * oder der Monat nach `letzterMonat` liegt (noch nicht gelaufen).
 */
export function bleibtUebrigJeMonat(monate: MonatsumsatzDto[], letzterMonat = 12): (number | null)[] {
    return monate.map(m => (m.lohnkosten === null || m.monat > letzterMonat
        ? null
        : umsatzVon(m) - kundenabzuegeVon(m) - (m.lieferantenkosten || 0) - belegausgabenVon(m) - m.lohnkosten - festeKostenVon(m)));
}
