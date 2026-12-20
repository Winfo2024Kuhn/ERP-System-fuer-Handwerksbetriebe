import { apiAnfrage, apiJson } from '../../../lib/apiFehler';
import { dateinameAusKopf } from '../../../lib/dateiDownload';
import type { SammelVorschau } from './sammelRechnung';

const BASIS = '/api/offene-posten/eingang';
const JSON_HEADER = { 'Content-Type': 'application/json' };

/** Übersicht vor dem Export: Beträge (mit Skonto zum Ausführungsdatum), IBAN, Verwendungszweck, Sperrgründe. */
export function ladeVorschau(ids: readonly number[], ausfuehrungsdatum: string, signal: AbortSignal): Promise<SammelVorschau> {
    return apiJson<SammelVorschau>(`${BASIS}/sammelueberweisung/vorschau`, {
        method: 'POST',
        headers: JSON_HEADER,
        body: JSON.stringify({ ids, ausfuehrungsdatum }),
        signal,
    }, 'Die Übersicht der Sammelüberweisung konnte nicht geladen werden.');
}

export interface UeberweisungsDatei {
    blob: Blob;
    dateiname: string;
}

/** Erzeugt die SEPA-Datei. Es wird nichts gespeichert und nichts an die Bank geschickt. */
export async function ladeUeberweisungsDatei(
    ausfuehrungsdatum: string,
    posten: readonly { id: number; betrag: number }[],
): Promise<UeberweisungsDatei> {
    const res = await apiAnfrage(`${BASIS}/sammelueberweisung`, {
        method: 'POST',
        headers: JSON_HEADER,
        body: JSON.stringify({ ausfuehrungsdatum, posten }),
    }, 'Die Überweisungsdatei konnte nicht erstellt werden.');
    const ersatz = `Sammelueberweisung_${ausfuehrungsdatum}.xml`;
    return { blob: await res.blob(), dateiname: dateinameAusKopf(res.headers.get('Content-Disposition'), ersatz) };
}

/** `uebersprungen`: Rechnungen, die inzwischen nicht mehr überweisbar waren (bleiben offen). */
export interface SammelBezahltErgebnis {
    anzahl: number;
    uebersprungen?: number;
}

/** Markiert die überwiesenen Rechnungen mit ihren Beträgen als bezahlt (eine Transaktion). */
export function markiereSammelBezahlt(
    bezahltAm: string,
    posten: readonly { id: number; betrag: number }[],
): Promise<SammelBezahltErgebnis> {
    return apiJson<SammelBezahltErgebnis>(`${BASIS}/bezahlt-sammel`, {
        method: 'POST',
        headers: JSON_HEADER,
        body: JSON.stringify({ bezahltAm, posten: posten.map(p => ({ id: p.id, gezahltBrutto: p.betrag })) }),
    }, 'Die Rechnungen konnten nicht als bezahlt markiert werden.');
}
