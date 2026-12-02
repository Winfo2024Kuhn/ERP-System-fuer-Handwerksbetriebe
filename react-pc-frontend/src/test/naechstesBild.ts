import { act } from '@testing-library/react';

/**
 * Wartet ein Animationsbild ab. Manche Bausteine setzen den Fokus oder die
 * Auswahl erst in `requestAnimationFrame` (z. B. „Eigene Nummer“ markiert die
 * Vorschau, nach der Lieferantenwahl springt der Fokus ins Preisfeld). Tippt
 * ein Test sofort weiter, kann dieses Bild mitten ins Tippen fallen und
 * Zeichen schlucken – unter Last in der vollen Testsuite passiert das.
 */
export async function naechstesBild(): Promise<void> {
    await act(() => new Promise<void>((fertig) => requestAnimationFrame(() => fertig())));
}
