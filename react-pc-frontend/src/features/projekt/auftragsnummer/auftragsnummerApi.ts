import { heuteIso } from '../../../lib/datum';
import type { NaechsteAuftragsnummerResponse } from './auftragsnummerHinweis';

/** Vorschlag bzw. Vorschau für ein neues Projekt; `null`, wenn der Server nicht liefern kann. */
export async function ladeNaechsteAuftragsnummer(kundeId?: number | string | null): Promise<NaechsteAuftragsnummerResponse | null> {
    const params = new URLSearchParams({ datum: heuteIso() });
    if (kundeId) params.append('kundeId', String(kundeId));
    const res = await fetch(`/api/projekte/naechste-auftragsnummer?${params}`);
    return res.ok ? res.json() : null;
}

/** Meldung, wenn die Nummer schon vergeben ist; `null` = frei oder gerade nicht prüfbar (der Server prüft beim Speichern erneut). */
export async function pruefeAuftragsnummer(nummer: string, projektId?: number): Promise<string | null> {
    const params = new URLSearchParams({ auftragsnummer: nummer });
    if (projektId) params.append('projektId', String(projektId));
    try {
        const res = await fetch(`/api/projekte/auftragsnummer-verfuegbar?${params}`);
        if (!res.ok) return null;
        const daten: { verfuegbar: boolean; message?: string } = await res.json();
        return daten.verfuegbar ? null : daten.message || 'Diese Auftragsnummer ist bereits vergeben.';
    } catch (err) {
        console.error('Auftragsnummer konnte nicht geprüft werden:', err);
        return null;
    }
}
