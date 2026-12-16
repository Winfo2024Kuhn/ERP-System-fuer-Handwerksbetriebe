import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { BuchungKurz } from './BuchungKurz';
import type { Buchung } from './kalenderTypen';

const buchung = (teil: Partial<Buchung>) => ({ id: 1, typ: 'ARBEIT', projektName: 'Treppe Musterstraße', ...teil }) as Buchung;

describe('BuchungKurz im Monatsraster der Zeiterfassung', () => {
    it('zeigt Abwesenheiten mit Name und Farbe aus den Kalender-Arten, ohne Emoji', () => {
        render(<BuchungKurz buchung={buchung({ typ: 'URLAUB' })} />);
        const chip = screen.getByText('Urlaub').parentElement!;
        expect(chip).toHaveStyle({ borderLeftColor: '#0ea5e9' });
        expect(chip.textContent).not.toMatch(/[✈🩺🎓☕]/u);
    });

    it('Krankheit und Zeitausgleich in ihren Farben', () => {
        const { rerender } = render(<BuchungKurz buchung={buchung({ typ: 'KRANKHEIT' })} />);
        expect(screen.getByText('Krankheit').parentElement).toHaveStyle({ borderLeftColor: '#64748b' });
        rerender(<BuchungKurz buchung={buchung({ typ: 'ZEITAUSGLEICH' })} />);
        expect(screen.getByText('Zeitausgleich').parentElement).toHaveStyle({ borderLeftColor: '#f59e0b' });
    });

    it('Arbeit zeigt das Projekt, Pause das Wort Pause', () => {
        const { rerender } = render(<BuchungKurz buchung={buchung({})} />);
        expect(screen.getByText('Treppe Musterstraße')).toBeInTheDocument();
        rerender(<BuchungKurz buchung={buchung({ typ: 'PAUSE', projektName: undefined })} />);
        expect(screen.getByText('Pause')).toBeInTheDocument();
        rerender(<BuchungKurz buchung={buchung({ projektName: undefined })} />);
        expect(screen.getByText('Arbeit')).toBeInTheDocument();
    });

    it('Arbeit zeigt Projektnummer, Bauvorhaben und Kunde', () => {
        render(<BuchungKurz buchung={buchung({ projektAuftragsnummer: '2026/11/09600', projektKunde: 'Max Mustermann' })} />);
        const text = screen.getByText('2026/11/09600 – Treppe Musterstraße (Max Mustermann)');
        expect(text.parentElement).toHaveAttribute('title', '2026/11/09600 – Treppe Musterstraße (Max Mustermann)');
    });
});
