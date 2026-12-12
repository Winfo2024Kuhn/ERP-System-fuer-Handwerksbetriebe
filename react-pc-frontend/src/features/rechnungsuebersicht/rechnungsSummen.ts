/**
 * Kennzahlen der Rechnungsübersicht (Kacheln über den Tabellen), als reine Funktionen.
 * Gezählt wird netto (Nutzerentscheid 12.12.2026, Issue #504); Gutschriften und Stornorechnungen
 * kommen vom Server negativ und ziehen so ab, ohne dass hier ein Vorzeichen gedreht wird.
 */
import type { AusgangsrechnungDto, EingangsrechnungDto } from './rechnungsuebersichtTypen';

export interface NettoBrutto {
    netto: number;
    brutto: number;
}

export interface RechnungsKennzahlen {
    /** Summe aller angezeigten Rechnungen. */
    summe: NettoBrutto;
    anzahl: number;
    bezahlt: number;
    offen: number;
    /** Nettosumme der offenen Rechnungen. */
    offenNetto: number;
    /** Rechnungen mit Bruttobetrag, aber ohne Nettobetrag (Altdaten): fehlen in der Nettosumme. */
    ohneNetto: number;
}

interface Zeile {
    netto: number | null | undefined;
    brutto: number | null | undefined;
    bezahlt: boolean;
    offen: boolean;
}

const zahl = (v: number | null | undefined): number => (typeof v === 'number' && Number.isFinite(v) ? v : 0);
const hat = (v: number | null | undefined): boolean => typeof v === 'number' && Number.isFinite(v);

function kennzahlen(zeilen: Zeile[]): RechnungsKennzahlen {
    const offene = zeilen.filter(z => z.offen);
    return {
        summe: {
            netto: zeilen.reduce((s, z) => s + zahl(z.netto), 0),
            brutto: zeilen.reduce((s, z) => s + zahl(z.brutto), 0),
        },
        anzahl: zeilen.length,
        bezahlt: zeilen.filter(z => z.bezahlt).length,
        offen: offene.length,
        offenNetto: offene.reduce((s, z) => s + zahl(z.netto), 0),
        ohneNetto: zeilen.filter(z => !hat(z.netto) && hat(z.brutto)).length,
    };
}

/** Kundenrechnungen: offen = ausdrücklich nicht bezahlt und weder storniert noch Stornorechnung. */
export function ausgangKennzahlen(rechnungen: AusgangsrechnungDto[]): RechnungsKennzahlen {
    return kennzahlen(rechnungen.map(r => ({
        netto: r.nettoBetrag,
        brutto: r.bruttoBetrag,
        bezahlt: r.bezahlt === true,
        offen: r.bezahlt === false && !r.storniert && !r.storno,
    })));
}

/** Lieferantenrechnungen: offen = nicht bezahlt. */
export function eingangKennzahlen(rechnungen: EingangsrechnungDto[]): RechnungsKennzahlen {
    return kennzahlen(rechnungen.map(r => ({
        netto: r.betragNetto,
        brutto: r.betragBrutto,
        bezahlt: r.bezahlt,
        offen: !r.bezahlt,
    })));
}
