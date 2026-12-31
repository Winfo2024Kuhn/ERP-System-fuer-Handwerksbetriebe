import { istBezahlbar } from '../../../components/kasse/zahlungsartRegeln';
import { formatEur } from '../../../lib/dezimalZahl';
import type { BelegPlatz } from '../../../types';

/** Reine Regeln: Was ist der Beleg, und wo steht er nach dem Prüfen? Dieselbe Tabelle wie im Server. */

const PAPIERE = ['BELEG', 'RECHNUNG', 'GUTSCHRIFT', 'LIEFERSCHEIN', 'ANGEBOT', 'AUFTRAGSBESTAETIGUNG', 'WERKSTOFFZEUGNIS'];

export const BELEGART_TEXT: Record<string, string> = {
    RECHNUNG: 'Rechnung von einem Lieferanten', BELEG: 'Kassenbon oder Quittung', GUTSCHRIFT: 'Gutschrift',
    LIEFERSCHEIN: 'Lieferschein', ANGEBOT: 'Angebot', AUFTRAGSBESTAETIGUNG: 'Auftragsbestätigung', WERKSTOFFZEUGNIS: 'Werkstoffzeugnis',
};

export const PLATZ_TEXT: Record<BelegPlatz, string> = {
    KASSE: 'Kasse',
    KASSE_UND_RECHNUNGEN: 'Kasse und Rechnungen',
    RECHNUNGEN: 'Rechnungen',
    RECHNUNGEN_UND_OFFENE_POSTEN: 'Rechnungen und Offene Posten',
    KASSENBONS: 'Belege, Kassenbons',
    BESTELLUNGEN: 'Bestellungen',
};

/** Art des Belegs. Nicht erkannt heißt: mit Lieferant eine Rechnung, ohne ein Kassenbon (`BELEG`). */
export function belegartVon(dokumentTyp: string | null | undefined, lieferantId: number | null | undefined): string {
    if (dokumentTyp && PAPIERE.includes(dokumentTyp)) return dokumentTyp;
    return lieferantId ? 'RECHNUNG' : 'BELEG';
}

export function istKassenbon(dokumentTyp: string | null | undefined, lieferantId: number | null | undefined): boolean {
    return belegartVon(dokumentTyp, lieferantId) === 'BELEG';
}

/** Rechnung und Gutschrift gehören immer zu einem Lieferanten. */
export function istRechnung(art: string): boolean {
    return art === 'RECHNUNG' || art === 'GUTSCHRIFT';
}

export function platzVon({ art, bar, bezahlt, mitLieferant }: { art: string; bar: boolean; bezahlt: boolean; mitLieferant: boolean }): BelegPlatz {
    if (bar) return istRechnung(art) && mitLieferant ? 'KASSE_UND_RECHNUNGEN' : 'KASSE';
    if (art === 'BELEG' || !mitLieferant) return 'KASSENBONS';
    if (!istBezahlbar(art)) return 'BESTELLUNGEN';
    return bezahlt ? 'RECHNUNGEN' : 'RECHNUNGEN_UND_OFFENE_POSTEN';
}

/** Der Satz über dem Knopf: Was passiert beim Speichern? */
export function folgeSatz({ platz, bar, verlaesstKasse, bargeldDanach, unklar = false }: { platz: BelegPlatz; bar: boolean; verlaesstKasse: boolean; bargeldDanach: number | null; unklar?: boolean }): string {
    if (verlaesstKasse) return 'Kommt nicht in die Kasse. Wartet danach unter Belege, Noch zu prüfen.';
    const steht = `Steht danach in ${PLATZ_TEXT[platz]}.`;
    if (bar) return bargeldDanach === null ? steht : `${steht} Bargeld danach: ${formatEur(bargeldDanach)}.`;
    if (unklar && platz === 'RECHNUNGEN_UND_OFFENE_POSTEN') return 'Steht danach in Rechnungen. Ist sie noch nicht bezahlt, auch in Offene Posten.';
    return platz === 'RECHNUNGEN_UND_OFFENE_POSTEN' ? steht : `${steht} In die Kasse kommt nichts.`;
}
