/**
 * E-Mail eines Ansprechpartners mit der Endung des Lieferanten: Im Dialog tippt man
 * nur den Teil vor dem @ („max.mustermann“), die Endung („@musterstahl.example“) kommt
 * aus der Haupt-E-Mail des Lieferanten. Gespeichert wird immer die volle Adresse.
 */

export type EmailModus = 'praefix' | 'frei';

export type PraefixErgebnis = { modus: 'praefix'; praefix: string } | { modus: 'frei'; email: string };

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

/**
 * Wertet eine Eingabe im Feld vor dem @ aus. Leerzeichen fallen weg. Ein getipptes @
 * (allein oder mit der eigenen Domain) wird abgeschnitten, die Endung steht ja schon da.
 * Wird eine ganze Adresse mit fremder Domain eingefügt, wechselt das Feld zur freien
 * Eingabe und behält die Adresse.
 */
export function praefixEingabe(eingabe: string, domain: string): PraefixErgebnis {
    const ohneLeer = eingabe.replace(/\s+/g, '');
    const at = ohneLeer.indexOf('@');
    if (at < 0) return { modus: 'praefix', praefix: ohneLeer };
    const rest = ohneLeer.slice(at + 1);
    if (!rest || rest.toLowerCase() === domain.toLowerCase()) return { modus: 'praefix', praefix: ohneLeer.slice(0, at) };
    return { modus: 'frei', email: ohneLeer };
}

/** Beim Zurückschalten auf die Endung des Lieferanten bleibt der Teil vor dem @ stehen. */
export function praefixFuerDomain(email: string): string {
    const adresse = email.trim();
    const at = adresse.indexOf('@');
    return at < 0 ? adresse : adresse.slice(0, at);
}

/** Mit Endung beginnen, wenn es eine gibt und die gespeicherte Adresse leer ist oder dazu passt. */
export function startModus(email: string, domain: string): EmailModus {
    if (!domain) return 'frei';
    return !email.trim() || praefixAus(email, domain) !== null ? 'praefix' : 'frei';
}
