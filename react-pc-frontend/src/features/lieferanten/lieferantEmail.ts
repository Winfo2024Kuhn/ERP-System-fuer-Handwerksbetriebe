import { domainVon, extractEmailAddress, istReineEinzelAdresse } from '../../lib/emailAddress';
import { istFreemailDomain } from '../../lib/freemailDomains';

/**
 * E-Mail-Adressen eines Lieferanten (`kundenEmails`): Der erste Eintrag ist die
 * Haupt-E-Mail (z. B. `info@musterstahl.example`), das Backend hält die Reihenfolge fest.
 * Weitere Adressen gibt es nur noch aus der Zeit vor den Ansprechpartnern; neue legt
 * die Oberfläche nicht mehr an, sie lassen sich aber entfernen.
 */

/** Höchstlänge einer Adresse wie im Backend. */
const MAX_LAENGE_EMAIL = 255;

const gleicheAdresse = (a: string, b: string) =>
    extractEmailAddress(a).toLowerCase() === extractEmailAddress(b).toLowerCase();

export function teileKundenEmails(kundenEmails: string[] | undefined): { haupt: string; weitere: string[] } {
    const [haupt = '', ...weitere] = kundenEmails ?? [];
    return { haupt, weitere };
}

/**
 * Baut die Liste zum Speichern: Haupt-E-Mail vorn (falls eingetragen), dahinter die
 * weiteren Adressen ohne Dublette der Haupt-E-Mail. Ist das Feld leer, rückt keine
 * weitere Adresse von selbst zur Haupt-E-Mail auf.
 */
export function kundenEmailsMitHaupt(haupt: string, weitere: string[]): string[] {
    const hauptAdresse = haupt.trim();
    if (!hauptAdresse) return [...weitere];
    return [hauptAdresse, ...weitere.filter(adresse => !gleicheAdresse(adresse, hauptAdresse))];
}

/** Fehlertext fürs Feld „Haupt-E-Mail“ oder `null`; ein leeres Feld ist erlaubt. */
export function pruefeHauptEmail(haupt: string): string | null {
    const adresse = haupt.trim();
    if (!adresse) return null;
    if (adresse.length > MAX_LAENGE_EMAIL) return `Die Haupt-E-Mail ist zu lang (höchstens ${MAX_LAENGE_EMAIL} Zeichen).`;
    return istReineEinzelAdresse(adresse) ? null : 'Die Haupt-E-Mail sieht nicht richtig aus (Beispiel: info@firma.de).';
}

/**
 * Endung der Haupt-E-Mail (alles nach dem @), klein geschrieben. Leer, wenn es keine
 * gültige Haupt-E-Mail gibt oder sie bei einem Freemail-Anbieter liegt: Dort teilen
 * sich Mitarbeiter keine Endung, `max@gmail.com` gehört nicht zum Lieferanten.
 */
export function domainDerHauptEmail(kundenEmails: string[] | undefined): string {
    const { haupt } = teileKundenEmails(kundenEmails);
    if (!istReineEinzelAdresse(haupt)) return '';
    const domain = domainVon(haupt);
    return istFreemailDomain(domain) ? '' : domain;
}
