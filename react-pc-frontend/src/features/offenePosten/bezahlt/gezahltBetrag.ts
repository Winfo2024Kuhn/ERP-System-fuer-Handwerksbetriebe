import { parseDecimal } from '../../../lib/dezimalZahl';
import { istGutschrift, type Eingangsrechnung } from '../eingangsrechnung';

/** Gleicher Wortlaut wie der Server (400 bei `PUT …/bezahlt` und `PATCH …/gezahlt`). */
export const BETRAG_FEHLT = 'Bitte gib einen Betrag über 0 € ein.';
const HOECHSTBETRAG = 99_999_999.99;

/** `bezahlt`: Haken gesetzt; `aendern`: Betrag einer schon bezahlten Rechnung ändern. */
export type BezahltModus = 'bezahlt' | 'aendern';

type BetragAngaben = Pick<Eingangsrechnung,
    'betragBrutto' | 'skontoProzent' | 'skontoFrist' | 'skontoAbgelaufen' | 'tatsaechlichGezahlt' | 'bezahlt'>
    & Partial<Pick<Eingangsrechnung, 'typ' | 'vorschlagGezahltBrutto' | 'betragMitSkonto'>>;

export interface SkontoWahl {
    brutto: number;
    mitSkonto: number;
    prozent: number;
    frist: string | null;
    fristAbgelaufen: boolean;
}

/** Betrag für ein Eingabefeld: „1166,20“ (zwei Stellen, Komma, ohne Tausenderpunkt). */
export function betragEntwurf(wert: number): string {
    return wert.toFixed(2).replace('.', ',');
}

/** Prüft einen getippten Betrag wie der Server: über 0, höchstens zwei Nachkommastellen. */
export function pruefeGezahlt(entwurf: string): { wert: number } | { fehler: string } {
    const text = entwurf.trim();
    if (!text) return { fehler: BETRAG_FEHLT };
    const wert = parseDecimal(text);
    if (wert === null) return { fehler: 'Bitte gib den Betrag als Zahl ein, z. B. 1166,20.' };
    if (wert <= 0) return { fehler: BETRAG_FEHLT };
    if (Math.abs(wert * 100 - Math.round(wert * 100)) > 1e-6) {
        return { fehler: 'Bitte höchstens zwei Stellen nach dem Komma eingeben.' };
    }
    if (wert > HOECHSTBETRAG) return { fehler: 'Der Betrag ist zu groß.' };
    return { wert };
}

/**
 * Schnellwahl „Mit Skonto / Voller Betrag“, wenn die Rechnung Skonto hat. Der Skonto-Betrag kommt
 * immer vom Server (`betragMitSkonto`), damit beide Seiten auf den Cent gleich rechnen.
 */
export function skontoWahl(rechnung: BetragAngaben): SkontoWahl | null {
    const { betragBrutto: brutto, skontoProzent: prozent, betragMitSkonto: mitSkonto } = rechnung;
    if (brutto == null || prozent == null || prozent <= 0 || mitSkonto == null) return null;
    return { brutto, mitSkonto, prozent, frist: rechnung.skontoFrist, fristAbgelaufen: rechnung.skontoAbgelaufen };
}

/** Startwert im Dialog: beim Ändern der gespeicherte Betrag, sonst der Vorschlag des Servers. */
export function vorbelegung(rechnung: BetragAngaben, modus: BezahltModus): string {
    const wert = modus === 'aendern'
        ? rechnung.tatsaechlichGezahlt ?? rechnung.vorschlagGezahltBrutto ?? rechnung.betragBrutto
        : rechnung.vorschlagGezahltBrutto ?? rechnung.betragBrutto;
    return wert == null ? '' : betragEntwurf(wert);
}

/** „gezahlt: …“ in der Zeile nur, wenn der gezahlte Betrag vom Rechnungsbetrag abweicht. */
export function zeigeGezahlt(rechnung: BetragAngaben): boolean {
    if (!rechnung.bezahlt || rechnung.tatsaechlichGezahlt == null || istGutschrift(rechnung)) return false;
    return rechnung.betragBrutto == null || Math.abs(rechnung.tatsaechlichGezahlt - rechnung.betragBrutto) >= 0.005;
}

/** Mehr bezahlt als auf der Rechnung steht (z. B. Mahngebühr): Hinweis, kein Fehler. */
export function mehrAlsRechnung(wert: number, brutto: number | null | undefined): boolean {
    return brutto != null && wert - brutto >= 0.005;
}
