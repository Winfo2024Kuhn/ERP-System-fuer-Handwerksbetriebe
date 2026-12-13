import { useCallback, useEffect, useState } from 'react';
import { leseFehlermeldung } from '../../lib/apiFehler';

/** Zahlen der Spam-Erkennung (`GET /api/emails/spam-auswertung?tage=30`, nur Admins). */
export interface SpamAuswertungDaten {
    tage: number;
    /** So oft hat jemand „Ist Spam“ geklickt. */
    istSpamVonHand: number;
    /** So oft hat jemand „Kein Spam“ geklickt. */
    keinSpamVonHand: number;
    automatischSpam: number;
    kiPruefungen: number;
    vielleichtSpamOffen: number;
}

/** Ohne Admin-Recht (403): Die Auswertung wird gar nicht gezeigt. */
export class SpamAuswertungKeinRecht extends Error {}

const FEHLER = 'Die Auswertung konnte nicht geladen werden.';
const ganzeZahl = (wert: unknown): number => (typeof wert === 'number' && Number.isFinite(wert) ? wert : 0);

export async function ladeSpamAuswertung(tage: number, signal?: AbortSignal): Promise<SpamAuswertungDaten> {
    let res: Response;
    try {
        res = await fetch(`/api/emails/spam-auswertung?tage=${encodeURIComponent(String(tage))}`, { signal });
    } catch (e) {
        if (signal?.aborted) throw e;
        throw new Error('Verbindung zum Server fehlgeschlagen.', { cause: e });
    }
    if (res.status === 403) throw new SpamAuswertungKeinRecht();
    if (!res.ok) throw new Error(await leseFehlermeldung(res, FEHLER));
    const d = ((await res.json().catch(() => null)) ?? {}) as Partial<Record<keyof SpamAuswertungDaten, unknown>>;
    return {
        tage: ganzeZahl(d.tage) || tage,
        istSpamVonHand: ganzeZahl(d.istSpamVonHand),
        keinSpamVonHand: ganzeZahl(d.keinSpamVonHand),
        automatischSpam: ganzeZahl(d.automatischSpam),
        kiPruefungen: ganzeZahl(d.kiPruefungen),
        vielleichtSpamOffen: ganzeZahl(d.vielleichtSpamOffen),
    };
}

/** Gab es im Zeitraum gar nichts zu zählen? */
export function istLeer(d: SpamAuswertungDaten): boolean {
    return d.istSpamVonHand + d.keinSpamVonHand + d.automatischSpam + d.kiPruefungen + d.vielleichtSpamOffen === 0;
}

export type SpamAuswertungZustand =
    | { art: 'laedt' }
    | { art: 'fertig'; daten: SpamAuswertungDaten }
    | { art: 'fehler'; meldung: string }
    | { art: 'keinRecht' };

/** Lädt die Auswertung einmal beim Anzeigen; `neuLaden` nach einem Fehler. Späte Antworten werden verworfen. */
export function useSpamAuswertung(tage = 30) {
    const [zustand, setZustand] = useState<SpamAuswertungZustand>({ art: 'laedt' });
    const [versuch, setVersuch] = useState(0);

    useEffect(() => {
        const abbruch = new AbortController();
        // Promise-Kette statt await: Der React-Compiler-Lint meldet setState nach await.
        ladeSpamAuswertung(tage, abbruch.signal)
            .then(daten => setZustand({ art: 'fertig', daten }))
            .catch((e: unknown) => {
                if (abbruch.signal.aborted) return;
                if (e instanceof SpamAuswertungKeinRecht) setZustand({ art: 'keinRecht' });
                else setZustand({ art: 'fehler', meldung: e instanceof Error ? e.message : FEHLER });
            });
        return () => abbruch.abort();
    }, [tage, versuch]);

    const neuLaden = useCallback(() => {
        setZustand({ art: 'laedt' });
        setVersuch(v => v + 1);
    }, []);

    return { zustand, neuLaden };
}
