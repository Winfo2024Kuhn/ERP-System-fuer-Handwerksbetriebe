import { isoDatum } from '../../lib/datum';
import { istReineEinzelAdresse } from '../../lib/emailAddress';

/** Ansprechpartner, wie ihn `/api/{lieferanten|kunden}/{id}/ansprechpartner` liefert. */
export interface Ansprechpartner {
    id: number;
    /** HERR, FRAU, DAMEN_HERREN, FAMILIE (wie `ANREDE_AUSWAHL`) oder null. */
    anrede: string | null;
    vorname: string | null;
    nachname: string;
    /** Freier Text, z. B. „Außendienst“, „Innendienst“, „Buchhaltung“. */
    aufgabe: string | null;
    telefon: string | null;
    mobiltelefon: string | null;
    email: string | null;
    notiz: string | null;
    /** `YYYY-MM-DD`, freiwillig; erscheint im Kalender (ohne Alter). Fehlt bei älterem Server. */
    geburtstag?: string | null;
    /** Nur beim Kunden: Name und Anrede dieser Person stehen auf Dokumenten und in E-Mails. */
    hauptansprechpartner?: boolean;
}

/** Body für POST/PUT: dieselben Felder ohne `id` und ohne `hauptansprechpartner`, leere Felder als `null`. */
export type AnsprechpartnerAnfrage = Omit<Ansprechpartner, 'id' | 'nachname' | 'hauptansprechpartner'> & { nachname: string };

/** Formularstand im Dialog: alles als Text, leer statt null. */
export type AnsprechpartnerEntwurf = { [K in keyof AnsprechpartnerAnfrage]-?: string };

export type EntwurfFeld = keyof AnsprechpartnerEntwurf;

/** Höchstlängen wie im Backend (API-Vertrag). */
type TextFeld = Exclude<EntwurfFeld, 'anrede' | 'geburtstag'>;

export const MAX_LAENGE: Readonly<Record<TextFeld, number>> = {
    vorname: 100,
    nachname: 255,
    aufgabe: 100,
    telefon: 50,
    mobiltelefon: 50,
    email: 255,
    notiz: 1000,
};

const FELD_NAME: Readonly<Record<TextFeld, string>> = {
    vorname: 'Der Vorname',
    nachname: 'Der Nachname',
    aufgabe: 'Die Aufgabe',
    telefon: 'Die Telefonnummer',
    mobiltelefon: 'Die Handynummer',
    email: 'Die E-Mail-Adresse',
    notiz: 'Die Notiz',
};

/** Anrede vor dem Namen in Listen; DAMEN_HERREN passt zu keiner einzelnen Person. */
const ANREDE_VOR_NAME: Readonly<Record<string, string>> = { HERR: 'Herr', FRAU: 'Frau', FAMILIE: 'Familie' };

export function leererEntwurf(): AnsprechpartnerEntwurf {
    return { anrede: '', vorname: '', nachname: '', aufgabe: '', telefon: '', mobiltelefon: '', email: '', notiz: '', geburtstag: '' };
}

export function entwurfAus(ap: Ansprechpartner): AnsprechpartnerEntwurf {
    return {
        anrede: ap.anrede ?? '',
        vorname: ap.vorname ?? '',
        nachname: ap.nachname ?? '',
        aufgabe: ap.aufgabe ?? '',
        telefon: ap.telefon ?? '',
        mobiltelefon: ap.mobiltelefon ?? '',
        email: ap.email ?? '',
        notiz: ap.notiz ?? '',
        geburtstag: ap.geburtstag ?? '',
    };
}

/** „Herr Max Mustermann“; leere Teile fallen weg. */
export function anzeigeName(ap: Pick<Ansprechpartner, 'anrede' | 'vorname' | 'nachname'>): string {
    const anrede = ANREDE_VOR_NAME[(ap.anrede ?? '').trim().toUpperCase()];
    return [anrede, ap.vorname?.trim(), ap.nachname?.trim()].filter(Boolean).join(' ');
}

export interface EntwurfFehler {
    feld: EntwurfFeld;
    meldung: string;
}

/**
 * Prüft den Entwurf vor dem Speichern: Nachname ist Pflicht, eine eingetragene
 * E-Mail-Adresse muss eine einzelne gültige Adresse sein, kein Feld ist länger
 * als im Backend erlaubt, ein Geburtstag liegt nicht nach `heute` (`YYYY-MM-DD`).
 * Liefert den ersten Fehler oder `null`.
 */
export function pruefeEntwurf(entwurf: AnsprechpartnerEntwurf, heute: string = isoDatum(new Date())): EntwurfFehler | null {
    if (!entwurf.nachname.trim()) return { feld: 'nachname', meldung: 'Bitte einen Nachnamen eintragen.' };
    for (const feld of Object.keys(MAX_LAENGE) as (keyof typeof MAX_LAENGE)[]) {
        const max = MAX_LAENGE[feld];
        if (entwurf[feld].trim().length > max) {
            return { feld, meldung: `${FELD_NAME[feld]} ist zu lang (höchstens ${max} Zeichen).` };
        }
    }
    const email = entwurf.email.trim();
    if (email && !istReineEinzelAdresse(email)) {
        return { feld: 'email', meldung: 'Die E-Mail-Adresse sieht nicht richtig aus (Beispiel: name@firma.de).' };
    }
    if (entwurf.geburtstag && entwurf.geburtstag > heute) {
        return { feld: 'geburtstag', meldung: 'Der Geburtstag darf nicht in der Zukunft liegen.' };
    }
    return null;
}

/** Baut den Request-Body: Text gekürzt, leere Felder als `null`. */
export function zuAnfrage(entwurf: AnsprechpartnerEntwurf): AnsprechpartnerAnfrage {
    const wert = (text: string) => text.trim() || null;
    return {
        anrede: wert(entwurf.anrede),
        vorname: wert(entwurf.vorname),
        nachname: entwurf.nachname.trim(),
        aufgabe: wert(entwurf.aufgabe),
        telefon: wert(entwurf.telefon),
        mobiltelefon: wert(entwurf.mobiltelefon),
        email: wert(entwurf.email),
        notiz: wert(entwurf.notiz),
        geburtstag: wert(entwurf.geburtstag),
    };
}
