import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import { BgFassungenDialog } from './BgFassungenDialog';
import type { BgBescheid } from './bgBeitragTypen';

const BESCHEID: BgBescheid = {
    id: 7, jahr: 2025, beitrag: 3786, lohnsumme: 176900, satzProzent: 2.1402, pdfName: 'BGHM-Bescheid-2025.pdf',
    eingetragenAm: '2026-04-12T09:30:00', geaendertAm: '2026-06-01T10:00:00', anzahlFassungen: 11,
};
const fassung = (id: number) => ({ id, jahr: 2025, beitrag: 3650, lohnsumme: 176900, satzProzent: 2.0633, pdfName: `alt-${id}.pdf`, ersetztAm: '2026-06-01T10:00:00',
    ersetztVon: id === 11 ? null : 'Max Mustermann' });

let aufrufe: string[];
beforeEach(() => {
    aufrufe = [];
    global.fetch = vi.fn((url: string) => {
        aufrufe.push(url);
        const seite = Number(new URL(url, 'http://localhost').searchParams.get('seite') ?? 0);
        const eintraege = seite === 0 ? Array.from({ length: 10 }, (_, i) => fassung(i + 1)) : [fassung(11)];
        return Promise.resolve(new Response(JSON.stringify({ gesamt: 11, seite, seitenGroesse: 10, eintraege }), { status: 200 }));
    }) as unknown as typeof fetch;
});
afterEach(() => vi.restoreAllMocks());

describe('BgFassungenDialog', () => {
    it('zeigt die Fassungen mit Beitrag, Lohnsumme und Satz und blättert seitenweise', async () => {
        const user = userEvent.setup();
        render(<ToastProvider><BgFassungenDialog bescheid={BESCHEID} onSchliessen={vi.fn()} /></ToastProvider>);
        expect(screen.getByRole('dialog', { name: 'Frühere Fassungen 2025' })).toBeVisible();
        expect(await screen.findAllByText(/Beitrag 3\.650,00 € · Lohnsumme 176\.900,00 € · Satz 2,06/)).toHaveLength(10);
        expect(aufrufe[0]).toBe('/api/firma/bg-bescheide/7/fassungen?seite=0&groesse=10');
        expect(screen.getAllByText(/^Ersetzt am 01\.06\.2026.* von Max Mustermann$/)).toHaveLength(10);

        await user.click(screen.getByRole('button', { name: 'Weiter' }));
        await waitFor(() => expect(screen.getAllByRole('listitem')).toHaveLength(1));
        expect(screen.getByText('Seite 2 von 2 · 11 Fassungen')).toBeVisible();
        expect(screen.getByText(/^Ersetzt am 01\.06\.2026/).textContent).not.toMatch(/ von /);
    });

    it('meldet einen Ladefehler', async () => {
        global.fetch = vi.fn(() => Promise.resolve(new Response(JSON.stringify({ message: 'Bescheid nicht gefunden.' }), { status: 404 }))) as unknown as typeof fetch;
        render(<ToastProvider><BgFassungenDialog bescheid={BESCHEID} onSchliessen={vi.fn()} /></ToastProvider>);
        expect(await screen.findAllByText('Bescheid nicht gefunden.')).not.toHaveLength(0);
    });
});
