import { rundeAufCent } from '../../../lib/dezimalZahl';
import { betragMitSkonto } from '../../../lib/skonto';
import type { OffenerPosten } from '../../../types';
import { betragEntwurf, pruefeGezahlt } from '../bezahlt/gezahltBetrag';
import { offenerBetragVon } from './ausgangsrechnung';

/** Der Server lässt beim Skonto einen Cent Rundung durchgehen. */
const CENT = 0.01;

/** Was zum Rechnen gebraucht wird: aus den Offenen Posten oder aus der Rechnungsliste der Kasse. */
export type Forderung = Pick<OffenerPosten, 'offenerBetrag' | 'rechnungsbetrag' | 'gutgeschrieben' | 'skontoProzent' | 'skontoFrist' | 'betragMitSkonto'>;

export interface Zahlungserwartung {
    /** Was an diesem Tag auf dem Konto sein muss; `null`, wenn der Rechnungsbetrag fehlt. */
    betrag: number | null;
    /** Offener Betrag ohne Skonto. */
    offen: number | null;
    /** Skonto der Rechnung, auch wenn die Frist vorbei ist. */
    skonto: { prozent: number; betrag: number; mitSkonto: number; frist: string } | null;
    skontoGilt: boolean;
}

/** Rechnet aus, wie viel der Kunde zahlen muss, wenn das Geld an diesem Tag gekommen ist. */
export function erwarteZahlung(rechnung: Forderung, bezahltAm: string): Zahlungserwartung {
    const offen = offenerBetragVon(rechnung) ?? null;
    const { skontoProzent: prozent, skontoFrist: frist } = rechnung;
    if (offen === null || prozent == null || !frist) return { betrag: offen, offen, skonto: null, skontoGilt: false };
    const mitSkonto = rechnung.betragMitSkonto ?? betragMitSkonto(offen, prozent);
    const skontoGilt = bezahltAm !== '' && bezahltAm <= frist;
    return {
        betrag: skontoGilt ? mitSkonto : offen,
        offen,
        skonto: { prozent, betrag: rundeAufCent(offen - mitSkonto), mitSkonto, frist },
        skontoGilt,
    };
}

/**
 * `fehlt` > 0: Der Abzug ist nicht durch Skonto gedeckt und muss ausdrücklich erlassen werden.
 * `mehrAlsMitSkonto` > 0: In der Frist gezahlt, aber das Skonto nicht (ganz) abgezogen.
 */
export function beurteileZahlung({ offen, skonto, skontoGilt }: Zahlungserwartung, gezahlt: number): { fehlt: number; mehrAlsOffen: boolean; mehrAlsMitSkonto: number } {
    const abzug = offen === null ? 0 : rundeAufCent(offen - gezahlt);
    const gedeckt = skontoGilt && skonto !== null && abzug <= rundeAufCent(skonto.betrag + CENT);
    return {
        fehlt: abzug > 0 && !gedeckt ? abzug : 0,
        mehrAlsOffen: abzug < 0,
        mehrAlsMitSkonto: skontoGilt && skonto && abzug >= 0 ? Math.max(0, rundeAufCent(gezahlt - skonto.mitSkonto)) : 0,
    };
}

/**
 * Fehler am Datumsfeld oder `null`; dieselben Grenzen wie im Backend. `gespeichert`: Die Kasse erlaubt auch Tage
 * vor dem Rechnungsdatum. So ein Datum darf beim Bearbeiten stehen bleiben.
 */
export function pruefeZahltag(bezahltAm: string, rechnungsdatum: string | undefined, heute: string, gespeichert?: string): string | null {
    if (!bezahltAm) return 'Trag ein, wann das Geld gekommen ist.';
    if (bezahltAm > heute) return 'Das Datum liegt in der Zukunft.';
    if (rechnungsdatum && bezahltAm !== gespeichert && bezahltAm < rechnungsdatum.slice(0, 10)) return 'Das Datum liegt vor dem Rechnungsdatum.';
    return null;
}

export interface ZahlungEntwurf {
    bezahltAm: string;
    /** Getippter Betrag; `null`: Es gilt der berechnete Betrag und das Feld ist zu. */
    eigenerBetrag: string | null;
    restErlassen: boolean;
}

export interface Zahlungsstand extends ReturnType<typeof beurteileZahlung> {
    erwartung: Zahlungserwartung;
    /** Das Betragsfeld ist offen: anderer Betrag oder kein bekannter Rechnungsbetrag. */
    feldOffen: boolean;
    /** Betrag, der gespeichert würde; `null`, solange die Eingabe nicht passt. */
    gezahlt: number | null;
    betragFehler: string | null;
    /** Es fehlt Geld, und der Rest ist noch nicht erlassen. */
    restOffen: boolean;
}

/** Alles, was der Dialog zu Datum und Betrag wissen muss. */
export function werteZahlung(forderung: Forderung, { bezahltAm, eigenerBetrag, restErlassen }: ZahlungEntwurf): Zahlungsstand {
    const erwartung = erwarteZahlung(forderung, bezahltAm);
    const feldOffen = eigenerBetrag !== null || erwartung.betrag === null;
    const geprueft = feldOffen ? pruefeGezahlt(eigenerBetrag ?? '') : { wert: erwartung.betrag ?? 0 };
    const gezahlt = 'wert' in geprueft ? geprueft.wert : null;
    const urteil = gezahlt === null ? { fehlt: 0, mehrAlsOffen: false, mehrAlsMitSkonto: 0 } : beurteileZahlung(erwartung, gezahlt);
    return { erwartung, feldOffen, gezahlt, betragFehler: 'fehler' in geprueft ? geprueft.fehler : null, restOffen: urteil.fehlt > 0 && !restErlassen, ...urteil };
}

/** Womit der Dialog beginnt: beim Haken mit heute, beim Bearbeiten mit der gespeicherten Zahlung. */
export function startEntwurf(rechnung: OffenerPosten, heute: string): ZahlungEntwurf {
    const bezahltAm = rechnung.bezahlt ? rechnung.bezahltAm?.slice(0, 10) ?? '' : heute;
    const gezahlt = rechnung.bezahlt ? rechnung.gezahltBrutto ?? null : null;
    const weichtAb = gezahlt !== null && Math.abs(gezahlt - (erwarteZahlung(rechnung, bezahltAm).betrag ?? 0)) >= 0.005;
    return {
        bezahltAm,
        eigenerBetrag: weichtAb ? betragEntwurf(gezahlt) : null,
        restErlassen: weichtAb && rechnung.abzugArt === 'NACHLASS',
    };
}

/**
 * Anderes Datum. Ist schon ein Geldeingang gespeichert, bleibt er stehen und wird zum eigenen Betrag: Das neue Datum
 * darf ihn nicht durch den berechneten ersetzen. Die Zusage, den Rest zu erlassen, gilt danach nicht mehr.
 */
export function mitDatum(entwurf: ZahlungEntwurf, rechnung: OffenerPosten, bezahltAm: string): ZahlungEntwurf {
    const gespeichert = rechnung.bezahlt && rechnung.gezahltBrutto != null ? betragEntwurf(rechnung.gezahltBrutto) : null;
    return { bezahltAm, eigenerBetrag: entwurf.eigenerBetrag ?? gespeichert, restErlassen: false };
}

/** An der Rechnung steht, wann oder wie viel gezahlt wurde. */
export const hatZahlung = (rechnung: OffenerPosten): boolean => rechnung.bezahltAm != null || rechnung.gezahltBrutto != null;

/** Die Gutschrift deckt die ganze Rechnung: erledigt, ohne dass Geld kommen muss. */
export const istDurchGutschriftErledigt = (rechnung: OffenerPosten): boolean =>
    (rechnung.gutgeschrieben ?? 0) > 0 && (offenerBetragVon(rechnung) ?? 0) <= 0;

export const ABZUG_NAME = { SKONTO: 'Skonto', NACHLASS: 'Nachlass' } as const;
