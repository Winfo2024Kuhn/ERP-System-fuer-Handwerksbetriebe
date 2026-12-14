import { apiJson } from '../../../../lib/apiFehler';
import { bereinigeEinstellungen, type KalenderEinstellungen } from './kalenderEinstellungen';

const PFAD = '/api/kalender/einstellungen';

/** Schnittstelle des Reiters „Kalender“ (nur Admin). Fehler werfen einen Satz für den Nutzer. */
export const kalenderEinstellungenApi = {
    laden: async (): Promise<KalenderEinstellungen> =>
        bereinigeEinstellungen(await apiJson<Partial<KalenderEinstellungen>>(PFAD, undefined, 'Die Kalender-Einstellungen konnten nicht geladen werden.')),

    speichern: async (einstellungen: KalenderEinstellungen): Promise<KalenderEinstellungen> =>
        bereinigeEinstellungen(await apiJson<Partial<KalenderEinstellungen>>(PFAD, {
            method: 'PUT',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(einstellungen),
        }, 'Die Kalender-Einstellungen konnten nicht gespeichert werden.')),

    /** Datum, das ein Rückmelde-Termin für eine heute eingehende Anfrage bekäme. */
    vorschau: async (bisWerktage: number, signal?: AbortSignal): Promise<string> => {
        const daten = await apiJson<{ beispielDatum?: string }>(
            `/api/kalender/anfrage-frist/vorschau?bisWerktage=${encodeURIComponent(bisWerktage)}`, { signal }, 'Kein Beispiel verfügbar.');
        if (!daten?.beispielDatum) throw new Error('Kein Beispiel verfügbar.');
        return daten.beispielDatum;
    },

    abteilungen: (): Promise<{ id: number; name: string }[]> =>
        apiJson<{ id: number; name: string }[]>('/api/abteilungen', undefined, 'Die Abteilungen konnten nicht geladen werden.'),
};
