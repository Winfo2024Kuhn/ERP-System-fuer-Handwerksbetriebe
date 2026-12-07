import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { BelegListe, type BelegListeProps } from './BelegListe';
import { beleg } from './belegTestdaten';

const grund: BelegListeProps = {
    ansicht: 'eingang', suche: '', eintraege: [], gesamt: 0, laedt: false, laedtMehr: false, fehler: null, keinRecht: false,
    onMehrLaden: vi.fn(), onNeuLaden: vi.fn(), onOeffne: vi.fn(),
};

describe('BelegListe', () => {
    it('zeigt beim ersten Laden Platzhalter statt einer leeren Fläche', () => {
        render(<BelegListe {...grund} laedt />);
        expect(screen.getByRole('status', { name: 'Belege werden geladen' })).toBeInTheDocument();
    });

    it('unterscheidet „noch keine Belege“ von „nichts gefunden“', () => {
        const { rerender } = render(<BelegListe {...grund} />);
        expect(screen.getByText('Keine offenen Belege zur Prüfung')).toBeInTheDocument();
        rerender(<BelegListe {...grund} ansicht="alle" />);
        expect(screen.getByText('Noch keine Belege')).toBeInTheDocument();
        rerender(<BelegListe {...grund} ansicht="alle" suche="Mustermann" />);
        expect(screen.getByText('Keine Belege zu „Mustermann“ gefunden.')).toBeInTheDocument();
    });

    it('zeigt fehlendes Recht und Ladefehler mit „Erneut laden“', () => {
        const onNeuLaden = vi.fn();
        const { rerender } = render(<BelegListe {...grund} keinRecht fehler="x" />);
        expect(screen.getByText('Keine Berechtigung für Belege')).toBeInTheDocument();
        rerender(<BelegListe {...grund} fehler="Die Belege konnten nicht geladen werden." onNeuLaden={onNeuLaden} />);
        expect(screen.getByText('Die Belege konnten nicht geladen werden.')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Erneut laden' }));
        expect(onNeuLaden).toHaveBeenCalled();
    });

    it('listet Belege mit Zähler, öffnet per Klick und lädt mehr', () => {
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
