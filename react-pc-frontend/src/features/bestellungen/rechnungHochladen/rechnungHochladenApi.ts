import { apiAnfrage, apiJson } from '../../../lib/apiFehler';
import type { DokumentMetadaten } from '../../lieferanten/dokumente/hochladen/dokumentFormular';
import { dokumentDaten } from '../../lieferanten/dokumente/hochladen/hochladenApi';

const BASIS = '/api/bestellungen-uebersicht';

/** Was die Bestellung schon weiß, bevor eine Rechnung dazukommt. */
export interface RechnungVorgabe {
    lieferantId: number;
    lieferantName: string;
    bestellDokumentNummer: string | null;
    bestellDokumentTyp: 'AUFTRAGSBESTAETIGUNG' | 'LIEFERSCHEIN';
    bestellnummer: string | null;
}

export const ladeRechnungVorgabe = (bestellDokumentId: number, signal: AbortSignal): Promise<RechnungVorgabe> =>
    apiJson(`${BASIS}/rechnung-vorgabe?bestellDokumentId=${encodeURIComponent(bestellDokumentId)}`, { signal }, 'Die Bestellung konnte nicht geladen werden.');

/** Speichert die geprüfte Rechnung und hängt sie an das Bestelldokument. */
export async function speichereRechnung(bestellDokumentId: number, datei: File, metadaten: DokumentMetadaten): Promise<void> {
    const daten = dokumentDaten(datei, metadaten);
    daten.append('bestellDokumentId', String(bestellDokumentId));
    await apiAnfrage(`${BASIS}/rechnung-hochladen`, { method: 'POST', body: daten }, 'Die Rechnung konnte nicht gespeichert werden.');
}
