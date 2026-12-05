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

const zeichne = (d: LohnabrechnungenDaten) => render(<ToastProvider><LohnabrechnungenReiter daten={d} mitarbeiter={MAX} /></ToastProvider>);

describe('LohnabrechnungenReiter', () => {
    it('erklärt eine leere Liste und wie man nachträgt', () => {
        zeichne(daten([]));
        expect(screen.getByText('Lohnabrechnungen kommen automatisch aus den E-Mails des Steuerberaters. Fehlt eine, können Sie sie hier nachtragen.')).toBeVisible();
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
