import { vi } from 'vitest';
import type { Beleg } from '../../types';
import { KEIN_EINGANG, type EingangAnzahl } from './belegeApi';

/** Dummy-Belege und ein Fetch-Stub für die Beleg-Tests (nur erfundene Namen). */

export function beleg(teil: Partial<Beleg> = {}): Beleg {
    return {
        id: 1,
        belegNummer: 'BELEG-1',
        belegKategorie: 'SONSTIGER_BELEG',
        status: 'NEU',
        kiAnalyseStatus: 'DONE',
        uploadDatum: '2026-09-09T10:00:00',
        belegDatum: '2026-09-09',
        betragBrutto: 20,
        lieferantName: 'Mustermann GmbH',
        ...teil,
    } as Beleg;
}

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

/** Eine Seite in der einheitlichen Listenform des Servers. */
export function belegSeite(eintraege: Beleg[], gesamt = eintraege.length, seite = 0): Response {
    return json({ eintraege, gesamt, seite, seitenGroesse: 50 });
}

interface BelegStub {
    liste: (url: URL) => Response;
    eingang?: Partial<EingangAnzahl> | (() => Partial<EingangAnzahl>);
    /** Weitere Antworten (Detail, Sachkonten …); ohne Treffer leere Liste. */
    sonst?: (url: URL, init?: RequestInit) => Response | Promise<Response> | undefined;
}

/** Stubbt `fetch` für Belegliste, Zahlen der Stapel und alles Übrige. */
export function stubbeBelege({ liste, eingang = {}, sonst }: BelegStub) {
    const mock = vi.fn(async (eingabe: RequestInfo | URL, init?: RequestInit) => {
        const url = new URL(String(eingabe), 'http://localhost');
        if (url.pathname === '/api/buchhaltung/belege' && (init?.method ?? 'GET') === 'GET') return liste(url);
        if (url.pathname === '/api/buchhaltung/belege/anzahl-eingang') {
            return json({ ...KEIN_EINGANG, ...(typeof eingang === 'function' ? eingang() : eingang) });
        }
        return (await sonst?.(url, init)) ?? json([]);
    });
    vi.stubGlobal('fetch', mock);
    return mock;
}
