import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ArtikelWaehlenDialog } from './ArtikelWaehlenDialog';

const TREFFER = [
    { id: 7, produktname: 'Sechskantschraube M8', positionsEinheit: 'Stk', guenstigsterPreis: 0.4 },
    { id: 8, produktname: 'Sechskantschraube M10', positionsEinheit: 'Stk', guenstigsterPreis: 0.6 },
];

describe('ArtikelWaehlenDialog', () => {
    beforeEach(() => {
        vi.stubGlobal('fetch', vi.fn(async (url: string) => {
            if (url.includes('/filteroptionen')) {
                return { ok: true, json: async () => ({ produktlinien: [], werkstoffe: [], profilformen: [] }) };
            }
            return { ok: true, json: async () => ({ artikel: TREFFER, gesamt: TREFFER.length, seite: 0, seitenGroesse: 20 }) };
        }));
    });

    it('rendert geschlossen nichts', () => {
        const { container } = render(
            <ArtikelWaehlenDialog offen={false} nummer="W-4711" sendet={false} onSchliessen={() => {}} onWaehlen={() => {}} />,
            { wrapper: MemoryRouter },
        );
        expect(container).toBeEmptyDOMElement();
    });

    it('nennt die Nummer im Titel und meldet den gewählten Artikel', async () => {
        const onWaehlen = vi.fn();
        render(
            <ArtikelWaehlenDialog offen nummer="W-4711" sendet={false} onSchliessen={() => {}} onWaehlen={onWaehlen} />,
            { wrapper: MemoryRouter },
        );
        expect(screen.getByRole('dialog', { name: 'Artikel für Nr. W-4711 wählen' })).toBeVisible();
        await userEvent.click(await screen.findByRole('button', { name: 'Sechskantschraube M10 an- oder abwählen' }));
        expect(onWaehlen).toHaveBeenCalledWith(expect.objectContaining({ id: 8 }));
    });

    it('nimmt keine zweite Wahl an und sperrt Abbrechen, solange zugeordnet wird', async () => {
        const onWaehlen = vi.fn();
        render(
            <ArtikelWaehlenDialog offen nummer="W-4711" sendet onSchliessen={() => {}} onWaehlen={onWaehlen} />,
            { wrapper: MemoryRouter },
        );
        await userEvent.click(await screen.findByRole('button', { name: 'Sechskantschraube M8 an- oder abwählen' }));
        expect(onWaehlen).not.toHaveBeenCalled();
        expect(screen.getByRole('button', { name: 'Abbrechen' })).toBeDisabled();
        expect(screen.getByText('Wird zugeordnet …')).toBeVisible();
    });
});
