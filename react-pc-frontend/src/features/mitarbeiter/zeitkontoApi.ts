import type { Zeitkontenmodell, ZeitkontoStatus, ZeitkontoWechsel, ZeitkontoWechselErgebnis } from '../../types/zeitkonto';
import { antwortFehler } from './mitarbeiterEntwurf';

/** Server-Aufrufe rund um Arbeitszeit und Zeitkonto eines Mitarbeiters. Werfen mit der Meldung des Servers. */

const ZEITKONTO_API = '/api/zeitverwaltung/zeitkonten';
const JSON_KOPF = { 'Content-Type': 'application/json' };

export async function ladeZeitkonto(mitarbeiterId: number): Promise<{ status: ZeitkontoStatus; modelle: Zeitkontenmodell[] }> {
    const [statusRes, modelleRes] = await Promise.all([
        fetch(`${ZEITKONTO_API}/${mitarbeiterId}`),
        fetch('/api/zeitverwaltung/zeitkontenmodelle'),
    ]);
    if (!statusRes.ok) throw new Error(await antwortFehler(statusRes, 'Arbeitszeit konnte nicht geladen werden.'));
    if (!modelleRes.ok) throw new Error(await antwortFehler(modelleRes, 'Arbeitszeit-Vorlagen konnten nicht geladen werden.'));
    const [status, modelle] = await Promise.all([statusRes.json(), modelleRes.json()]);
    return { status, modelle };
}

export async function wechselVorschau(mitarbeiterId: number, request: ZeitkontoWechsel): Promise<ZeitkontoWechselErgebnis> {
    const res = await fetch(`${ZEITKONTO_API}/${mitarbeiterId}/vorschau`, {
        method: 'POST', headers: JSON_KOPF, body: JSON.stringify(request),
    });
    if (!res.ok) throw new Error(await antwortFehler(res, 'Die Vorschau konnte nicht erstellt werden.'));
    return res.json();
}

export async function wechselUebernehmen(mitarbeiterId: number, request: ZeitkontoWechsel): Promise<ZeitkontoWechselErgebnis> {
    const res = await fetch(`${ZEITKONTO_API}/${mitarbeiterId}`, {
        method: 'PUT', headers: JSON_KOPF, body: JSON.stringify(request),
    });
    if (!res.ok) throw new Error(await antwortFehler(res, 'Die Arbeitszeit konnte nicht gespeichert werden.'));
    return res.json();
}

export async function zeitkontoAusschalten(status: ZeitkontoStatus): Promise<ZeitkontoStatus> {
    const res = await fetch(`${ZEITKONTO_API}/${status.mitarbeiterId}/ausschalten`, {
        method: 'POST', headers: JSON_KOPF,
        body: JSON.stringify({
            expectedMitarbeiterVersion: status.mitarbeiterVersion,
            expectedLetzteVersionId: status.letzteVersion?.id ?? null,
            expectedLetzteVersion: status.letzteVersion?.version ?? null,
        }),
    });
    if (!res.ok) throw new Error(await antwortFehler(res, 'Arbeitszeit konnte nicht ausgeschaltet werden.'));
    return res.json();
}
