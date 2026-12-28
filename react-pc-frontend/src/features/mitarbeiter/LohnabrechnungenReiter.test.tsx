import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { LohnabrechnungenReiter } from './LohnabrechnungenReiter';
import type { Lohnabrechnung } from './mitarbeiterTypen';
import type { LohnabrechnungenDaten } from './useLohnabrechnungen';

const MAX = { id: 4, name: 'Max Mustermann' };
const abrechnung = (teil: Partial<Lohnabrechnung>): Lohnabrechnung => ({
    id: 1, mitarbeiterId: 4, mitarbeiterName: 'Max Mustermann', steuerberaterId: null, steuerberaterName: null,
    jahr: 2026, monat: 3, originalDateiname: 'lohn.pdf', downloadUrl: '/api/lohnabrechnungen/1/download',
    bruttolohn: 3000, nettolohn: 2000, importDatum: '2026-04-01', status: 'IMPORTIERT', hatPdf: true, ...teil,
});
const daten = (liste: Lohnabrechnung[]): LohnabrechnungenDaten => ({
    lohnabrechnungen: liste, laedt: false, filterJahr: 'alle', setFilterJahr: vi.fn(), filterMonat: 'alle', setFilterMonat: vi.fn(), neuLaden: vi.fn(),
});

beforeEach(() => {
    global.fetch = vi.fn(() => Promise.resolve(new Response(JSON.stringify({ id: 2 }), { status: 201 }))) as unknown as typeof fetch;
});
afterEach(() => { vi.useRealTimers(); vi.restoreAllMocks(); });

const zeichne = (d: LohnabrechnungenDaten, darfAendern = true) => render(<ToastProvider><LohnabrechnungenReiter daten={d} mitarbeiter={MAX} darfAendern={darfAendern} /></ToastProvider>);

describe('LohnabrechnungenReiter', () => {
    it('erklärt eine leere Liste und wie man nachträgt', () => {
        zeichne(daten([]));
        expect(screen.getByText('Lohnabrechnungen kommen automatisch aus den E-Mails des Steuerberaters. Fehlt eine, kannst du sie hier nachtragen.')).toBeVisible();
    });

    it('zeigt ohne Admin-Recht alles zum Ansehen, aber kein Nachtragen und keinen Stift', () => {
        const { unmount } = zeichne(daten([abrechnung({ anzahlFassungen: 2 })]), false);
        expect(screen.getByRole('button', { name: 'PDF ansehen' })).toBeVisible();
        expect(screen.getByRole('link', { name: 'PDF herunterladen' })).toBeVisible();
        expect(screen.getByText('2 frühere Fassungen')).toBeVisible();
        expect(screen.queryByRole('button', { name: 'Lohnabrechnung nachtragen' })).toBeNull();
        expect(screen.queryByRole('button', { name: 'Lohnabrechnung bearbeiten' })).toBeNull();
        unmount();

        zeichne(daten([]), false);
        expect(screen.getByText('Lohnabrechnungen kommen automatisch aus den E-Mails des Steuerberaters. Fehlt eine, kann ein Admin sie nachtragen.')).toBeVisible();
    });

    it('zeigt Ansehen und Herunterladen nur bei Abrechnungen mit PDF und kennzeichnet von Hand nachgetragene', () => {
        zeichne(daten([
            abrechnung({ id: 1, monat: 3 }),
            abrechnung({ id: 2, monat: 2, downloadUrl: null, originalDateiname: null, hatPdf: false, status: 'VON_HAND' }),
        ]));
        expect(screen.getAllByRole('button', { name: 'PDF ansehen' })).toHaveLength(1);
        expect(screen.getAllByRole('link', { name: 'PDF herunterladen' })).toHaveLength(1);
        expect(screen.getByText('Februar 2026')).toBeVisible();
        expect(screen.getAllByText('Von Hand nachgetragen')).toHaveLength(1);
    });

    it('nennt frühere Fassungen an der Zeile', () => {
        zeichne(daten([abrechnung({ id: 1, anzahlFassungen: 2 }), abrechnung({ id: 2, monat: 2, anzahlFassungen: 1 }), abrechnung({ id: 3, monat: 1 })]));
        expect(screen.getByText('2 frühere Fassungen')).toBeVisible();
        expect(screen.getByText('1 frühere Fassung')).toBeVisible();
        expect(screen.getAllByText(/frühere Fassung/)).toHaveLength(2);
    });

    it('bietet an jeder Zeile „Lohnabrechnung bearbeiten“, auch ohne PDF, und lädt nach dem Ändern neu', async () => {
        const d = daten([
            abrechnung({ id: 1, monat: 3 }),
            abrechnung({ id: 2, monat: 2, downloadUrl: null, originalDateiname: null, hatPdf: false, status: 'VON_HAND', bruttolohn: 2879.8 }),
        ]);
        zeichne(d);
        const stifte = screen.getAllByRole('button', { name: 'Lohnabrechnung bearbeiten' });
        expect(stifte).toHaveLength(2);

        await userEvent.click(stifte[1]);
        const dialog = screen.getByRole('dialog', { name: 'Lohnabrechnung bearbeiten' });
        expect(dialog).toBeVisible();
        expect(screen.getByRole('combobox', { name: 'Monat' })).toHaveTextContent('Februar');
        await userEvent.clear(screen.getByRole('textbox', { name: 'Bruttolohn in €' }));
        await userEvent.type(screen.getByRole('textbox', { name: 'Bruttolohn in €' }), '2.900');
        await userEvent.click(screen.getByRole('button', { name: 'Lohnabrechnung speichern' }));

        expect(await screen.findByText('Lohnabrechnung für Max Mustermann, Februar 2026 gespeichert.')).toBeVisible();
        expect(d.neuLaden).toHaveBeenCalledTimes(1);
        expect(screen.queryByRole('dialog', { name: 'Lohnabrechnung bearbeiten' })).toBeNull();
    });

    it('trägt mit festem Mitarbeiter nach, vorbelegt mit dem Vormonat, und lädt danach neu', async () => {
        vi.useFakeTimers({ toFake: ['Date'] });
        vi.setSystemTime(new Date(2026, 2, 15));
        const d = daten([]);
        zeichne(d);

        await userEvent.click(screen.getByRole('button', { name: 'Lohnabrechnung nachtragen' }));
        expect(screen.getByRole('combobox', { name: 'Mitarbeiter' })).toHaveTextContent('Max Mustermann');
        expect(screen.getByRole('combobox', { name: 'Mitarbeiter' })).toBeDisabled();
        expect(screen.getByRole('combobox', { name: 'Monat' })).toHaveTextContent('Februar');
        expect(screen.getByRole('combobox', { name: 'Monat' })).toBeEnabled();

        await userEvent.type(screen.getByRole('textbox', { name: 'Bruttolohn in €' }), '2.879,80');
        await userEvent.click(screen.getByRole('button', { name: 'Lohnabrechnung speichern' }));

        expect(await screen.findByText('Lohnabrechnung für Max Mustermann, Februar 2026 gespeichert.')).toBeVisible();
        expect(d.neuLaden).toHaveBeenCalledTimes(1);
        expect(screen.queryByRole('dialog')).toBeNull();
    });
});
