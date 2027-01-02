import { apiJson } from '../../../../lib/apiFehler';
import type { LieferantDokument } from '../../../../types';
import type { DokumentMetadaten, GelesenerEintrag } from './dokumentFormular';

const pfad = (lieferantId: number | string) => `/api/lieferanten/${encodeURIComponent(lieferantId)}/dokumente`;

/** Datei mit den geprüften Angaben, so wie der Server sie erwartet. */
export function dokumentDaten(datei: File, metadaten: DokumentMetadaten): FormData {
    const daten = new FormData();
    daten.append('datei', datei);
    daten.append('metadata', new Blob([JSON.stringify(metadaten)], { type: 'application/json' }));
    return daten;
}

/** Liest die Datei aus, ohne sie zu speichern. */
export function liesDatei(lieferantId: number | string, datei: File, signal: AbortSignal): Promise<GelesenerEintrag[]> {
    const daten = new FormData();
    daten.append('datei', datei);
    return apiJson(`${pfad(lieferantId)}/analyze`, { method: 'POST', body: daten, signal }, 'Die Datei konnte nicht gelesen werden.');
}

export function speichereDokument(lieferantId: number | string, datei: File, metadaten: DokumentMetadaten): Promise<LieferantDokument> {
    return apiJson(`${pfad(lieferantId)}/import`, { method: 'POST', body: dokumentDaten(datei, metadaten) }, 'Das Dokument konnte nicht gespeichert werden.');
}
