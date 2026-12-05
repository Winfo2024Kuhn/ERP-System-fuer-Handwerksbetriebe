import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { MonatsDiagramm } from './MonatsDiagramm';
import { testKennzahlen } from './testDaten';

interface BarProps {
    data: { labels: string[]; datasets: { label: string; data: number[]; backgroundColor: string[] }[] };
    options: { animation: boolean; onClick: (ereignis: unknown, elemente: { index: number }[]) => void };
}
let letzteProps: BarProps | null = null;
vi.mock('react-chartjs-2', () => ({
    Bar: (props: BarProps) => {
        letzteProps = props;
        return <div data-testid="balken">{props.data.datasets.map(d => d.label).join(' | ')}</div>;
    },
}));

const monate = testKennzahlen().monate;
// formatEur setzt ein geschütztes Leerzeichen vor das Euro-Zeichen.
const MAERZ = /^März 2026: 300,00\s€, Vorjahr 240,00\s€$/;

describe('MonatsDiagramm', () => {
    it('zeichnet zwölf Balkenpaare für Jahr und Vorjahr, ohne Animation, mit Legende', () => {
        render(<MonatsDiagramm jahr={2026} monate={monate} gewaehlterMonat={null} onMonat={vi.fn()} />);
        expect(screen.getByTestId('balken')).toHaveTextContent('2026 | 2025');
        expect(letzteProps!.data.labels).toHaveLength(12);
        expect(letzteProps!.data.datasets[0].data).toEqual(monate.map(m => m.summe));
        expect(letzteProps!.data.datasets[1].data).toEqual(monate.map(m => m.summeVorjahr));
        expect(letzteProps!.options.animation).toBe(false);
        expect(letzteProps!.data.datasets[0].backgroundColor.every(f => f === '#e11d48')).toBe(true);
        expect(letzteProps!.data.datasets[1].backgroundColor.every(f => f === '#cbd5e1')).toBe(true);
        expect(screen.getByText('2026', { selector: 'li' })).toBeInTheDocument();
        expect(screen.getByText('2025 (Vorjahr)', { selector: 'li' })).toBeInTheDocument();
    });

    it('setzt beim Klick auf einen Balken den Monat und hebt ihn beim zweiten Klick wieder auf', () => {
        const onMonat = vi.fn();
        const { rerender } = render(<MonatsDiagramm jahr={2026} monate={monate} gewaehlterMonat={null} onMonat={onMonat} />);
        letzteProps!.options.onClick({}, [{ index: 2 }]);
        expect(onMonat).toHaveBeenLastCalledWith(3);

        rerender(<MonatsDiagramm jahr={2026} monate={monate} gewaehlterMonat={3} onMonat={onMonat} />);
        letzteProps!.options.onClick({}, [{ index: 2 }]);
        expect(onMonat).toHaveBeenLastCalledWith(null);
        letzteProps!.options.onClick({}, []);
        expect(onMonat).toHaveBeenCalledTimes(2);
    });

    it('hebt den gewählten Monat hervor: die anderen Balken werden heller', () => {
        render(<MonatsDiagramm jahr={2026} monate={monate} gewaehlterMonat={3} onMonat={vi.fn()} />);
        const farben = letzteProps!.data.datasets[0].backgroundColor;
        expect(farben[2]).toBe('#e11d48');
        expect(farben[0]).toBe('#fda4af');
    });

    it('bietet dieselbe Bedienung als echte Monats-Knöpfe mit den Zahlen im Namen', () => {
        const onMonat = vi.fn();
        const { rerender } = render(<MonatsDiagramm jahr={2026} monate={monate} gewaehlterMonat={null} onMonat={onMonat} />);
        const gruppe = screen.getByRole('group', { name: 'Monat wählen' });
        expect(gruppe.querySelectorAll('button')).toHaveLength(12);
        const maerz = screen.getByRole('button', { name: MAERZ });
        expect(maerz).toHaveAttribute('aria-pressed', 'false');
        fireEvent.click(maerz);
        expect(onMonat).toHaveBeenLastCalledWith(3);

        rerender(<MonatsDiagramm jahr={2026} monate={monate} gewaehlterMonat={3} onMonat={onMonat} />);
        const gewaehlt = screen.getByRole('button', { name: MAERZ });
        expect(gewaehlt).toHaveAttribute('aria-pressed', 'true');
        fireEvent.click(gewaehlt);
        expect(onMonat).toHaveBeenLastCalledWith(null);
    });

    it('füllt fehlende Monate mit 0 auf', () => {
        render(<MonatsDiagramm jahr={2026} monate={[{ monat: 2, summe: 50, summeVorjahr: 10 }]} gewaehlterMonat={null} onMonat={vi.fn()} />);
        expect(letzteProps!.data.datasets[0].data).toEqual([0, 50, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0]);
    });
});
