import { apiAnfrage } from './apiFehler';
import { istPdfBlob } from './pdfDrucken';

/** So lange bleibt die Blob-Adresse gültig – genug, damit der Tab das PDF sicher geladen hat. */
export const PDF_FREIGABE_MS = 60_000;

/**
 * Lädt ein PDF vom eigenen Server und zeigt es in einem schon geöffneten Tab.
 *
 * Der Tab muss vorher synchron im Klick geöffnet werden (`window.open('about:blank', '_blank')`),
 * sonst blockt der Browser ihn als Pop-up. Wirft einen `Error` mit einem Satz für die Nutzer:
 * Meldung des Servers, sonst `ersatz`; auch wenn die Antwort kein PDF ist.
 */
export async function ladePdfInTab(tab: Window, url: string, ersatz: string): Promise<void> {
    const antwort = await apiAnfrage(url, undefined, ersatz);
    const blob = await antwort.blob();
    if (!(await istPdfBlob(blob))) throw new Error(ersatz);
    const blobUrl = URL.createObjectURL(blob);
    tab.location.href = blobUrl;
    setTimeout(() => URL.revokeObjectURL(blobUrl), PDF_FREIGABE_MS);
}
