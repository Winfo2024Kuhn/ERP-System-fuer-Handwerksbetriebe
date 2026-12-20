import type { ReactNode } from 'react';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import { SammelueberweisungDialog } from './SammelueberweisungDialog';
import type { SammelVorschau, VorschauPosten } from './sammelRechnung';

vi.mock('../../../lib/herunterladen', () => ({ starteDownload: vi.fn() }));

const Rahmen = ({ children }: { children: ReactNode }) => <MemoryRouter><ToastProvider>{children}</ToastProvider></MemoryRouter>;

const posten = (id: number, teil: Partial<VorschauPosten> = {}): VorschauPosten => ({
    id, lieferantName: 'Musterstahl GmbH', dokumentNummer: `ER-${id}`, betrag: 1166.2, betragBrutto: 1190,
    skontoBetrag: 1166.2, skontoProzent: 2, skontoFrist: '2026-12-28', mitSkonto: true,
    iban: 'DE02120300000000202051', kontoinhaber: 'Musterstahl GmbH', verwendungszweck: `ER-${id} Kd-Nr 4711`, sperrgrund: null, ...teil,
});

let antwort: SammelVorschau;

beforeEach(() => {
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL: vi.fn(() => 'blob:x'), revokeObjectURL: vi.fn() }));
    antwort = {
        posten: [posten(1), posten(2, { sperrgrund: 'Bankverbindung noch nicht bestätigt', iban: null, betrag: 50, betragBrutto: 50, skontoBetrag: null, skontoProzent: null })],
        anzahl: 1, summe: 1166.2, auftraggeberName: 'Mustermann Metallbau', auftraggeberIban: 'AT611904300234573201', auftraggeberFehler: null,
    };
    vi.stubGlobal('fetch', vi.fn(async (url: string) => {
        if (url.endsWith('/vorschau')) return { ok: true, status: 200, json: () => Promise.resolve(antwort) } as Response;
        return {
            ok: true, status: 200, headers: new Headers({ 'Content-Disposition': 'attachment; filename="Sammelueberweisung_2026-12-20.xml"' }),
            blob: () => Promise.resolve(new Blob(['<x/>'])),
        } as unknown as Response;
    }));
});

afterEach(() => vi.unstubAllGlobals());

describe('SammelueberweisungDialog', () => {
    it('zeigt Beträge als Eingabe, gesperrte Rechnungen mit Grund und führt zum zweiten Schritt', async () => {
        const onSchliessen = vi.fn();
        render(<SammelueberweisungDialog ids={[1, 2]} onSchliessen={onSchliessen} onBezahltMarkiert={vi.fn()} />, { wrapper: Rahmen });

        const dialog = await screen.findByRole('dialog', { name: 'Sammelüberweisung' });
        const betrag = await within(dialog).findByRole('textbox', { name: 'Betrag für ER-1' });
        expect(betrag).toHaveValue('1166,20');
        expect(within(dialog).getByText('DE02 1203 0000 0000 2020 51')).toBeInTheDocument();
        expect(within(dialog).getByText('Bankverbindung noch nicht bestätigt')).toBeInTheDocument();
        expect(within(dialog).getByText('1 Rechnung · 1.166,20 €')).toBeInTheDocument();

        await userEvent.click(within(dialog).getByRole('button', { name: /Voller Betrag 1\.190,00\s€ für ER-1/ }));
        expect(betrag).toHaveValue('1190,00');
        expect(within(dialog).getByText('1 Rechnung · 1.190,00 €')).toBeInTheDocument();

        await userEvent.click(within(dialog).getByRole('button', { name: 'Datei herunterladen' }));
        expect(await within(dialog).findByText('Sammelueberweisung_2026-12-20.xml')).toBeInTheDocument();
        expect(within(dialog).getByText(/Lade sie im Onlinebanking hoch/)).toBeInTheDocument();
        await userEvent.click(within(dialog).getByRole('button', { name: 'Später' }));
        expect(onSchliessen).toHaveBeenCalled();
    });

    it('sperrt den Download, wenn in den Firmendaten die IBAN fehlt, und verlinkt die Firmendaten', async () => {
        antwort = { ...antwort, auftraggeberFehler: 'In den Firmendaten fehlt die eigene IBAN.' };
        render(<SammelueberweisungDialog ids={[1]} onSchliessen={vi.fn()} onBezahltMarkiert={vi.fn()} />, { wrapper: Rahmen });
        const hinweis = await screen.findByRole('alert');
        expect(hinweis).toHaveTextContent('In den Firmendaten fehlt die eigene IBAN.');
        expect(within(hinweis).getByRole('link', { name: 'Firmendaten öffnen' })).toHaveAttribute('href', '/firma');
        const knopf = screen.getByRole('button', { name: 'Datei herunterladen' });
        expect(knopf).toBeDisabled();
        expect(knopf).toHaveAccessibleDescription('In den Firmendaten fehlt die eigene IBAN.');
    });
});
