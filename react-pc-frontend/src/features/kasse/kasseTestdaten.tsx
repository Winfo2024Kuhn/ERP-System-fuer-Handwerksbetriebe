import type { ReactNode } from 'react';
import { render } from '@testing-library/react';
import { createMemoryRouter, RouterProvider } from 'react-router-dom';
import { vi } from 'vitest';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { ToastProvider } from '../../components/ui/toast';
import type { KassenBewegung, Kassenbuch } from '../../types';
import type { AbschlussVorschau, KasseUebersicht } from './kasseTypen';

/** Dummy-Daten und Aufbau für die Tests der Kasse (nur erfundene Namen). */

export const uebersicht = (teil: Partial<KasseUebersicht> = {}): KasseUebersicht => ({
    bestand: 300, mindestbestand: 0, mindestbestandUnterschritten: false, letzteZaehlung: { am: '2026-12-01', differenz: 0 },
    barOffen: { anzahl: 0, summe: 0 }, ehegattengehalt: null, ...teil,
});

export const bewegung = (teil: Partial<KassenBewegung> = {}): KassenBewegung => ({
    belegId: 1, datum: '2026-12-04', kategorie: 'KASSE_AUSGABE', beschreibung: 'Schrauben', lieferantName: 'Baumarkt Beispiel', betrag: -20, saldoNachher: 280, ...teil,
});

export const kassenbuch = (bewegungen: KassenBewegung[] = [], teil: Partial<Kassenbuch> = {}): Kassenbuch => ({
    saldoStart: 300, saldoEnde: 300, summeEinnahmen: 0, summeAusgaben: 0, summePrivatentnahmen: 0, summePrivateinlagen: 0, bewegungen, letzterAbschluss: '2026-10', ...teil,
});

export const vorschau = (teil: Partial<AbschlussVorschau> = {}): AbschlussVorschau => ({
    jahr: 2026, monat: 11, zeitraumVon: '2026-11-01', zeitraumBis: '2026-11-30', bereitsAbgeschlossen: false, anzahlFestzuschreiben: 12, anzahlUngeprueft: 0,
    anzahlUngeprueftBar: 0, anzahlUngeprueftSonstige: 0, anzahlOhneDatum: 0, anzahlOhneDatumBar: 0, anfangsbestand: 200, endbestand: 300, hindernisse: [], abschlussMoeglich: true, ...teil,
});

export const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

export interface Anfrage { pfad: string; methode: string; url: URL; inhalt: Record<string, unknown>; form: FormData | null }

/** Stubbt `fetch`; `antwort` bekommt jede Anfrage, ohne Treffer kommt eine leere Liste. */
export function stubbeKasse(antwort: (a: Anfrage) => unknown) {
    const anfragen: Anfrage[] = [];
    vi.stubGlobal('fetch', vi.fn(async (eingabe: RequestInfo | URL, init?: RequestInit) => {
        const url = new URL(String(eingabe), 'http://localhost');
        const form = init?.body instanceof FormData ? init.body : null;
        const daten = form?.get('daten');
        const text = daten instanceof Blob ? await daten.text() : typeof init?.body === 'string' ? init.body : '{}';
        const anfrage: Anfrage = { pfad: url.pathname, methode: init?.method ?? 'GET', url, inhalt: JSON.parse(text) as Record<string, unknown>, form };
        anfragen.push(anfrage);
        const ergebnis = antwort(anfrage);
        if (ergebnis instanceof Response) return ergebnis;
        if (ergebnis !== undefined) return json(ergebnis);
        return json(anfrage.pfad === '/api/buchhaltung/kasse/saldo' ? { saldo: 300, mindestbestand: 0 } : []);
    }));
    return anfragen;
}

export function zeige(inhalt: ReactNode, adresse = '/') {
    const router = createMemoryRouter([{ path: '*', element: <ToastProvider><ConfirmProvider>{inhalt}</ConfirmProvider></ToastProvider> }], { initialEntries: [adresse] });
    render(<RouterProvider router={router} />);
    return router;
}

/** Text ohne geschützte Leerzeichen, damit Beträge lesbar verglichen werden. */
export const klar = (text: string | null | undefined) => (text ?? '').replace(/\u00a0/g, ' ');
