import { it, expect, vi, afterEach } from 'vitest';
import { render, screen, cleanup, fireEvent, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import type { ReactNode } from 'react';
import OffenePostenEditor from './OffenePostenEditor';
import { ConfirmProvider } from '../components/ui/confirm-dialog';
import { ToastProvider } from '../components/ui/toast';
import type { OffenerPosten } from '../types';
import { KEINE_VERBINDUNG } from '../lib/apiFehler';
import { heuteIso, plusTage } from '../lib/datum';

vi.mock('../components/layout/PageLayout', () => ({ PageLayout: ({ children, actions }: {
        children: ReactNode;
        actions: ReactNode;
    }) => <div>{actions}{children}</div> }));

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

const offeneRechnung: OffenerPosten = {
    id: 7,
    rechnungsnummer: 'RE-2026-001',
    rechnungsdatum: '2026-10-01',
    rechnungsbetrag: 1190,
    bezahlt: false,
    mahnung: false,
    projektKunde: 'Max Mustermann',
};

const zeigeSeite = () => render(
    <ToastProvider><ConfirmProvider><MemoryRouter><OffenePostenEditor /></MemoryRouter></ConfirmProvider></ToastProvider>
);

/** Haken anklicken und im Fenster bestätigen, dass der erwartete Betrag da ist. */
const bestaetigeZahlung = async () => {
    fireEvent.click(await screen.findByRole('checkbox', { name: 'Bezahlt' }));
    fireEvent.click(screen.getByRole('button', { name: 'Stimmt, als bezahlt markieren' }));
};

/** Liefert die Liste per GET; der PUT auf den Bezahlt-Haken antwortet wie übergeben. */
const stubFetch = (bezahltAntwort: () => Promise<Partial<Response>>) => {
    const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
        if (init?.method === 'PUT') return bezahltAntwort();
        if (url === '/api/projekte/offene-posten') return { ok: true, json: async () => [offeneRechnung] };
        return { ok: true, json: async () => [] };
    });
    vi.stubGlobal('fetch', fetchMock);
    return fetchMock;
};

it('bietet kein manuelles Erfassen von Ausgangsrechnungen mehr an', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => ({ ok: true, json: async () => [] })));
    zeigeSeite();
    expect(await screen.findByRole('button', { name: /neu laden/i })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /manuell erfassen/i })).not.toBeInTheDocument();
});

it('lässt das Fenster offen und zeigt die Meldung vom Server, wenn die Zahlung nicht gespeichert wird', async () => {
    const fetchMock = stubFetch(async () => Response.json({ status: 409, message: 'Jemand anders hat diese Daten gerade gespeichert.' }, { status: 409 }));
    zeigeSeite();
    await bestaetigeZahlung();

    expect(await screen.findByText('Jemand anders hat diese Daten gerade gespeichert.')).toBeInTheDocument();
    const [url, init] = fetchMock.mock.calls.find(([, i]) => i?.method === 'PUT')!;
    expect(url).toBe('/api/projekte/dokumente/7/bezahlt');
    expect(JSON.parse(String(init!.body))).toEqual({ bezahlt: true, bezahltAm: heuteIso(), gezahltBrutto: 1190, restErlassen: false });
    expect(screen.getByRole('dialog', { name: 'Ist das Geld da?' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Abbrechen' }));
    expect(screen.getByRole('checkbox', { name: 'Bezahlt' })).not.toBeChecked();
});

it('nimmt einen verständlichen Ersatztext statt Springs englischem Statustext', async () => {
    stubFetch(async () => Response.json({
        timestamp: '2026-10-12T19:00:00.000+00:00', status: 500, error: 'Internal Server Error', path: '/api/projekte/dokumente/7/bezahlt',
    }, { status: 500 }));
    zeigeSeite();
    await bestaetigeZahlung();
    expect(await screen.findByText('Die Rechnung konnte nicht als bezahlt markiert werden.')).toBeInTheDocument();
    expect(screen.queryByText('Internal Server Error')).not.toBeInTheDocument();
});

it('meldet einen Verbindungsfehler', async () => {
    stubFetch(async () => { throw new TypeError('Failed to fetch'); });
    zeigeSeite();
    await bestaetigeZahlung();
    expect(await screen.findByText(KEINE_VERBINDUNG)).toBeInTheDocument();
});

it('zeigt die Skontofrist in der Zeile', async () => {
    vi.stubGlobal('fetch', vi.fn(async (url: string) => Response.json(url === '/api/projekte/offene-posten'
        ? [{ ...offeneRechnung, skontoProzent: 2, skontoTage: 10, skontoFrist: plusTage(heuteIso(), 4), skontoAbgelaufen: false, betragMitSkonto: 1166.2 }] : [])));
    zeigeSeite();
    const zeile = (await screen.findByText('RE-2026-001')).closest('tr')!;
    expect(within(zeile).getByText('noch 4 Tage')).toBeInTheDocument();
});

const bezahlteRechnung: OffenerPosten = {
    id: 9,
    rechnungsnummer: 'RE-2026-002',
    rechnungsdatum: '2026-09-15',
    rechnungsbetrag: 500,
    bezahlt: true,
    mahnung: false,
    projektKunde: 'Erika Musterfrau',
};

/** Server-Stand mit offener und bezahlter Rechnung; PUT verschiebt die Rechnung zwischen den Listen. */
const stubServer = (putAntwort?: () => Partial<Response>, zahlung: Partial<OffenerPosten> = {}) => {
    const stand = { offen: [offeneRechnung], bezahlt: [{ ...bezahlteRechnung, ...zahlung }] };
    const fetchMock = vi.fn(async (url: string, init?: RequestInit) => {
        if (init?.method === 'PUT') {
            if (putAntwort) return putAntwort();
            const id = Number(/dokumente\/(\d+)\/bezahlt$/.exec(url)![1]);
            const alle = [...stand.offen, ...stand.bezahlt];
            const rechnung = { ...alle.find(r => r.id === id)!, ...JSON.parse(String(init.body)) as Partial<OffenerPosten> };
            stand.offen = stand.offen.filter(r => r.id !== id);
            stand.bezahlt = stand.bezahlt.filter(r => r.id !== id);
            (rechnung.bezahlt ? stand.bezahlt : stand.offen).push(rechnung);
            return Response.json(rechnung);
        }
        if (url === '/api/projekte/offene-posten') return { ok: true, json: async () => stand.offen };
        if (url === '/api/projekte/offene-posten/bezahlt') return { ok: true, json: async () => stand.bezahlt };
        return { ok: true, json: async () => [] };
    });
    vi.stubGlobal('fetch', fetchMock);
    return fetchMock;
};

it('zeigt bezahlte Rechnungen erst mit „Bezahlte anzeigen“ und rechnet sie nicht in die offene Summe', async () => {
    const fetchMock = stubServer();
    zeigeSeite();

    expect(await screen.findByText('RE-2026-001')).toBeInTheDocument();
    expect(screen.queryByText('RE-2026-002')).not.toBeInTheDocument();
    expect(fetchMock.mock.calls.some(([url]) => url === '/api/projekte/offene-posten/bezahlt')).toBe(false);

    fireEvent.click(screen.getByRole('checkbox', { name: 'Bezahlte anzeigen' }));

    const zeile = (await screen.findByText('RE-2026-002')).closest('tr')!;
    expect(zeile).toHaveAttribute('data-bezahlt', 'true');
    expect(within(zeile).getByRole('checkbox', { name: 'Bezahlt' })).toBeChecked();
    expect(screen.getByText(/Bezahlt \(letzte 12 Monate\)/)).toBeInTheDocument();
    // Offene Summe bleibt bei der offenen Rechnung (1.190,00 €), die bezahlte zählt nicht mit.
    expect(screen.getByText('Offene Summe').nextElementSibling).toHaveTextContent('1.190,00 €');

    fireEvent.click(screen.getByRole('checkbox', { name: 'Bezahlte anzeigen' }));
    await waitFor(() => expect(screen.queryByText('RE-2026-002')).not.toBeInTheDocument());
});

it('nimmt den Haken „Bezahlt“ zurück: die Rechnung ist wieder offen', async () => {
    const fetchMock = stubServer();
    zeigeSeite();
    fireEvent.click(await screen.findByRole('checkbox', { name: 'Bezahlte anzeigen' }));
    const zeile = (await screen.findByText('RE-2026-002')).closest('tr')!;

    fireEvent.click(within(zeile).getByRole('checkbox', { name: 'Bezahlt' }));

    expect(await screen.findByText('Die Rechnung ist wieder offen.')).toBeInTheDocument();
    const [url, init] = fetchMock.mock.calls.find(([, i]) => i?.method === 'PUT')!;
    expect(url).toBe('/api/projekte/dokumente/9/bezahlt');
    expect(JSON.parse(String(init!.body))).toEqual({ bezahlt: false });
    await waitFor(() => expect(screen.getByText('RE-2026-002').closest('tr')).not.toHaveAttribute('data-bezahlt'));
    expect(within(screen.getByText('RE-2026-002').closest('tr')!).getByRole('checkbox', { name: 'Bezahlt' })).not.toBeChecked();
});

it('fragt nach, bevor eine gespeicherte Zahlung gelöscht wird', async () => {
    const fetchMock = stubServer(undefined, { bezahltAm: '2026-10-05', gezahltBrutto: 490, abzugBrutto: 10, abzugArt: 'SKONTO' });
    zeigeSeite();
    fireEvent.click(await screen.findByRole('checkbox', { name: 'Bezahlte anzeigen' }));
    const zeile = (await screen.findByText('RE-2026-002')).closest('tr')!;
    expect(within(zeile).getByText('bezahlt am 05.10.2026')).toBeInTheDocument();
    fireEvent.click(within(zeile).getByRole('checkbox', { name: 'Bezahlt' }));
    const frage = await screen.findByRole('dialog', { name: 'Rechnung wieder offen?' });
    expect(frage).toHaveTextContent('Datum und Betrag der Zahlung werden gelöscht.');
    fireEvent.click(within(frage).getByRole('button', { name: 'Abbrechen' }));
    await waitFor(() => expect(frage).not.toBeInTheDocument());
    expect(fetchMock.mock.calls.some(([, i]) => i?.method === 'PUT')).toBe(false);
});

it('bearbeitet die Zahlung einer bezahlten Rechnung', async () => {
    stubServer(undefined, { bezahltAm: '2026-10-05', gezahltBrutto: 500 });
    zeigeSeite();
    fireEvent.click(await screen.findByRole('checkbox', { name: 'Bezahlte anzeigen' }));
    fireEvent.click(await screen.findByRole('button', { name: 'Zahlung von RE-2026-002 bearbeiten' }));
    fireEvent.click(within(screen.getByRole('dialog', { name: 'Zahlung bearbeiten' })).getByRole('button', { name: 'Speichern' }));
    expect(await screen.findByText(/Zahlung für RE-2026-002 gespeichert/)).toBeInTheDocument();
});

it('bestätigt das Abhaken und sagt, wo man es zurücknimmt', async () => {
    stubServer();
    zeigeSeite();
    await bestaetigeZahlung();
    expect(await screen.findByText(/Über „Bezahlte anzeigen“ kannst du die Zahlung bearbeiten oder den Haken herausnehmen\./)).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByText('RE-2026-001')).not.toBeInTheDocument());
});

it('zeigt die Meldung vom Server, wenn das Zurücknehmen abgelehnt wird', async () => {
    stubServer(() => ({ ok: false, status: 400, json: async () => ({ status: 400, message: 'Eine stornierte Rechnung kann nicht wieder offen sein.' }) }));
    zeigeSeite();
    fireEvent.click(await screen.findByRole('checkbox', { name: 'Bezahlte anzeigen' }));
    const zeile = (await screen.findByText('RE-2026-002')).closest('tr')!;
    fireEvent.click(within(zeile).getByRole('checkbox', { name: 'Bezahlt' }));
    expect(await screen.findByText('Eine stornierte Rechnung kann nicht wieder offen sein.')).toBeInTheDocument();
    expect(screen.queryByText('Die Rechnung ist wieder offen.')).not.toBeInTheDocument();
});

it('erklärt „Bezahlte anzeigen“ per Info-Knopf', async () => {
    stubServer();
    zeigeSeite();
    fireEvent.click(await screen.findByRole('button', { name: 'Mehr zu: Bezahlte anzeigen' }));
    const info = screen.getByRole('dialog', { name: 'Bezahlte anzeigen' });
    expect(info).toHaveTextContent('Stornierte Rechnungen erscheinen hier nicht.');
    expect(info).toHaveTextContent('Die Rechnung selbst und ihre Nummer bleiben unverändert.');
});

it('zeigt bei einer Gutschrift den offenen Betrag und rechnet die Summe damit', async () => {
    const mitGutschrift: OffenerPosten = {
        ...offeneRechnung, gutgeschrieben: 119, offenerBetrag: 1071,
    };
    const ohneOffenenBetrag: OffenerPosten = {
        id: 8, rechnungsnummer: 'RE-2026-003', rechnungsdatum: '2026-10-02', rechnungsbetrag: 500,
        bezahlt: false, mahnung: false, projektKunde: 'Musterfirma GmbH', gutgeschrieben: 0, offenerBetrag: null,
    };
    vi.stubGlobal('fetch', vi.fn(async (url: string) => {
        if (url === '/api/projekte/offene-posten') return { ok: true, json: async () => [mitGutschrift, ohneOffenenBetrag] };
        return { ok: true, json: async () => [] };
    }));
    zeigeSeite();

    const zeile = (await screen.findByText('RE-2026-001')).closest('tr')!;
    expect(within(zeile).getByText('1.071,00 €', { exact: false })).toBeInTheDocument();
    expect(within(zeile).getByText('Rechnung 1.190,00 € · Gutschrift −119,00 €')).toBeInTheDocument();
    // Ohne Gutschrift keine Zusatzzeile; offenerBetrag null -> Rechnungsbetrag
    const zweite = screen.getByText('RE-2026-003').closest('tr')!;
    expect(within(zweite).queryByText(/Gutschrift/)).not.toBeInTheDocument();
    expect(within(zweite).getByText('500,00 €')).toBeInTheDocument();
    // 1.071 + 500
    expect(screen.getByText('Offene Summe').nextElementSibling).toHaveTextContent('1.571,00 €');
});
