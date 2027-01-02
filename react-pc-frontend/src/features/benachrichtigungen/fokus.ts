/** Kennzeichnet die Knöpfe, mit denen eine Zeile verschwindet. */
export const WEGKLICK_KNOPF = { 'data-wegklicken': '' } as const;

/**
 * Vor dem Verschwinden einer Zeile: Fokus auf den Knopf der nächsten (sonst der
 * vorigen) Zeile im Abschnitt, notfalls auf die Überschrift. So lässt sich eine
 * Liste per Tastatur abarbeiten, ohne jedes Mal von oben anzufangen.
 */
export function fokusWeiter(knopf: HTMLElement) {
    const abschnitt = knopf.closest('section');
    const knoepfe = [...(abschnitt?.querySelectorAll<HTMLElement>('[data-wegklicken]') ?? [])];
    // Beim Haken einer Sammelzeile verschwinden auch die Knöpfe der Einträge darunter.
    const zeile = knopf.closest('li');
    const stelle = knoepfe.indexOf(knopf);
    const bleibt = (k: HTMLElement) => !zeile?.contains(k);
    const ziel = knoepfe.slice(stelle + 1).find(bleibt)
        ?? knoepfe.slice(0, stelle).reverse().find(bleibt)
        ?? abschnitt?.querySelector<HTMLElement>('h2');
    ziel?.focus();
}
