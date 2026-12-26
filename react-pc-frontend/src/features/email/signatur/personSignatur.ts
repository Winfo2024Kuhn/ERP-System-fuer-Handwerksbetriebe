/**
 * Persönliche Angaben einer Signatur. Je Feld gilt: `null` = automatischer Wert
 * (aus Mitarbeiterdaten, Postfach oder Firmenstandard), `""` = bewusst leer,
 * sonst der selbst eingetragene Wert.
 */

export const PERSON_FELDER = ['name', 'position', 'abteilung', 'telefon', 'mobil', 'email', 'fotoUrl'] as const;
export type PersonFeld = typeof PERSON_FELDER[number];

/** Automatische Werte, nie `null`; gibt es keinen, ist er leer. */
export type Person = Record<PersonFeld, string>;
/** Eigene Werte des Benutzers, `null` = automatisch. */
export type EigenePerson = Record<PersonFeld, string | null>;

export interface PersonSignatur {
    profilId: number;
    firmenstandardVorhanden: boolean;
    mitarbeiterZugewiesen: boolean;
    /** Zeigt der Aufbau des Firmenstandards ein Foto? */
    fotoMoeglich: boolean;
    vorgabe: Person;
    eigene: EigenePerson;
    /** Aktuelle Signatur; ohne Firmenstandard die bisherige, sonst `null`. */
    html: string | null;
}

export interface Herkunft {
    art: 'automatisch' | 'eigen';
    text: string;
}

export const anzeigeWert = (eigene: EigenePerson, vorgabe: Person, feld: PersonFeld): string => eigene[feld] ?? vorgabe[feld];

/** Setzt einen Wert. Steht damit wieder der automatische Wert da, gilt das Feld auch als automatisch. */
export function mitWert(eigene: EigenePerson, vorgabe: Person, feld: PersonFeld, wert: string | null): EigenePerson {
    return { ...eigene, [feld]: wert === vorgabe[feld] ? null : wert };
}

const QUELLE: Record<PersonFeld, string> = {
    name: 'Aus den Mitarbeiterdaten',
    position: 'Aus den Mitarbeiterdaten',
    abteilung: 'Aus den Mitarbeiterdaten',
    telefon: 'Automatisch: Firma oder Mitarbeiterdaten',
    mobil: 'Aus den Mitarbeiterdaten',
    email: 'Automatisch: Postfach oder Firma',
    fotoUrl: 'Aus den Mitarbeiterdaten',
};

/** Woher der angezeigte Wert kommt. `null`, wenn es für das Feld keinen automatischen Wert gibt. */
export function herkunft(eigene: EigenePerson, vorgabe: Person, feld: PersonFeld, mitarbeiterZugewiesen: boolean): Herkunft | null {
    if (!vorgabe[feld]) return null;
    const wert = eigene[feld];
    if (wert === '') return { art: 'eigen', text: 'Bewusst leer gelassen' };
    if (wert !== null) return { art: 'eigen', text: 'Selbst eingetragen' };
    if (feld === 'name' && !mitarbeiterZugewiesen) return { art: 'automatisch', text: 'Anzeigename des Benutzers' };
    return { art: 'automatisch', text: QUELLE[feld] };
}

export const gleichePerson = (a: EigenePerson, b: EigenePerson): boolean => PERSON_FELDER.every((feld) => a[feld] === b[feld]);
