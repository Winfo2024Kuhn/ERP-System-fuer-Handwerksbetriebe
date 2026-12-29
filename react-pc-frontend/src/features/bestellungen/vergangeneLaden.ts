import { useNachladeListe } from '../../hooks/useNachladeListe';
import { holeSeite, seitenAdresse } from '../../lib/holeSeite';
import { SEITEN_GROESSE } from './bestellungenNachladen';
import type { Abschluss, DokumentenKette } from './ketteTypen';

/** Filter im Reiter „Vergangene“. Leer = nicht eingeschränkt. */
export interface VergangeneFilter {
    von: string;
    bis: string;
    lieferant: { id: number; name: string } | null;
    abschluss: Abschluss | '';
}

export const KEIN_FILTER: VergangeneFilter = { von: '', bis: '', lieferant: null, abschluss: '' };

export function istGefiltert(filter: VergangeneFilter): boolean {
    return Boolean(filter.von || filter.bis || filter.lieferant || filter.abschluss);
}

export function vergangeneAdresse(filter: VergangeneFilter, suche: string, seite: number): string {
    return seitenAdresse('/api/bestellungen-uebersicht/vergangene', {
        suche, von: filter.von, bis: filter.bis, lieferantId: filter.lieferant?.id, abschluss: filter.abschluss,
    }, seite, SEITEN_GROESSE);
}

/** Vergangene Bestellungen, seitenweise. Lädt erst, wenn `aktiv` ist, und beginnt bei jeder Filteränderung vorne. */
export function useVergangene(aktiv: boolean, filter: VergangeneFilter, suche: string, meldeFehler: (text: string) => void) {
    return useNachladeListe<DokumentenKette>(
        aktiv ? vergangeneAdresse(filter, suche, 0) : null,
        (seite, signal) => holeSeite<DokumentenKette>(vergangeneAdresse(filter, suche, seite), 'Vergangene Bestellungen konnten nicht geladen werden.', signal),
        meldeFehler,
        kette => kette.id,
    );
}
