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
    lohnabrechnungen: liste, lohnGesamt: liste.length, lohnLaedt: false, lohnFehler: false, lohnSeite: 0, setLohnSeite: vi.fn(),
    jahr: 2026, verfuegbareJahre: [2026], setJahr: vi.fn(), monat: 'alle', setMonat: vi.fn(),
    steuerberaterFilter: 'ALL', setSteuerberaterFilter: vi.fn(), ladeLohnabrechnungenNeu: vi.fn(), ladeJahre: vi.fn(),
}) as unknown as ReturnType<typeof useSteuerberaterUnterlagen>;

describe('LohnabrechnungenListe', () => {
    it('zeigt den PDF-Knopf nur bei Abrechnungen mit PDF', () => {
        render(<LohnabrechnungenListe steuerberater={[]} unterlagen={unterlagen([
            abrechnung({ id: 1 }),
            abrechnung({ id: 2, monat: 2, downloadUrl: null, originalDateiname: null, steuerberaterId: null, steuerberaterName: null, nettolohn: null, hatPdf: false, status: 'VON_HAND' }),
        ])} />);
        expect(screen.getAllByText('Max Mustermann')).toHaveLength(2);
        expect(screen.getAllByRole('button', { name: /^PDF ansehen/ })).toHaveLength(1);
        expect(screen.getAllByText('Von Hand nachgetragen')).toHaveLength(1);
    });

    it('öffnet die PDF als Vorschau im Browser statt als Download', async () => {
        global.fetch = vi.fn(() => Promise.resolve(new Response('', { status: 404 }))) as unknown as typeof fetch;
        render(<LohnabrechnungenListe steuerberater={[]} unterlagen={unterlagen([abrechnung({})])} />);
        expect(screen.queryByRole('link', { name: /PDF/ })).toBeNull();
        await userEvent.click(screen.getByRole('button', { name: 'PDF ansehen: Max Mustermann März 2026' }));
        expect(screen.getByRole('dialog', { name: 'Lohnabrechnung Max Mustermann März 2026' })).toBeVisible();
    });

    it('zeigt die Gesamtzahl vom Server und blättert über die Seitenleiste', async () => {
        const u = { ...unterlagen([abrechnung({})]), lohnGesamt: 60 } as ReturnType<typeof useSteuerberaterUnterlagen>;
        render(<LohnabrechnungenListe steuerberater={[]} unterlagen={u} />);
        expect(screen.getByText('60 Lohnabrechnungen gefunden')).toBeVisible();
        expect(screen.getByText('Seite 1 von 3 · 60 Lohnabrechnungen')).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Weiter' }));
        expect(u.setLohnSeite).toHaveBeenCalledWith(1);
    });

    it('unterscheidet Laden, Fehler und leer', async () => {
        const { rerender } = render(<LohnabrechnungenListe steuerberater={[]} unterlagen={{ ...unterlagen([]), lohnLaedt: true } as ReturnType<typeof useSteuerberaterUnterlagen>} />);
        expect(screen.getByLabelText('Lohnabrechnungen werden geladen')).toBeVisible();
        expect(screen.queryByText('Keine Lohnabrechnungen für diesen Zeitraum gefunden')).toBeNull();

        const mitFehler = { ...unterlagen([]), lohnFehler: true } as ReturnType<typeof useSteuerberaterUnterlagen>;
        rerender(<LohnabrechnungenListe steuerberater={[]} unterlagen={mitFehler} />);
        await userEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
        expect(mitFehler.ladeLohnabrechnungenNeu).toHaveBeenCalled();

        rerender(<LohnabrechnungenListe steuerberater={[]} unterlagen={unterlagen([])} />);
        expect(screen.getByText('Keine Lohnabrechnungen für diesen Zeitraum gefunden')).toBeVisible();
    });

    it('filtert nach Monat', async () => {
        const u = unterlagen([]);
        render(<LohnabrechnungenListe steuerberater={[]} unterlagen={u} />);
        await userEvent.click(screen.getByLabelText('Monat'));
        await userEvent.click(await screen.findByRole('option', { name: 'Mai' }));
        expect(u.setMonat).toHaveBeenCalledWith('5');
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
