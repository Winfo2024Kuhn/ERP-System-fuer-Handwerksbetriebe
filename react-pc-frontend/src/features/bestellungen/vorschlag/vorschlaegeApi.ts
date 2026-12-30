/** Antworten auf Vorschläge: neue Version einer AB, Gutschrift zu Rechnung. */
import { apiAnfrage, KEINE_VERBINDUNG, leseFehlermeldung } from '../../../lib/apiFehler';
import { holeSeite, seitenAdresse } from '../../../lib/holeSeite';
import type { FassungsVorschlag, GutschriftOption, KetteDokument } from '../ketteTypen';

const BASIS = '/api/bestellungen-uebersicht';
const KANDIDATEN_SEITE = 20;

export type FassungsEntscheidung = 'NEUE_VERSION' | 'BEIDE_GELTEN';
/** Die Unterschiede beschreiben die AB, für die gesucht wird, gegenüber diesem Kandidaten. */
export type FassungsKandidat = Pick<FassungsVorschlag, 'unterschiede'> & { dokument: KetteDokument };

/** Der Server lehnt ab, weil sich inzwischen etwas geändert hat (409). Die Seite muss neu laden. */
export class StandGeaendert extends Error {}

async function sende(pfad: string, body: unknown, fehler: string): Promise<void> {
    let res: Response;
    try {
        res = await fetch(`${BASIS}/${pfad}`, { method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) });
    } catch {
        throw new Error(KEINE_VERBINDUNG);
    }
    if (res.ok) return;
    const text = await leseFehlermeldung(res, fehler);
    throw res.status === 409 ? new StandGeaendert(text) : new Error(text);
}

export const entscheideFassung = (neuDokumentId: number, altDokumentId: number, entscheidung: FassungsEntscheidung) =>
    sende('fassung', { neuDokumentId, altDokumentId, entscheidung }, 'Die Antwort konnte nicht gespeichert werden. Versuch es noch einmal.');

export async function loeseFassung(altDokumentId: number): Promise<void> {
    await apiAnfrage(`${BASIS}/fassung/${altDokumentId}`, { method: 'DELETE' }, 'Rückgängig hat nicht geklappt. Versuch es noch einmal.');
}

/** ABs desselben Lieferanten, die `neuId` ersetzen könnte. */
export const holeFassungsKandidaten = (neuId: number, suche: string, seite: number, signal: AbortSignal) =>
    holeSeite<FassungsKandidat>(seitenAdresse(`${BASIS}/fassung-kandidaten/${neuId}`, { suche }, seite, KANDIDATEN_SEITE),
        'Die Auftragsbestätigungen konnten nicht geladen werden.', signal);

export const bestaetigeGutschrift = (gutschriftId: number, { rechnung, stand }: GutschriftOption) =>
    sende('gutschrift-bestaetigen', { gutschriftId, rechnungId: rechnung.id, stand }, 'Die Gutschrift konnte nicht zugeordnet werden. Versuch es noch einmal.');

export const lehneGutschriftAb = (gutschriftId: number, rechnungId: number) =>
    sende('gutschrift-ablehnen', { gutschriftId, rechnungId }, 'Das konnte nicht gespeichert werden. Versuch es noch einmal.');
