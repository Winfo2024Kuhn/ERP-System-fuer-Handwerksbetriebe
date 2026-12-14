import { heuteIso, parseIsoDatum } from '../../lib/datum';

/** Gleicher Wortlaut wie die 400-Meldung des Servers. */
export const GEBURTSTAG_IN_ZUKUNFT = 'Der Geburtstag darf nicht in der Zukunft liegen.';

/**
 * Prüft den freiwilligen Geburtstag des Ansprechpartners (`YYYY-MM-DD`).
 * Liefert die Meldung für den Nutzer oder `null`, wenn alles passt.
 */
export function pruefeGeburtstag(iso: string | null | undefined, heute: string = heuteIso()): string | null {
    if (!iso) return null;
    if (!parseIsoDatum(iso)) return 'Bitte ein gültiges Datum für den Geburtstag wählen.';
    return iso > heute ? GEBURTSTAG_IN_ZUKUNFT : null;
}

/** Geburtstag ohne Jahr und ohne Alter: „17.12.“; leer bei fehlendem oder kaputtem Wert. */
export function geburtstagAnzeige(iso: string | null | undefined): string {
    const treffer = /^\d{4}-(\d{2})-(\d{2})$/.exec(iso ?? '');
    return treffer && parseIsoDatum(iso ?? '') ? `${treffer[2]}.${treffer[1]}.` : '';
}
