// Kleine reine Hilfen der Seite „Firma“.
import { seitenAdresse } from '../../lib/holeSeite';
import type { FirmaReiter, SteuerberaterUnterreiter } from './firmaTypen';

/** Jahre für die Jahr-Auswahl: aktuelles Jahr plus Lohn- und BWA-Jahre, neueste zuerst. */
export function jahreZusammenfuehren(aktuellesJahr: number, lohnJahre: unknown, bwaJahre: unknown): number[] {
    const jahre = new Set<number>([aktuellesJahr]);
    if (Array.isArray(lohnJahre)) lohnJahre.forEach((y: number) => jahre.add(y));
    if (Array.isArray(bwaJahre)) bwaJahre.forEach((y: number) => jahre.add(y));
    return Array.from(jahre).sort((a, b) => b - a);
}

/** Lohnabrechnungen je Seite in der Liste „Lohnabrechnungen im System“. */
export const LOHNABRECHNUNGEN_JE_SEITE = 25;

/**
 * Adresse einer Seite der Liste „Lohnabrechnungen im System“.
 * `steuerberater` ist 'ALL' oder die id eines Steuerberaters, `monat` 'alle' oder 1 … 12.
 */
export const lohnabrechnungenAdresse = (steuerberater: string, jahr: number, monat: string, seite: number): string =>
    seitenAdresse('/api/lohnabrechnungen/suche', {
        jahr,
        monat: monat === 'alle' ? null : monat,
        steuerberaterId: steuerberater === 'ALL' ? null : steuerberater,
    }, seite, LOHNABRECHNUNGEN_JE_SEITE);

/** Betrag mit zwei Nachkommastellen, ohne Währungszeichen (z. B. „12.345,60“). */
export const formatiereBetrag = (betrag: number): string =>
    betrag.toLocaleString('de-DE', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

/**
 * Meldung aus dem Text einer Fehlerantwort: `message` aus JSON, sonst `ersatz`;
 * ist der Text kein auswertbares JSON, entscheidet `beiKeinemJson`.
 */
export function meldungAusFehlertext(text: string, ersatz: string, beiKeinemJson: (text: string) => string): string {
    try {
        const json = JSON.parse(text);
        return json.message || ersatz;
    } catch {
        return beiKeinemJson(text);
    }
}

/** Trefferzahl über einer Liste: „1 Dokument gefunden“, sonst „n Dokumente gefunden“. */
export const trefferText = (anzahl: number, einzahl: string, mehrzahl: string): string =>
    `${anzahl} ${anzahl === 1 ? einzahl : mehrzahl} gefunden`;

const FIRMA_REITER: readonly FirmaReiter[] = ['firma', 'steuerberater', 'steuerpruefung', 'lohn-stammdaten', 'unfallversicherung'];
const UNTERREITER: readonly SteuerberaterUnterreiter[] = ['kontakte', 'lohnabrechnungen', 'bwa'];

/** Reiter aus `?reiter=`; Unbekanntes fällt auf „Firma“ zurück. */
export const leseFirmaReiter = (wert: string | null): FirmaReiter =>
    FIRMA_REITER.find(r => r === wert) ?? 'firma';

/** Unterreiter des Steuerberaters aus `?unterreiter=`; Unbekanntes fällt auf „Kontakte“ zurück. */
export const leseUnterreiter = (wert: string | null): SteuerberaterUnterreiter =>
    UNTERREITER.find(r => r === wert) ?? 'kontakte';
