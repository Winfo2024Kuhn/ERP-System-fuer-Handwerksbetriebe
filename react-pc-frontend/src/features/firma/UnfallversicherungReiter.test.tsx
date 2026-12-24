import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { ToastProvider } from '../../components/ui/toast';
import type { BgSatzInfo } from '../../lib/bgSatz';
import { UnfallversicherungReiter } from './UnfallversicherungReiter';
import type { FirmenEntwurf } from './firmaTypen';
import type { BgJahr } from './bgBeitrag/bgBeitragTypen';

const FIRMA = { id: 1, firmenname: 'Mustermann Metallbau', gewerkId: 4, gewerkName: 'Metallbau', bgName: 'BGHM', bgSatzVorschlag: 1.85, bgSatzOverride: '' } as unknown as FirmenEntwurf;
const BESCHEID = {
    id: 7, jahr: 2025, beitrag: 3786, lohnsumme: 176900, satzProzent: 2.1402, pdfName: 'BGHM-Bescheid-2025.pdf',
    eingetragenAm: '2026-04-12T09:30:00', geaendertAm: '2026-04-12T09:30:00', anzahlFassungen: 2,
};
const SATZ_BESCHEID: BgSatzInfo = { prozent: 2.14, quelle: 'BESCHEID', bescheidJahr: 2025, gewerkName: null };
const SATZ_GEWERK: BgSatzInfo = { prozent: 1.85, quelle: 'GEWERK', bescheidJahr: null, gewerkName: 'Metallbau' };
const JAHRE: BgJahr[] = [
    { jahr: 2026, lohnsummeErp: 182400, hochgerechnetProzent: 2.14, hochgerechnetBeitrag: 3903.36, bescheid: null },
    { jahr: 2025, lohnsummeErp: 176900, hochgerechnetProzent: 1.85, hochgerechnetBeitrag: 3272.65, bescheid: BESCHEID },
];
const seite = (eintraege: BgJahr[]) => ({ eintraege, gesamt: eintraege.length, seite: 0, seitenGroesse: 10 });

afterEach(() => vi.restoreAllMocks());

const ENTWURF = { firma: FIRMA, aendern: vi.fn(), ungespeichert: true, speichert: false, verwerfen: vi.fn() };
const ansicht = (thema: 'gewerk' | 'beitraege', onSpeichern: () => Promise<boolean>) => (
    <ToastProvider><ConfirmProvider>
        <UnfallversicherungReiter thema={thema} entwurf={ENTWURF} gewerke={[]} onSpeichern={onSpeichern} />
    </ConfirmProvider></ToastProvider>
);

function zeichne(satz: BgSatzInfo, jahre: BgJahr[], onSpeichern = vi.fn(() => Promise.resolve(true))) {
    const aufrufe: string[] = [];
    global.fetch = vi.fn((url: string) => {
        aufrufe.push(url);
        const body = url === '/api/firma/bg-satz' ? satz : seite(jahre);
        return Promise.resolve(new Response(JSON.stringify(body), { status: 200 }));
    }) as unknown as typeof fetch;
    const { rerender } = render(ansicht('gewerk', onSpeichern));
    return { aufrufe, onSpeichern, oeffne: (thema: 'gewerk' | 'beitraege') => rerender(ansicht(thema, onSpeichern)) };
}

describe('UnfallversicherungReiter', () => {
    it('zeigt den Satz aus dem Bescheid ohne eigenes Feld und die Jahre hochgerechnet und laut Bescheid', async () => {
        const { aufrufe, oeffne } = zeichne(SATZ_BESCHEID, JAHRE);
        const kasten = await screen.findByRole('region', { name: 'Satz für die Kalkulation' });
        expect(await within(kasten).findByText('aus deinem Bescheid für 2025')).toBeVisible();
        expect(within(kasten).getByText(/^2,14/)).toBeVisible();
        expect(screen.queryByRole('textbox', { name: 'Eigener Satz, solange kein Bescheid vorliegt' })).toBeNull();

        oeffne('beitraege');
        const zeile2025 = await screen.findByRole('row', { name: /^2025/ });
        expect(within(zeile2025).getByText('3.786,00 €')).toBeVisible();
        expect(within(zeile2025).getByRole('button', { name: '2 frühere Fassungen' })).toBeVisible();
        const zeile2026 = screen.getByRole('row', { name: /^2026/ });
        expect(within(zeile2026).getByText('noch offen')).toBeVisible();
        expect(within(zeile2026).getByRole('button', { name: 'Bescheid für 2026 eintragen' })).toBeVisible();
        expect(screen.getByRole('button', { name: 'Bescheid eintragen' })).toBeVisible();
        expect([...aufrufe].sort()).toEqual(['/api/firma/bg-beitraege?seite=0&groesse=10', '/api/firma/bg-satz']);
    });

    it('bietet ohne Bescheid den eigenen Satz an und lädt nach dem Speichern Satz und Jahre neu', async () => {
        const user = userEvent.setup();
        const { aufrufe, onSpeichern, oeffne } = zeichne(SATZ_GEWERK, []);
        expect(await screen.findByText('Standard für Metallbau, noch kein Bescheid eingetragen')).toBeVisible();
        expect(screen.getByRole('textbox', { name: 'Eigener Satz, solange kein Bescheid vorliegt' })).toBeVisible();
        oeffne('beitraege');
        expect(await screen.findByText('Noch keine Jahre mit Löhnen oder Bescheiden.')).toBeVisible();
        oeffne('gewerk');

        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(onSpeichern).toHaveBeenCalled();
        await waitFor(() => expect(aufrufe).toHaveLength(4));
        expect(aufrufe.filter(u => u === '/api/firma/bg-satz')).toHaveLength(2);
        expect(aufrufe.filter(u => u === '/api/firma/bg-beitraege?seite=0&groesse=10')).toHaveLength(2);
    });

    it('zeigt je einen Fehler mit „Neu laden“, wenn Satz und Jahre nicht laden', async () => {
        global.fetch = vi.fn(() => Promise.resolve(new Response('{}', { status: 500 }))) as unknown as typeof fetch;
        const speichern = vi.fn(() => Promise.resolve(true));
        const { rerender } = render(ansicht('gewerk', speichern));
        expect(await screen.findByRole('button', { name: 'Neu laden' })).toBeVisible();
        expect(screen.getByRole('textbox', { name: 'Eigener Satz, solange kein Bescheid vorliegt' })).toBeVisible();
        rerender(ansicht('beitraege', speichern));
        expect(await screen.findByRole('button', { name: 'Neu laden' })).toBeVisible();
    });
});
