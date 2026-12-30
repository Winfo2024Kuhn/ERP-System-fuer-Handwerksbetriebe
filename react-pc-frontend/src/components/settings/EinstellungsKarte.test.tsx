import { fireEvent, render, screen } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { EinstellungsKarte } from './EinstellungsKarte';

const { toast } = vi.hoisted(() => ({ toast: { error: vi.fn(), success: vi.fn() } }));
vi.mock('../ui/toast', () => ({ useToast: () => toast }));

const stand = { laedt: false, fehler: null as string | null, neuLaden: vi.fn() };

describe('EinstellungsKarte', () => {
    beforeEach(() => vi.clearAllMocks());

    it('zeigt beim Laden weder Felder noch Fuß', () => {
        render(<EinstellungsKarte titel="Regel" stand={{ ...stand, laedt: true }} fuss={<p>Fuß</p>}><p>Felder</p></EinstellungsKarte>);
        expect(screen.getByRole('heading', { name: 'Regel' })).toBeInTheDocument();
        expect(screen.queryByText('Felder')).not.toBeInTheDocument();
        expect(screen.queryByText('Fuß')).not.toBeInTheDocument();
    });

    it('meldet einen Ladefehler einmal als Toast und bietet „Neu laden“', () => {
        const kaputt = { ...stand, fehler: 'Server weg.' };
        const { rerender } = render(<EinstellungsKarte titel="Regel" stand={kaputt}><p>Felder</p></EinstellungsKarte>);
        rerender(<EinstellungsKarte titel="Regel" stand={kaputt}><p>Felder</p></EinstellungsKarte>);
        expect(screen.getByRole('alert')).toHaveTextContent('Server weg.');
        expect(toast.error).toHaveBeenCalledExactlyOnceWith('Server weg.');
        fireEvent.click(screen.getByRole('button', { name: 'Neu laden' }));
        expect(stand.neuLaden).toHaveBeenCalledTimes(1);
    });

    it('zeigt sonst Felder und Fuß', () => {
        render(<EinstellungsKarte titel="Regel" stand={stand} fuss={<p>Fuß</p>}><p>Felder</p></EinstellungsKarte>);
        expect(screen.getByText('Felder')).toBeInTheDocument();
        expect(screen.getByText('Fuß')).toBeInTheDocument();
    });
});
