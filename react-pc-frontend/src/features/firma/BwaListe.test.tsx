import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { BwaListe } from './BwaListe';
import { testBwa } from '../bwa/bwaTestdaten';
import type { Bwa } from '../bwa/bwaTypen';
import type { useSteuerberaterUnterlagen } from './useSteuerberaterUnterlagen';

function unterlagen(bwaListe: Bwa[]) {
    return {
        jahr: 2026, setJahr: vi.fn(), verfuegbareJahre: [2026], steuerberaterFilter: 'ALL', setSteuerberaterFilter: vi.fn(),
        lohnabrechnungen: [], bwaListe, ladeJahre: vi.fn(), ladeBwaNeu: vi.fn(),
    } as unknown as ReturnType<typeof useSteuerberaterUnterlagen>;
}

function zeichne(liste: Bwa[]) {
    const u = unterlagen(liste);
    render(<ToastProvider><ConfirmProvider><BwaListe unterlagen={u} /></ConfirmProvider></ToastProvider>);
    return u;
}

afterEach(() => vi.unstubAllGlobals());

describe('BwaListe', () => {
    it('zeigt je Datei Monat, Art, Lesequelle, Zeilen und Summe statt der alten Felder', () => {
        zeichne([
            testBwa({ positionen: [] }),
            testBwa({ id: 8, dokumentArt: 'AUSWERTUNG', zaehltFuerStundensatz: false, leseQuelle: 'KI', anzahlZeilen: 0, summeKosten: 0, positionen: [] }),
        ]);
        const karten = screen.getAllByRole('button', { name: /BWA September 2026/ });
        expect(karten).toHaveLength(2);
        expect(karten[0]).toHaveTextContent('Summen & Salden · zählt für den Stundensatz');
        expect(karten[0]).toHaveTextContent('vom Server gelesen');
        expect(karten[0]).toHaveTextContent('2 Kostenzeilen');
        expect(karten[0]).toHaveTextContent('3.150,00');
        expect(karten[1]).toHaveTextContent('Auswertung · nur abgelegt');
        expect(karten[1]).toHaveTextContent('von KI gelesen');
        expect(screen.queryByText(/Gemeinkosten|Analysiert|Ausstehend/)).toBeNull();
        expect(screen.getByRole('button', { name: 'BWA hochladen' })).toBeVisible();
        expect(screen.getByRole('button', { name: 'Mehr zu: BWA und Auswertungen' })).toBeVisible();
    });

    it('öffnet per Klick die Zeilen und lädt nach Änderungen die Liste neu', async () => {
        const bwa = testBwa();
        vi.stubGlobal('fetch', vi.fn().mockImplementation(async (_url: string, init?: RequestInit) => ({
            ok: true, status: 200, json: async () => (init?.method === 'PUT' ? { ...bwa, dokumentArt: 'AUSWERTUNG' } : bwa),
        })));
        const u = zeichne([testBwa({ positionen: [] })]);
        await userEvent.click(screen.getByRole('button', { name: /BWA September 2026/ }));
        const dialog = await screen.findByRole('dialog', { name: 'BWA September 2026' });
        await userEvent.click(within(dialog).getByRole('combobox', { name: 'Art der Datei' }));
        await userEvent.click(screen.getByRole('option', { name: 'Auswertung (nur ablegen)' }));
        await userEvent.click(within(dialog).getByRole('button', { name: 'Schließen' }));
        expect(u.ladeBwaNeu).toHaveBeenCalled();
    });

    it('zeigt einen Leer-Zustand', () => {
        zeichne([]);
        expect(screen.getByText('Für 2026 ist noch keine BWA abgelegt.')).toBeVisible();
    });
});
