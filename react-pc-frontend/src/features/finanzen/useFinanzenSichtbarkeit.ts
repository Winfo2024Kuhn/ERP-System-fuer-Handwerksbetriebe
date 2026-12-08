import { erzeugeBerechtigungsSpeicher } from '../../lib/berechtigungsSpeicher';

/** Darf der angemeldete PC-Benutzer den Bereich „Finanzen & Controlling“ sehen? Fehler zählen als „nein“. */
async function ladeFinanzenSichtbarkeit(): Promise<boolean> {
    const res = await fetch('/api/finanzen/sichtbarkeit');
    if (!res.ok) return false;
    const daten = await res.json();
    return daten?.darfFinanzenSehen === true;
}

/**
 * Sieht der angemeldete Benutzer den Menü-Bereich „Finanzen & Controlling“?
 *
 * <p>`null`, solange noch geprüft wird, danach `true`/`false`. Menü, Seitenschutz und
 * Handy-Navigation teilen sich eine Anfrage. {@link setzeFinanzenSichtbarkeitZurueck}
 * leert den Speicher (Benutzerwechsel, geänderte Abteilungsrechte).</p>
 */
const speicher = erzeugeBerechtigungsSpeicher(ladeFinanzenSichtbarkeit);

export const setzeFinanzenSichtbarkeitZurueck = speicher.setzeZurueck;

export const useFinanzenSichtbarkeit = speicher.useBerechtigung;
