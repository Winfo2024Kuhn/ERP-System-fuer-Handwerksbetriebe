import { apiAnfrage } from './apiFehler';
import { starteDownload } from './herunterladen';

/** So lange bleibt die heruntergeladene Datei im Speicher des Browsers, bevor sie freigegeben wird. */
const FREIGEBEN_NACH_MS = 60_000;

/** Dateiname aus dem Kopf `Content-Disposition` einer Download-Antwort; fehlt er, der Ersatzname. */
export function dateinameAusKopf(kopf: string | null, ersatz: string): string {
    if (!kopf) return ersatz;
    const kodiert = /filename\*=UTF-8''([^;]+)/i.exec(kopf);
    if (kodiert) {
        try {
            return decodeURIComponent(kodiert[1].trim());
        } catch {
            return ersatz;
        }
    }
    return /filename="([^"]+)"/i.exec(kopf)?.[1] ?? ersatz;
}

/**
 * Holt eine Datei vom eigenen Server und startet den Download. Geladen wird per `fetch`, damit ein
 * Fehler des Servers beim Aufrufer als `Error` mit verständlicher Meldung ankommt (für den Toast)
 * statt als leere Seite. Der Name kommt vom Server, sonst gilt `ersatzName`.
 */
export async function ladeDateiHerunter(url: string, ersatzName: string, ersatzFehler: string): Promise<void> {
    const res = await apiAnfrage(url, undefined, ersatzFehler);
    const name = dateinameAusKopf(res.headers.get('Content-Disposition'), ersatzName);
    const blobUrl = URL.createObjectURL(await res.blob());
    starteDownload(blobUrl, name);
    setTimeout(() => URL.revokeObjectURL(blobUrl), FREIGEBEN_NACH_MS);
}
