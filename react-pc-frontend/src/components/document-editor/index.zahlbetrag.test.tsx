import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ToastProvider } from '../ui/toast';
import { ConfirmProvider } from '../ui/confirm-dialog';
import DocumentEditor from './index';
import { kopfAktion } from './kopfleisteTestHilfe';
import { DOKUMENT_MIT_STEUER } from './steuer/steuerTestHilfe';

/**
 * Fußzeile und E-Mail nennen denselben Betrag wie „Zu zahlen“ im PDF, auch mit
 * Pauschalrabatt, bei Abschlag und Schlussrechnung. Nur Dummy-Daten (DSGVO).
 */

vi.mock('../../lib/scrollInDenBlick', () => ({ scrolleMittigInDenBlick: vi.fn() }));

const VORGAENGER_ID = 10;

/** 1.000 € Positionen mit 10 % Pauschalrabatt, Auftrag über 900 €. */
function starte(typ: string, abweichung: Record<string, unknown> = {}, vorrechnungNetto?: number) {
    const dokument = {
        id: 1, typ, dokumentNummer: 'RE-2026-0001', datum: '2026-12-01', betreff: 'Geländer', betragNetto: 900,
        positionenJson: JSON.stringify({ blocks: [{ id: 's1', type: 'SERVICE', title: 'Geländer', quantity: 1, unit: 'psch', price: 1000, fontSize: 10 }], globalRabatt: 10 }),
        kundenName: 'Max Mustermann', kundenEmails: ['max.mustermann@example.com'], vorgaengerId: VORGAENGER_ID,
        gebucht: false, storniert: false, zahlungszielTage: 14, ...DOKUMENT_MIT_STEUER, ...abweichung,
    };
    const fetchMock = vi.fn((url: string, init?: RequestInit) => {
        let body: unknown = [];
        if (url === '/api/ausgangs-dokumente/1') body = init?.method === 'PUT' ? { ...dokument, ...JSON.parse(init.body as string) } : dokument;
        if (url === `/api/ausgangs-dokumente/${VORGAENGER_ID}/abrechnungsverlauf`) {
            body = {
                basisdokumentId: VORGAENGER_ID, basisdokumentTyp: 'ANGEBOT', basisdokumentBetragNetto: 900,
                positionen: vorrechnungNetto ? [{ id: 2, typ: 'ABSCHLAGSRECHNUNG', dokumentNummer: 'RE-2026-0000', betragNetto: vorrechnungNetto, storniert: false }] : [],
            };
        }
        if (url === '/api/email/template') body = { body: '<p>Hallo</p>' };
        if (url.startsWith('/api/formulare/templates/selection')) body = { templateName: null };
        return Promise.resolve({
            ok: true, status: 200, headers: new Headers({ 'content-type': 'application/json' }),
            json: () => Promise.resolve(body), text: () => Promise.resolve(JSON.stringify(body)),
            blob: () => Promise.resolve(new Blob(['%PDF-1.4'], { type: 'application/pdf' })),
        });
    });
    global.fetch = fetchMock as unknown as typeof fetch;
    render(
        <MemoryRouter initialEntries={['/dokument-editor']}>
            <ConfirmProvider><ToastProvider>
                <DocumentEditor dokumentId={1} onClose={() => { }} />
            </ToastProvider></ConfirmProvider>
        </MemoryRouter>,
    );
    return (pfad: string) => fetchMock.mock.calls.filter(([url]) => url === pfad).map(([, init]) => JSON.parse(init!.body as string));
}

const zeile = () => screen.getByTestId('summenzeile');

async function betragInMail(aufrufe: ReturnType<typeof starte>) {
    const user = userEvent.setup();
    await kopfAktion(user, 'Versenden', /Per E-Mail senden/);
    await user.click(await screen.findByText('PDF-Datei als E-Mail-Anhang versenden'));
    await waitFor(() => expect(aufrufe('/api/email/template')).toHaveLength(1), { timeout: 3000 });
    return aufrufe('/api/email/template')[0].betrag;
}

beforeEach(() => {
    global.URL.createObjectURL = vi.fn(() => 'blob:test');
    global.URL.revokeObjectURL = vi.fn();
});

describe('DocumentEditor – Zahlbetrag mit 10 % Pauschalrabatt', () => {
    it('Rechnung: 900 € netto, in der Mail 1.071 €', async () => {
        const aufrufe = starte('RECHNUNG');
        await waitFor(() => expect(zeile()).toHaveTextContent(/Netto:1\.000,00 €−10%→900,00 €MwSt 19\s%:171,00 €Brutto:1\.071,00 €/));
        expect(await betragInMail(aufrufe)).toBe('1.071,00 €');
    });

    it('Abschlag über 300 €: kein Rabatt auf den Abschlag, 357 €', async () => {
        const aufrufe = starte('ABSCHLAGSRECHNUNG', { betragNetto: 300 });
        await waitFor(() => expect(zeile()).toHaveTextContent(/Netto:300,00 €MwSt 19\s%:57,00 €Brutto:357,00 €/));
        expect(await betragInMail(aufrufe)).toBe('357,00 €');
    });

    it('Schlussrechnung nach 300 € Abschlag: 900 − 300 = 600 € netto, 714 €', async () => {
        const aufrufe = starte('SCHLUSSRECHNUNG', { betragNetto: 600 }, 300);
        await waitFor(() => expect(zeile()).toHaveTextContent(/Netto \(Rest\):600,00 €MwSt 19\s%:114,00 €Brutto:714,00 €/));
        expect(await betragInMail(aufrufe)).toBe('714,00 €');
    });
});
