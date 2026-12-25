import type { ListenSeite } from '../../../hooks/useNachladeListe';
import { holeSeite, SeitenFehler, seitenAdresse } from '../../../lib/holeSeite';
import type { BelegVorschlag } from '../../../types';

const PFAD = '/api/bestellungen-uebersicht/belege-offen';
const FEHLERTEXT = 'Die Belege konnten nicht geladen werden.';

/** So viele Belege kommen je Seite. */
export const BELEGKOSTEN_SEITENGROESSE = 20;
export const BELEGKOSTEN_SUCHE_MAX = 100;

/** Beleg ohne Lieferant, dem noch keine Kostenstelle zugeordnet ist. */
export interface OffenerBeleg {
    id: number;
    belegNummer: string | null;
    belegDatum: string | null;
    beschreibung: string | null;
    betragNetto: number | null;
    betragBrutto: number | null;
    /** Nur gesetzt, wenn der Beleg trotz Lieferant nicht in die Kette gekommen ist. */
    lieferantName: string | null;
    originalDateiname: string | null;
    mimeType: string | null;
    pdfUrl: string | null;
    vorschlagKostenstelle?: BelegVorschlag | null;
}

/** Wie der Beleg in der Liste heißt: Nummer, sonst Dateiname. */
export const belegTitel = (beleg: OffenerBeleg): string => beleg.belegNummer || beleg.originalDateiname || `Beleg ${beleg.id}`;

export const ladeOffeneBelege = (suche: string, seite: number, signal?: AbortSignal): Promise<ListenSeite<OffenerBeleg>> =>
    holeSeite<OffenerBeleg>(seitenAdresse(PFAD, { suche }, seite, BELEGKOSTEN_SEITENGROESSE), FEHLERTEXT, signal);

/** Zahl aller offenen Belege für den Knopf. `null` = der Benutzer darf die Belege nicht sehen. */
export async function ladeOffeneBelegeAnzahl(signal?: AbortSignal): Promise<number | null> {
    try {
        return (await holeSeite<OffenerBeleg>(seitenAdresse(PFAD, {}, 0, 1), FEHLERTEXT, signal)).gesamt;
    } catch (err) {
        if (err instanceof SeitenFehler && (err.status === 401 || err.status === 403)) return null;
        throw err;
    }
}
