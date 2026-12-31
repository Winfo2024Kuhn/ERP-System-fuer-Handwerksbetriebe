import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { BelegListe, type BelegListeProps } from './BelegListe';
import { beleg } from './belegTestdaten';

const grund: BelegListeProps = {
    titel: 'Kassenbons', eintraege: [], gesamt: 0, laedt: false, laedtMehr: false, fehler: null, leer: <p>Nichts da</p>,
    onMehrLaden: vi.fn(), onNeuLaden: vi.fn(), onOeffne: vi.fn(),
};

describe('BelegListe', () => {
    it('zeigt Laden, leer und Fehler verschieden', () => {
        const onNeuLaden = vi.fn();
        const { rerender } = render(<BelegListe {...grund} laedt />);
        expect(screen.getByRole('status', { name: 'Belege werden geladen' })).toBeInTheDocument();
        rerender(<BelegListe {...grund} />);
        expect(screen.getByText('Nichts da')).toBeInTheDocument();
        rerender(<BelegListe {...grund} fehler="Die Belege konnten nicht geladen werden." onNeuLaden={onNeuLaden} />);
        fireEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
        expect(onNeuLaden).toHaveBeenCalled();
    });

    it('blendet eine leere Gruppe ganz aus', () => {
        render(<BelegListe {...grund} leer={null} />);
        expect(screen.queryByRole('region')).toBeNull();
    });

    it('öffnet per Klick und lädt mehr', () => {
        const onOeffne = vi.fn();
        const onMehrLaden = vi.fn();
        const liste = [beleg({ id: 1, belegNummer: 'RE-1' }), beleg({ id: 2, belegNummer: 'RE-2' })];
        render(<BelegListe {...grund} eintraege={liste} gesamt={60} onOeffne={onOeffne} onMehrLaden={onMehrLaden} />);
        expect(screen.getByText('2 von 60 angezeigt')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: /RE-2/ }));
        expect(onOeffne).toHaveBeenCalledWith(liste[1]);
        fireEvent.click(screen.getByRole('button', { name: 'Mehr laden' }));
        expect(onMehrLaden).toHaveBeenCalled();
    });
});
