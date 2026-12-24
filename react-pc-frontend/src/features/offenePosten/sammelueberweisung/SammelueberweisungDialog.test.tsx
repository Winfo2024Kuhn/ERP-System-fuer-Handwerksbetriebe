import type { ReactNode } from 'react';
import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import { SammelueberweisungDialog } from './SammelueberweisungDialog';
import type { SammelVorschau, VorschauPosten } from './sammelRechnung';

vi.mock('../../../lib/herunterladen', () => ({ starteDownload: vi.fn() }));

const { anmeldung } = vi.hoisted(() => ({ anmeldung: { isAdmin: false } }));
vi.mock('../../../auth/AuthContext', () => ({ useOptionalAuth: () => anmeldung }));

const Rahmen = ({ children }: { children: ReactNode }) => <MemoryRouter><ToastProvider>{children}</ToastProvider></MemoryRouter>;

const posten = (id: number, teil: Partial<VorschauPosten> = {}): VorschauPosten => ({
    id, lieferantName: 'Musterstahl GmbH', dokumentNummer: `ER-${id}`, betrag: 1166.2, betragBrutto: 1190,
    skontoBetrag: 1166.2, skontoProzent: 2, skontoFrist: '2026-12-28', mitSkonto: true,
    iban: 'DE02120300000000202051', kontoinhaber: 'Musterstahl GmbH', verwendungszweck: `ER-${id} Kd-Nr 4711`, sperrgrund: null, ...teil,
});

let antwort: SammelVorschau;

beforeEach(() => {
    anmeldung.isAdmin = false;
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
        render(<SammelueberweisungDialog canApprove={false} ids={[1, 2]} onSchliessen={onSchliessen} onBezahltMarkiert={vi.fn()} />, { wrapper: Rahmen });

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

    it('sperrt den Download, wenn in den Firmendaten die IBAN fehlt, und verlinkt Admins die Firmendaten', async () => {
        anmeldung.isAdmin = true;
        antwort = { ...antwort, auftraggeberFehler: 'In den Firmendaten fehlt die eigene IBAN.' };
        render(<SammelueberweisungDialog canApprove={false} ids={[1]} onSchliessen={vi.fn()} onBezahltMarkiert={vi.fn()} />, { wrapper: Rahmen });
        const hinweis = await screen.findByRole('alert');
        expect(hinweis).toHaveTextContent('In den Firmendaten fehlt die eigene IBAN.');
        expect(within(hinweis).getByRole('link', { name: 'Firmendaten öffnen' })).toHaveAttribute('href', '/firma?reiter=firma&unterreiter=bank');
        const knopf = screen.getByRole('button', { name: 'Datei herunterladen' });
        expect(knopf).toBeDisabled();
        expect(knopf).toHaveAccessibleDescription('In den Firmendaten fehlt die eigene IBAN.');
    });

    it('führt zu „Name und Anschrift“, wenn nur der Firmenname fehlt', async () => {
        anmeldung.isAdmin = true;
        antwort = { ...antwort, auftraggeberName: null, auftraggeberFehler: 'In den Firmendaten fehlt der Firmenname.' };
        render(<SammelueberweisungDialog canApprove={false} ids={[1]} onSchliessen={vi.fn()} onBezahltMarkiert={vi.fn()} />, { wrapper: Rahmen });
        const hinweis = await screen.findByRole('alert');
        expect(within(hinweis).getByRole('link', { name: 'Firmendaten öffnen' })).toHaveAttribute('href', '/firma?reiter=firma&unterreiter=anschrift');
    });

    it('verweist ohne Admin-Recht auf einen Admin statt auf die gesperrte Seite „Firma“', async () => {
        antwort = { ...antwort, auftraggeberFehler: 'In den Firmendaten fehlt die eigene IBAN.' };
        render(<SammelueberweisungDialog canApprove={false} ids={[1]} onSchliessen={vi.fn()} onBezahltMarkiert={vi.fn()} />, { wrapper: Rahmen });

        const hinweis = await screen.findByRole('alert');
        expect(hinweis).toHaveTextContent('Ein Admin kann das unter „Firma“ eintragen.');
        expect(within(hinweis).queryByRole('link')).not.toBeInTheDocument();
    });

    it('sagt, wenn eine gewählte Rechnung nicht mehr freigegeben ist, und lässt den Rest herunterladen', async () => {
        render(<SammelueberweisungDialog canApprove={false} ids={[1, 2, 3]} onSchliessen={vi.fn()} onBezahltMarkiert={vi.fn()} />, { wrapper: Rahmen });

        expect(await screen.findByText('1 Rechnung ist nicht mehr freigegeben oder nicht mehr da und bleibt draußen.')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Datei herunterladen' })).toBeEnabled();
    });

    it('zeigt statt einer leeren Tabelle nur den Hinweis und sperrt den Download, wenn alle weg sind', async () => {
        antwort = { ...antwort, posten: [], anzahl: 0, summe: 0 };
        render(<SammelueberweisungDialog canApprove={false} ids={[1, 2]} onSchliessen={vi.fn()} onBezahltMarkiert={vi.fn()} />, { wrapper: Rahmen });

        expect(await screen.findByText('2 Rechnungen sind nicht mehr freigegeben oder nicht mehr da und bleiben draußen.')).toBeInTheDocument();
        expect(screen.queryByRole('table')).not.toBeInTheDocument();
        const knopf = screen.getByRole('button', { name: 'Datei herunterladen' });
        expect(knopf).toBeDisabled();
        expect(knopf).toHaveAccessibleDescription('Keine der ausgewählten Rechnungen kann überwiesen werden.');
    });

    it('sperrt ohne Genehmigungsrecht Beträge über dem Rechnungsbetrag', async () => {
        render(<SammelueberweisungDialog canApprove={false} ids={[1, 2]} onSchliessen={vi.fn()} onBezahltMarkiert={vi.fn()} />, { wrapper: Rahmen });
        const betrag = await screen.findByRole('textbox', { name: 'Betrag für ER-1' });
        await userEvent.clear(betrag);
        await userEvent.type(betrag, '1190,01');

        expect(screen.getByText('Höchstens der Rechnungsbetrag.')).toBeInTheDocument();
        expect(screen.queryByText('Mehr als der Rechnungsbetrag')).not.toBeInTheDocument();
        const knopf = screen.getByRole('button', { name: 'Datei herunterladen' });
        expect(knopf).toBeDisabled();
        expect(knopf).toHaveAccessibleDescription('Bitte prüfe die rot markierten Beträge.');

        await userEvent.clear(betrag);
        await userEvent.type(betrag, '1190');
        expect(knopf).toBeEnabled();
    });

    it('warnt mit Genehmigungsrecht nur, wenn der Betrag über dem Rechnungsbetrag liegt', async () => {
        render(<SammelueberweisungDialog canApprove ids={[1, 2]} onSchliessen={vi.fn()} onBezahltMarkiert={vi.fn()} />, { wrapper: Rahmen });
        const betrag = await screen.findByRole('textbox', { name: 'Betrag für ER-1' });
        await userEvent.clear(betrag);
        await userEvent.type(betrag, '1200');

        expect(screen.getByText('Mehr als der Rechnungsbetrag')).toBeInTheDocument();
        expect(screen.queryByText('Höchstens der Rechnungsbetrag.')).not.toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Datei herunterladen' })).toBeEnabled();
    });
});
