import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ToastProvider } from '../../components/ui/toast';
import { describe, expect, it, vi } from 'vitest';
import { LohnabrechnungenListe } from './LohnabrechnungenListe';
import type { LohnabrechnungDto } from './firmaTypen';
import type { useSteuerberaterUnterlagen } from './useSteuerberaterUnterlagen';

const abrechnung = (teil: Partial<LohnabrechnungDto>): LohnabrechnungDto => ({
    id: 1, mitarbeiterId: 4, mitarbeiterName: 'Max Mustermann', steuerberaterId: 2, steuerberaterName: 'Steuerbüro Muster',
    jahr: 2026, monat: 3, originalDateiname: 'lohn.pdf', downloadUrl: '/api/lohnabrechnungen/1/download',
    bruttolohn: 3000, nettolohn: 2000, importDatum: '2026-04-01', status: 'IMPORTIERT', hatPdf: true, ...teil,
});

const unterlagen = (liste: LohnabrechnungDto[]) => ({
    lohnabrechnungen: liste, jahr: 2026, verfuegbareJahre: [2026], setJahr: vi.fn(),
    steuerberaterFilter: 'ALL', setSteuerberaterFilter: vi.fn(), ladeLohnabrechnungenNeu: vi.fn(), ladeJahre: vi.fn(),
}) as unknown as ReturnType<typeof useSteuerberaterUnterlagen>;

describe('LohnabrechnungenListe', () => {
    it('zeigt den PDF-Knopf nur bei Abrechnungen mit PDF', () => {
        render(<LohnabrechnungenListe steuerberater={[]} unterlagen={unterlagen([
            abrechnung({ id: 1 }),
            abrechnung({ id: 2, monat: 2, downloadUrl: null, originalDateiname: null, steuerberaterId: null, steuerberaterName: null, nettolohn: null, hatPdf: false, status: 'VON_HAND' }),
        ])} />);
        expect(screen.getAllByText('Max Mustermann')).toHaveLength(2);
        expect(screen.getAllByRole('link', { name: 'PDF öffnen' })).toHaveLength(1);
        expect(screen.getAllByText('Von Hand nachgetragen')).toHaveLength(1);
    });

    it('zeigt „Neu“ in den Farben des Design-Systems', () => {
        render(<LohnabrechnungenListe steuerberater={[]} unterlagen={unterlagen([abrechnung({ status: 'NEU' })])} />);
        expect(screen.getByText('Neu').className).not.toMatch(/blue/);
        expect(screen.getByText('Neu').className).toMatch(/rose/);
    });

    it('öffnet „Sammel-PDF zuordnen“ aus der Filterleiste', async () => {
        global.fetch = vi.fn(() => Promise.resolve(new Response('[]', { status: 200 }))) as unknown as typeof fetch;
        render(<ToastProvider><LohnabrechnungenListe steuerberater={[]} unterlagen={unterlagen([])} /></ToastProvider>);
        await userEvent.click(screen.getByRole('button', { name: 'Sammel-PDF zuordnen' }));
        expect(screen.getByRole('dialog', { name: 'Sammel-PDF zuordnen' })).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Abbrechen' }));
        expect(screen.queryByRole('dialog', { name: 'Sammel-PDF zuordnen' })).toBeNull();
    });
});
