import { briefanrede } from '../../lib/briefanrede';
import type { Ansprechpartner } from './ansprechpartnerEntwurf';

type MitName = Pick<Ansprechpartner, 'vorname' | 'nachname'>;

/** „Max Mustermann“, so wie der Name auf Dokumenten und in Mailvorlagen steht. */
export function vollerName({ vorname, nachname }: MitName): string {
    return [vorname?.trim(), nachname?.trim()].filter(Boolean).join(' ');
}

/** Eintrag in Auswahllisten: „Max Mustermann · Bauleiter“. */
export function auswahlText(ap: MitName & Pick<Ansprechpartner, 'aufgabe'>): string {
    return [vollerName(ap), ap.aufgabe?.trim()].filter(Boolean).join(' · ');
}

/** Briefanrede einer Person ohne Komma; ohne Anrede „Sehr geehrte Damen und Herren“. */
export function anredeAn(ap: MitName & Pick<Ansprechpartner, 'anrede'>): string {
    return briefanrede(ap.anrede, vollerName(ap));
}

/**
 * Alle Anreden, die das Programm für diesen Kunden gesetzt haben kann: für jede Person
 * und für den Kundennamen (Vorlagen aus der Zeit ohne Ansprechpartner), je Anrede-Art.
 */
export function moeglicheAnreden(liste: readonly MitName[], kundenName: string | undefined): string[] {
    const namen = [...liste.flatMap(ap => [vollerName(ap), ap.nachname]), kundenName];
    return [...new Set([briefanrede(null, null), ...namen.flatMap(name => ['HERR', 'FRAU', 'FAMILIE'].map(art => briefanrede(art, name)))])];
}
