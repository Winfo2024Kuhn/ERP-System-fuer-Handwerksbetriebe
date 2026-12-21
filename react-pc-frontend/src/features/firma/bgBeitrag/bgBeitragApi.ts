/** Server-Aufrufe für die BG-Beiträge je Jahr: Übersicht, Bescheid eintragen/korrigieren, Fassungen, KI-Vorschlag. */
import type { ListenSeite } from '../../../hooks/useNachladeListe';
import { apiJson } from '../../../lib/apiFehler';
import type { BgSatzInfo } from '../../../lib/bgSatz';
import { holeSeite, seitenAdresse } from '../../../lib/holeSeite';
import { betragFuerApi } from './bgBescheidRegeln';
import type { BgBescheid, BgFassung, BgJahr, BgVorschlag } from './bgBeitragTypen';

const BESCHEIDE = '/api/firma/bg-bescheide';
const id = (wert: number) => encodeURIComponent(String(wert));
const SATZ_FEHLER = 'Der Satz für die Kalkulation konnte nicht geladen werden.';

/** Eine Seite „Beiträge je Jahr“, neueste Jahre zuerst. */
export function ladeBgJahre(seite: number, groesse: number, signal?: AbortSignal): Promise<ListenSeite<BgJahr>> {
    return holeSeite<BgJahr>(seitenAdresse('/api/firma/bg-beitraege', {}, seite, groesse), 'Die Beiträge je Jahr konnten nicht geladen werden.', signal);
}

/** „Satz für die Kalkulation“ mit Herkunft (Bescheid, eigener Satz, Gewerk). */
export async function ladeBgSatz(signal?: AbortSignal): Promise<BgSatzInfo> {
    const satz = await apiJson<BgSatzInfo>('/api/firma/bg-satz', { signal }, SATZ_FEHLER);
    if (!satz || typeof satz.prozent !== 'number' || !satz.quelle) throw new Error(SATZ_FEHLER);
    return satz;
}

/** Ein Jahr: Lohnsumme laut Lohnabrechnungen und ein vorhandener Bescheid, unabhängig von der geladenen Seite. */
export function ladeBgJahr(jahr: number, signal?: AbortSignal): Promise<BgJahr> {
    return apiJson<BgJahr>(`/api/firma/bg-beitraege/${id(jahr)}`, { signal }, 'Das Jahr konnte nicht geladen werden.');
}

export interface BescheidWerte {
    jahr: number;
    beitrag: number;
    lohnsumme: number;
}

function formular(w: BescheidWerte, datei: File | null): FormData {
    const form = new FormData();
    form.append('jahr', String(w.jahr));
    form.append('beitrag', betragFuerApi(w.beitrag));
    form.append('lohnsumme', betragFuerApi(w.lohnsumme));
    if (datei) form.append('datei', datei);
    return form;
}

/** Neuer Bescheid; hat das Jahr schon einen, wird der bisherige zur früheren Fassung. */
export function trageBescheidEin(w: BescheidWerte, datei: File): Promise<BgBescheid> {
    return apiJson<BgBescheid>(BESCHEIDE, { method: 'POST', body: formular(w, datei) }, 'Der Bescheid konnte nicht gespeichert werden.');
}

/** Korrigieren; ohne neue PDF bleibt die bisherige. Der alte Stand wird frühere Fassung. */
export function korrigiereBescheid(bescheidId: number, w: BescheidWerte, datei: File | null): Promise<BgBescheid> {
    return apiJson<BgBescheid>(`${BESCHEIDE}/${id(bescheidId)}`, { method: 'PUT', body: formular(w, datei) },
        'Der Bescheid konnte nicht gespeichert werden.');
}

export function ladeFassungen(bescheidId: number, seite: number, groesse: number, signal?: AbortSignal): Promise<ListenSeite<BgFassung>> {
    return holeSeite<BgFassung>(seitenAdresse(`${BESCHEIDE}/${id(bescheidId)}/fassungen`, {}, seite, groesse),
        'Die früheren Fassungen konnten nicht geladen werden.', signal);
}

/** Lässt die KI Jahr, Beitrag und Lohnsumme lesen; speichert nichts. Nur auf Wunsch des Nutzers. */
export function ladeBgVorschlag(datei: File, signal?: AbortSignal): Promise<BgVorschlag> {
    const form = new FormData();
    form.append('datei', datei);
    return apiJson<BgVorschlag>(`${BESCHEIDE}/vorschlag`, { method: 'POST', body: form, signal }, 'Die KI konnte den Bescheid gerade nicht auslesen.');
}

export const bescheidPdfUrl = (bescheidId: number) => `${BESCHEIDE}/${id(bescheidId)}/pdf`;
export const fassungPdfUrl = (fassungId: number) => `${BESCHEIDE}/fassungen/${id(fassungId)}/pdf`;
