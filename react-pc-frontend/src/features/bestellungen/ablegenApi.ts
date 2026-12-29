import { apiAnfrage } from '../../lib/apiFehler';
import type { DokumentenKette } from './ketteTypen';

/** So viele Belege nimmt der Server je Anfrage. */
const MAX_IDS = 500;

/** Große Mengen gehen in Paketen raus. Hier kam mindestens eines an, ein späteres nicht. */
export class TeilFehler extends Error {}

async function sende(pfad: 'ausblenden' | 'einblenden', ids: number[], fehler: string, teilFehler: string) {
    for (let i = 0; i < ids.length; i += MAX_IDS) {
        const anfrage = apiAnfrage(`/api/bestellungen-uebersicht/${pfad}`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({ dokumentIds: ids.slice(i, i + MAX_IDS) }),
        }, fehler);
        await (i === 0 ? anfrage : anfrage.catch(() => { throw new TeilFehler(teilFehler); }));
    }
}

/** Belege, die ein Ablegen neu trifft. Schon Abgelegtes bleibt es auch nach „Rückgängig“. */
export function nochNichtAbgelegt(ketten: DokumentenKette[]): number[] {
    return ketten.flatMap(k => k.dokumente.filter(d => !d.ausgeblendet).map(d => d.id));
}

export function legeAb(dokumentIds: number[]): Promise<void> {
    return sende('ausblenden', dokumentIds, 'Ablegen hat nicht geklappt. Versuch es noch einmal.', 'Ein Teil ist schon abgelegt, der Rest nicht. Leg den Rest noch einmal ab.');
}

export function holeZurueck(dokumentIds: number[]): Promise<void> {
    return sende('einblenden', dokumentIds, 'Zurückholen hat nicht geklappt. Versuch es noch einmal.', 'Ein Teil ist schon zurückgeholt, der Rest nicht. Versuch es noch einmal.');
}
