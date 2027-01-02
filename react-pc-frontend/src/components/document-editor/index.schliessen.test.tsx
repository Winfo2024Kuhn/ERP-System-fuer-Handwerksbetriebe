import { createRef } from 'react';
import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ToastProvider } from '../ui/toast';
import { ConfirmProvider } from '../ui/confirm-dialog';
import DocumentEditor from './index';
import { DOKUMENT_MIT_STEUER } from './steuer/steuerTestHilfe';
import type { DocumentEditorHandle } from './types';

/**
 * Laden und Schließen: Ein Dokument, an dem niemand etwas geändert hat, gilt
 * nie als ungespeichert, und ein festgeschriebenes fragt beim Schließen nie
 * nach dem Speichern. Die Dokumente sind gebaut wie die echten: Texte aus
 * Textbausteinen ohne `<p>`, Aufzählungen, Leerzeilen, Platzhalter und ein
 * Bauabschnitt – genau das schreibt Tiptap beim Öffnen um.
 * Nur Dummy-Daten (DSGVO).
 */

vi.mock('../../lib/scrollInDenBlick', () => ({ scrolleMittigInDenBlick: vi.fn() }));

const POSITIONEN = {
    blocks: [
        { id: 'vor', type: 'TEXT', content: 'Guten Tag {{ANREDE}},<br>hier die Angaben:<ul><li>Lieferzeit 4 Wochen</li></ul>', fontSize: 10, fett: false, textbausteinRolle: 'VOR', textbausteinId: 7, textbausteinDokumenttyp: 'AUFTRAGSBESTAETIGUNG' },
        { id: 'abschnitt', type: 'SECTION_HEADER', sectionLabel: 'Balkon', children: [
            { id: 's1', type: 'SERVICE', title: 'Geländer', quantity: 2, unit: 'STUECK', price: 500, description: 'Stahl, verzinkt<ul><li>Montage</li></ul>', fontSize: 10, fett: true },
        ] },
        { id: 's2', type: 'SERVICE', title: 'Anfahrt', quantity: 1, unit: 'STUECK', price: 80, description: '', fontSize: 10, fett: true },
        { id: 'nach', type: 'TEXT', content: '<p style="text-align: left;">Zahlbar bis {{ZAHLUNGSZIEL}}.</p>\n<p></p>', fontSize: 10, fett: false, textbausteinRolle: 'NACH', textbausteinId: 8 },
    ],
    globalRabatt: 0,
};

const ANGEBOT = {
    id: 1,
    typ: 'ANGEBOT',
    dokumentNummer: 'AG-2026-0001',
    datum: '2026-11-20',
    betreff: 'Geländer für den Balkon',
    betragNetto: 1080,
    htmlInhalt: '',
    positionenJson: JSON.stringify(POSITIONEN),
    projektId: 5,
    kundenName: 'Max Mustermann',
    ...DOKUMENT_MIT_STEUER,
    gebucht: false,
    storniert: false,
    digitalAngenommen: false,
};

const AUTO_AB = {
    ...ANGEBOT,
    typ: 'AUFTRAGSBESTAETIGUNG',
    dokumentNummer: 'AB-2026-0001',
    vorgaengerId: 9,
    digitalAngenommen: true,
};

let dokument: Record<string, unknown> = ANGEBOT;

function jsonAntwort(body: unknown) {
    return Promise.resolve({
        ok: true,
        status: 200,
        headers: new Headers({ 'content-type': 'application/json' }),
        json: () => Promise.resolve(body),
        text: () => Promise.resolve(JSON.stringify(body)),
    });
}

const fetchMock = vi.fn((url: string, init?: RequestInit) => {
    if (url === '/api/ausgangs-dokumente/1') {
        return jsonAntwort(init?.method === 'PUT' ? { ...dokument, ...JSON.parse(String(init.body)) } : dokument);
    }
    if (url === '/api/ausgangs-dokumente/9') return jsonAntwort({ ...ANGEBOT, id: 9 });
    if (url === '/api/projekte/5') {
        // Der Projektname weicht vom Betreff ab. Das Projekt antwortet wie im
        // Betrieb später als das Dokument (es rechnet beim Laden seine Summen neu).
        return new Promise(fertig => setTimeout(fertig, 15)).then(() => jsonAntwort({ id: 5, bauvorhaben: 'Neubau Musterstraße', kunde: 'Max Mustermann', kundenEmails: [] }));
    }
    if (url === '/api/firma/skonto') return jsonAntwort({ modus: 'AUS', prozent: null, tage: null });
    if (url.startsWith('/api/formulare/templates/selection')) return Promise.resolve({ ok: true, status: 204, text: () => Promise.resolve('') });
    if (url.startsWith('/api/dokument-generator/')) {
        return Promise.resolve({ ok: true, status: 200, blob: () => Promise.resolve(new Blob(['%PDF-1.4'])), arrayBuffer: () => Promise.resolve(new ArrayBuffer(8)) });
    }
    return jsonAntwort([]);
});

const speicherAufrufe = () => fetchMock.mock.calls.filter(([, init]) => init?.method === 'PUT');

beforeEach(() => {
    fetchMock.mockClear();
    global.fetch = fetchMock as unknown as typeof fetch;
});

async function oeffne(daten: Record<string, unknown>, { projektId, readOnly = false, onLockFreigeben }: { projektId?: number; readOnly?: boolean; onLockFreigeben?: () => Promise<void> } = {}) {
    dokument = daten;
    const ref = createRef<DocumentEditorHandle>();
    const onClose = vi.fn();
    const baum = (nurLesen: boolean) => (
        <MemoryRouter initialEntries={['/dokument-editor?dokumentId=1']}>
            <ConfirmProvider>
                <ToastProvider>
                    <DocumentEditor ref={ref} dokumentId={1} projektId={projektId} onClose={onClose} onLockFreigeben={onLockFreigeben} readOnly={nurLesen} />
                </ToastProvider>
            </ConfirmProvider>
        </MemoryRouter>
    );
    const { rerender } = render(baum(readOnly));
    await screen.findByText('Lieferzeit 4 Wochen');
    // Nachlauf abwarten: Projekt-Kontext, Tiptap-Mount und der 0-ms-Timer nach dem Laden.
    await act(async () => { await new Promise(fertig => setTimeout(fertig, 50)); });
    return { ref, onClose, setzeNurLesen: (nurLesen: boolean) => rerender(baum(nurLesen)) };
}

const xKnopf = () => document.querySelector('button')!;
const warnung = () => screen.queryByText('Ungespeicherte Änderungen');

describe('DocumentEditor – unverändertes Dokument nach dem Laden', () => {
    it('gilt nicht als geändert, obwohl Tiptap die Texte beim Öffnen umschreibt', async () => {
        const { ref } = await oeffne(ANGEBOT);
        expect(ref.current!.hatUngespeicherteAenderungen!()).toBe(false);
        expect(screen.queryByText('Ungespeichert')).not.toBeInTheDocument();
    });

    it('behält seinen eigenen Betreff, wenn der Tab aus dem Projekt geöffnet wurde', async () => {
        const { ref } = await oeffne(ANGEBOT, { projektId: 5 });
        expect(ref.current!.hatUngespeicherteAenderungen!()).toBe(false);
    });

    it.each([
        ['ohne Projekt', undefined],
        ['aus dem Projekt geöffnet', 5],
    ])('speichert nach zehn Sekunden nicht von selbst (%s)', async (_name, projektId) => {
        vi.useFakeTimers({ shouldAdvanceTime: true });
        try {
            await oeffne(ANGEBOT, { projektId });
            await act(async () => { await vi.advanceTimersByTimeAsync(10_500); });
            expect(speicherAufrufe()).toHaveLength(0);
        } finally {
            vi.useRealTimers();
        }
    });
});

describe('DocumentEditor – festgeschriebenes Dokument schließen', () => {
    it.each([
        ['online angenommenes Angebot', { ...ANGEBOT, digitalAngenommen: true }],
        ['automatische Auftragsbestätigung', AUTO_AB],
        ['gebuchte Rechnung', { ...ANGEBOT, typ: 'RECHNUNG', gebucht: true }],
        ['storniertes Dokument', { ...ANGEBOT, storniert: true }],
    ])('%s schließt ohne Rückfrage', async (_name, daten) => {
        const { onClose } = await oeffne(daten, { projektId: 5 });
        expect(screen.queryByText('Ungespeichert')).not.toBeInTheDocument();
        fireEvent.click(xKnopf());
        await waitFor(() => expect(onClose).toHaveBeenCalledTimes(1));
        expect(warnung()).not.toBeInTheDocument();
    });
});

async function aendern() {
    fireEvent.click(await screen.findByTitle('Rechnungsadresse für dieses Dokument bearbeiten'));
    fireEvent.change(await screen.findByRole('textbox', { name: /Rechnungsadresse bearbeiten/i }), { target: { value: 'Max Mustermann\nNeue Gasse 7' } });
    fireEvent.click(screen.getByRole('button', { name: /Übernehmen/i }));
    await screen.findByText('Ungespeichert');
}

describe('DocumentEditor – offene Änderungen schließen', () => {
    it('fragt weiter nach, solange sich das Dokument speichern lässt', async () => {
        const { onClose } = await oeffne(ANGEBOT);
        await aendern();
        fireEvent.click(xKnopf());
        expect(warnung()).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Speichern & Schließen' })).toBeInTheDocument();
        expect(onClose).not.toHaveBeenCalled();
    });

    it('warnt nach verlorener Bearbeitung ohne „Speichern“ anzubieten', async () => {
        const { ref, onClose, setzeNurLesen } = await oeffne(ANGEBOT);
        await aendern();
        setzeNurLesen(true);
        expect(ref.current!.hatUngespeicherteAenderungen!()).toBe(true);
        expect(screen.getByText('Nicht gespeichert')).toBeInTheDocument();

        fireEvent.click(xKnopf());
        expect(warnung()).toBeInTheDocument();
        expect(screen.getByText(/du das Dokument gerade nicht bearbeitest/)).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /Speichern/ })).not.toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: 'Zurück zum Dokument' }));
        expect(warnung()).not.toBeInTheDocument();
        expect(onClose).not.toHaveBeenCalled();

        fireEvent.click(xKnopf());
        fireEvent.click(screen.getByRole('button', { name: 'Änderungen verwerfen' }));
        await waitFor(() => expect(onClose).toHaveBeenCalledTimes(1));
        expect(speicherAufrufe()).toHaveLength(0);
    });
});

describe('DocumentEditor – Hinweis, wenn der Tab offen bleibt', () => {
    const optionen = { onLockFreigeben: () => Promise.resolve() };
    beforeEach(() => { vi.spyOn(window, 'close').mockImplementation(() => { }); });

    it('sagt bei einem nur gelesenen Dokument nichts vom Speichern', async () => {
        await oeffne(AUTO_AB, optionen);
        fireEvent.click(xKnopf());
        expect(await screen.findByText('Fertig — du kannst diesen Tab jetzt schließen.')).toBeInTheDocument();
    });

    it('sagt nach dem Verwerfen, dass die Änderungen weg sind', async () => {
        await oeffne(ANGEBOT, optionen);
        await aendern();
        fireEvent.click(xKnopf());
        fireEvent.click(screen.getByRole('button', { name: 'Nicht speichern' }));
        expect(await screen.findByText(/^Die letzten Änderungen sind verworfen/)).toBeInTheDocument();
    });

    it('bestätigt das Speichern, auch wenn es schon vor dem Schließen lief', async () => {
        const { ref } = await oeffne(ANGEBOT, optionen);
        await aendern();
        await act(async () => { expect(await ref.current!.speichernFuerFreigabe()).toBe(true); });
        fireEvent.click(xKnopf());
        expect(await screen.findByText(/^Dokument gespeichert und freigegeben/)).toBeInTheDocument();
    });
});
