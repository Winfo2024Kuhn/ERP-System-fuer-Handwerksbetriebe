import { Building2, Landmark, User, type LucideIcon } from 'lucide-react';
import { ANREDE_AUSWAHL } from '../../lib/briefanrede';
import type { KundenArt } from '../../lib/kundenSteuerAngaben';

interface KundenArtText {
    titel: string;
    untertitel: string;
    /** Kurzname für Schilder in Liste und Akte. */
    kurz: string;
    symbol: LucideIcon;
    nameBeschriftung: string;
    namePlatzhalter: string;
}

/** Texte je Kundenart, eine Quelle für Kacheln, Formulare, Filter und Schilder. */
export const KUNDENART_TEXTE: Readonly<Record<KundenArt, KundenArtText>> = {
    PRIVAT: {
        titel: 'Privatkunde',
        untertitel: 'Herr, Frau, Familie',
        kurz: 'Privat',
        symbol: User,
        nameBeschriftung: 'Kundenname',
        namePlatzhalter: 'Vor- und Nachname',
    },
    FIRMA: {
        titel: 'Firma',
        untertitel: 'Betrieb, Hausverwaltung',
        kurz: 'Firma',
        symbol: Building2,
        nameBeschriftung: 'Firmenname',
        namePlatzhalter: 'z. B. Mustermann GmbH',
    },
    OEFFENTLICH: {
        titel: 'Öffentlicher Auftraggeber',
        untertitel: 'Stadt, Gemeinde, Landkreis, Schule',
        kurz: 'Öffentlich',
        symbol: Landmark,
        nameBeschriftung: 'Name der Behörde / Einrichtung',
        namePlatzhalter: 'z. B. Stadt Musterstadt, Bauamt',
    },
};

export const KUNDENART_FILTER_OPTIONEN = [
    { value: '', label: 'Alle Kundenarten' },
    { value: 'PRIVAT', label: 'Privatkunden' },
    { value: 'FIRMA', label: 'Firmen' },
    { value: 'OEFFENTLICH', label: 'Öffentliche Auftraggeber' },
];

/**
 * Anrede-Auswahl im Kundenformular: die üblichen Anreden plus „Firma“. Im Brief steht bei
 * „Firma“ wie bei „Damen und Herren“ „Sehr geehrte Damen und Herren“ (siehe `briefanrede.ts`).
 */
export const KUNDEN_ANREDE_AUSWAHL: ReadonlyArray<{ value: string; label: string }> = [
    ...ANREDE_AUSWAHL,
    { value: 'FIRMA', label: 'Firma (Sehr geehrte Damen und Herren)' },
];

/**
 * Anrede nach einem Wechsel der Kundenart bei der Neuanlage: Firma und Behörde bekommen
 * „Firma“ vorbelegt, solange noch nichts gewählt ist; zurück zu Privat fällt die
 * vorbelegte „Firma“ wieder weg. Eine bewusst gewählte Anrede bleibt stehen.
 */
export function anredeNachArtwechsel(anrede: string | null | undefined, neueArt: KundenArt): string {
    const aktuell = anrede ?? '';
    if (neueArt === 'PRIVAT') return aktuell === 'FIRMA' ? '' : aktuell;
    return aktuell === '' ? 'FIRMA' : aktuell;
}
