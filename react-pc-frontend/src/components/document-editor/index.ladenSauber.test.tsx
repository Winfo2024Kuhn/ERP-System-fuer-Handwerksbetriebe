import { createRef } from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ToastProvider } from '../ui/toast';
import { ConfirmProvider } from '../ui/confirm-dialog';
import DocumentEditor from './index';
import { DOKUMENT_MIT_STEUER } from './steuer/steuerTestHilfe';
import type { DocumentEditorHandle } from './types';

/**
 * Ein frisch geladenes Dokument ist nie „ungespeichert“ – auch nicht für einen
 * Augenblick. Früher wurde die Vergleichs-Signatur erst per setTimeout(0)
 * nachgezogen; lief die Änderungserkennung vorher, stand kurz „Ungespeichert“
 * in der Kopfleiste und ein Leerlauf-Speichern konnte unnötig feuern.
 * Der Nachlauf-Timer wird hier stillgelegt, damit der Fall sicher auftritt.
 * Nur Dummy-Daten (DSGVO).
 */

vi.mock('../../hooks/useEinmalTimer', () => ({
    useEinmalTimer: () => ({ starte: () => { }, stoppe: () => { } }),
}));
vi.mock('../../lib/scrollInDenBlick', () => ({ scrolleMittigInDenBlick: vi.fn() }));

const dokument = {
    id: 1,
    typ: 'ANGEBOT',
    dokumentNummer: 'AG-2026-0001',
    datum: '2026-11-20',
    betreff: 'Geländer Max Mustermann',
    betragNetto: 100,
    htmlInhalt: '',
    positionenJson: JSON.stringify({
        blocks: [{ id: 't1', type: 'TEXT', content: '<p>Vielen Dank für Ihre Anfrage.</p>', fontSize: 10 }],
        globalRabatt: 0,
    }),
    kundenName: 'Max Mustermann',
    ...DOKUMENT_MIT_STEUER,
    gebucht: false,
    storniert: false,
};

function jsonAntwort(body: unknown) {
    return Promise.resolve({
        ok: true,
        status: 200,
        headers: new Headers({ 'content-type': 'application/json' }),
        json: () => Promise.resolve(body),
        text: () => Promise.resolve(JSON.stringify(body)),
    });
}

const fetchMock = vi.fn((url: string) => {
    if (url === '/api/ausgangs-dokumente/1') return jsonAntwort(dokument);
    if (url.startsWith('/api/formulare/templates/selection')) return jsonAntwort({ templateName: null });
    if (url.startsWith('/api/dokument-generator/')) {
        return Promise.resolve({ ok: true, status: 200, blob: () => Promise.resolve(new Blob(['%PDF-1.4'])), arrayBuffer: () => Promise.resolve(new ArrayBuffer(8)) });
    }
    return jsonAntwort([]);
});

beforeEach(() => {
    fetchMock.mockClear();
    global.fetch = fetchMock as unknown as typeof fetch;
});

describe('DocumentEditor – Laden', () => {
    it('zählt den geladenen Stand sofort als gespeichert', async () => {
        const ref = createRef<DocumentEditorHandle>();
        render(
            <MemoryRouter initialEntries={['/dokumente/1']}>
                <ConfirmProvider>
                    <ToastProvider>
                        <DocumentEditor ref={ref} dokumentId={1} onClose={() => { }} />
                    </ToastProvider>
                </ConfirmProvider>
            </MemoryRouter>,
        );
        await screen.findByText('Vielen Dank für Ihre Anfrage.');

        await waitFor(() => expect(screen.getByText('Gespeichert')).toBeInTheDocument());
        expect(screen.queryByText('Ungespeichert')).not.toBeInTheDocument();
        expect(ref.current!.hatUngespeicherteAenderungen()).toBe(false);
    });
});
