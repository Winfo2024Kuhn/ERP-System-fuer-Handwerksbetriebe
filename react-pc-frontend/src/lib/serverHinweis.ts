/**
 * Hinweis, den der Server nach einer gelungenen Aktion mitschickt (Feld `hinweis`, Text oder `null`),
 * z. B. wenn eine bezahlte Rechnung durch eine Gutschrift einen Nachlass bekommt.
 */

/** Der Hinweis nennt Rechnung und nächsten Schritt: lang genug zum Lesen und Merken. */
const HINWEIS_MS = 15_000;

interface WarnToast {
    warning: (text: string, dauerMs: number) => void;
}

/** Zeigt den Hinweis aus der Antwort als Warnung; fehlt er, passiert nichts. */
export function zeigeServerHinweis(toast: WarnToast, antwort: unknown): void {
    if (!antwort || typeof antwort !== 'object') return;
    const { hinweis } = antwort as { hinweis?: unknown };
    if (typeof hinweis === 'string' && hinweis.trim()) toast.warning(hinweis, HINWEIS_MS);
}
