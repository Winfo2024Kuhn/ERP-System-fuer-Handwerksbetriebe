import { validateMoneyDraft } from '../../finanzen/moneyDrafts';

/** Getippter Betrag als Zahl über 0, sonst `null`. */
export function betragAus(text: string): number | null {
    const geprueft = validateMoneyDraft(text);
    return geprueft.valid && geprueft.value !== null && geprueft.value > 0 ? geprueft.value : null;
}

/** Warum der Betrag noch nicht passt; `null` = passt. */
export function betragFehlt(text: string): string | null {
    if (!text.trim()) return 'Der Betrag fehlt noch.';
    return betragAus(text) === null ? 'Der Betrag passt nicht. Schreib ihn so: 1.234,50' : null;
}
