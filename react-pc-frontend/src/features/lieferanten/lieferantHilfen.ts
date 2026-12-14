import { anrufAusAdresse } from '../telefon/anrufLink';

/**
 * Die Reiter der Lieferanten-Detailansicht stehen in der Adresszeile
 * (`/lieferanten?lieferantId=7&tab=dokumente`).
 *
 * <p>Dadurch landet ein Klick auf "Neuer Lieferschein" in der Glocke direkt
 * bei den Dokumenten statt im E-Mail-Verlauf, ein Link lässt sich teilen,
 * und der Zurück-Knopf des Browsers führt wieder aus der Detailansicht
 * heraus zur Liste.</p>
 */
export const LIEFERANT_TABS = ['emails', 'ansprechpartner', 'anrufe', 'dokumente', 'notizen', 'reklamationen'] as const;
export type LieferantTab = typeof LIEFERANT_TABS[number];

export function istGueltigerTab(value: string | null): value is LieferantTab {
    return value !== null && LIEFERANT_TABS.some((tab) => tab === value);
}

/**
 * Offener Reiter laut Adresse: `?tab=`; ohne gültigen Reiter öffnet ein verlinkter Anruf
 * (`?anruf=90`) die Anrufe, sonst der E-Mail-Verlauf.
 */
export function lieferantReiterAusAdresse(params: URLSearchParams): LieferantTab {
    const tab = params.get('tab');
    if (istGueltigerTab(tab)) return tab;
    return anrufAusAdresse(params) !== null ? 'anrufe' : 'emails';
}
