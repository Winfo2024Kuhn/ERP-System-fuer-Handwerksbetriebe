/**
 * E-Mail eines Ansprechpartners mit der Endung des Lieferanten: Im Dialog tippt man
 * nur den Teil vor dem @ („max.mustermann“), die Endung („@musterstahl.example“) kommt
 * aus der Haupt-E-Mail des Lieferanten. Gespeichert wird immer die volle Adresse.
 */

export type EmailModus = 'praefix' | 'frei';

export type PraefixErgebnis = { modus: 'praefix'; praefix: string; domain: string } | { modus: 'frei'; email: string };

/** Startzustand des Felds: Modus und gewählte Endung (leer, wenn es keine gibt). */
export interface EmailWahl {
    modus: EmailModus;
    domain: string;
}

/** `max` + `musterstahl.example` → `max@musterstahl.example`; leer, solange vor dem @ nichts steht. */
export function adresseAus(praefix: string, domain: string): string {
    const teil = praefix.trim();
    return teil ? `${teil}@${domain}` : '';
}

/** Teil vor dem @, wenn die Adresse genau auf die Domain endet; sonst `null`. */
export function praefixAus(email: string, domain: string): string | null {
    const adresse = email.trim();
    const at = adresse.lastIndexOf('@');
    if (!domain || at <= 0) return null;
    return adresse.slice(at + 1).toLowerCase() === domain.toLowerCase() ? adresse.slice(0, at) : null;
}

/** Die Endung aus `domains`, auf die die Adresse genau endet (Schreibweise egal), sonst `null`. */
export function bekannteDomain(email: string, domains: readonly string[]): string | null {
    const adresse = email.trim();
    const at = adresse.lastIndexOf('@');
    if (at <= 0) return null;
    const endung = adresse.slice(at + 1).toLowerCase();
    return domains.find(domain => domain.toLowerCase() === endung) ?? null;
}

/**
 * Wertet eine Eingabe im Feld vor dem @ aus. Leerzeichen fallen weg. Ein getipptes @
 * (allein oder mit der gewählten Endung) wird abgeschnitten, die Endung steht ja schon da.
 * Eine eingefügte Adresse mit einer anderen bekannten Endung wählt diese Endung aus;
 * mit unbekannter Endung wechselt das Feld zur freien Eingabe und behält die Adresse.
 */
export function praefixEingabe(eingabe: string, domain: string, domains: readonly string[]): PraefixErgebnis {
    const ohneLeer = eingabe.replace(/\s+/g, '');
    const at = ohneLeer.indexOf('@');
    if (at < 0) return { modus: 'praefix', praefix: ohneLeer, domain };
    const praefix = ohneLeer.slice(0, at);
    const rest = ohneLeer.slice(at + 1);
    if (!rest || rest.toLowerCase() === domain.toLowerCase()) return { modus: 'praefix', praefix, domain };
    const andere = bekannteDomain(ohneLeer, domains);
    if (andere) return { modus: 'praefix', praefix, domain: andere };
    return { modus: 'frei', email: ohneLeer };
}

/** Beim Zurückschalten auf die Endung des Lieferanten bleibt der Teil vor dem @ stehen. */
export function praefixFuerDomain(email: string): string {
    const adresse = email.trim();
    const at = adresse.indexOf('@');
    return at < 0 ? adresse : adresse.slice(0, at);
}

/**
 * Startzustand beim Öffnen: Ohne bekannte Endungen gibt es nur das freie Feld. Eine leere
 * Adresse beginnt mit der Haupt-Endung (erste der Liste), eine gespeicherte mit ihrer
 * Endung, wenn sie bekannt ist; sonst freies Feld mit der Haupt-Endung für den Rückweg.
 */
export function startWahl(email: string, domains: readonly string[]): EmailWahl {
    const haupt = domains[0] ?? '';
    if (!haupt) return { modus: 'frei', domain: '' };
    if (!email.trim()) return { modus: 'praefix', domain: haupt };
    const passend = bekannteDomain(email, domains);
    return passend ? { modus: 'praefix', domain: passend } : { modus: 'frei', domain: haupt };
}
