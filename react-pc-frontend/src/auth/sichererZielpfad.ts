/** Längster Rücksprung-Pfad, den die Anmeldeseite annimmt (wie der Server). */
export const MAX_ZIELPFAD_LAENGE = 2000;

// Steuerzeichen (C0 und DEL): Browser entfernen Tab und Zeilenumbruch still aus
// Adressen, aus „/\t/evil.example“ würde so „//evil.example“.
// eslint-disable-next-line no-control-regex
const STEUERZEICHEN = /[\u0000-\u001f\u007f]/;

/**
 * Prüft ein Rücksprung-Ziel nach dem Anmelden (`?weiter=` oder `state.from`).
 * Gibt den Wert nur zurück, wenn er ein Pfad dieser Anwendung ist, sonst `null`:
 * genau ein führender `/` (nicht `//`, nicht `/\`), kein Schema, keine
 * Steuerzeichen, nicht die Anmeldeseite selbst, höchstens 2.000 Zeichen.
 * So kann ein fremder Link niemanden nach dem Anmelden auf eine andere Seite schicken.
 */
export function sichererZielpfad(wert: unknown): string | null {
    if (typeof wert !== 'string') return null;
    if (wert.length === 0 || wert.length > MAX_ZIELPFAD_LAENGE) return null;
    if (!wert.startsWith('/')) return null;
    if (wert[1] === '/' || wert[1] === '\\') return null;
    if (STEUERZEICHEN.test(wert)) return null;
    if (istAnmeldeseite(wert)) return null;
    return wert;
}

function istAnmeldeseite(pfad: string): boolean {
    const nachLogin = pfad.slice('/login'.length, '/login'.length + 1);
    return pfad.startsWith('/login') && (nachLogin === '' || '/?#'.includes(nachLogin));
}
