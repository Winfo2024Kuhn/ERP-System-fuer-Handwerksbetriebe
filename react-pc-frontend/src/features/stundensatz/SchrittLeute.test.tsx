import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import { SchrittLeute } from './SchrittLeute';
import { testErgebnis } from './stundensatzTestdaten';
import type { LohnZeile } from './stundensatzTypen';

const zeile = (teil: Partial<LohnZeile>): LohnZeile => ({ ...testErgebnis().lohnzeilen[0], ...teil });

function zeichne(lohnzeilen: LohnZeile[]) {
    render(<MemoryRouter><SchrittLeute ergebnis={testErgebnis({ lohnzeilen })} /></MemoryRouter>);
}

describe('SchrittLeute', () => {
    it('nennt festen Monatslohn und Minijob-Grenze als Quelle, ohne Schätz-Hinweis', () => {
        zeichne([
            zeile({ mitarbeiterId: 1, name: 'Max Mustermann', quelle: 'FESTER_MONATSLOHN', bruttoIstDefault: true }),
            zeile({ mitarbeiterId: 2, name: 'Erika Musterfrau', beschaeftigungsart: 'Minijob', quelle: 'MINIJOB_GRENZE', bruttoIstDefault: true }),
        ]);
        expect(screen.getByRole('row', { name: /Max Mustermann/ })).toHaveTextContent('Fester Monatslohn');
        expect(screen.getByRole('row', { name: /Erika Musterfrau/ })).toHaveTextContent('Minijob-Grenze');
        expect(screen.queryByText(/geschätzt/i)).toBeNull();
    });

    it('nennt hochgerechnete Lohnabrechnungen mit Anzahl, ohne Schätz-Hinweis', () => {
        zeichne([
            zeile({ mitarbeiterId: 1, name: 'Max Mustermann', quelle: 'LOHNABRECHNUNG_HOCHGERECHNET', lohnabrechnungenMonate: 10, bruttoIstDefault: true }),
            zeile({ mitarbeiterId: 2, name: 'Erika Musterfrau', quelle: 'LOHNABRECHNUNG_HOCHGERECHNET', lohnabrechnungenMonate: 1, bruttoIstDefault: false }),
        ]);
        expect(screen.getByRole('row', { name: /Max Mustermann/ })).toHaveTextContent('aus 10 Lohnabrechnungen hochgerechnet');
        expect(screen.getByRole('row', { name: /Erika Musterfrau/ })).toHaveTextContent('aus 1 Lohnabrechnung hochgerechnet');
        expect(screen.queryByText(/geschätzt/i)).toBeNull();
        expect(screen.getByRole('button', { name: 'Mehr zu: Woher kommt der Lohn?' })).toBeVisible();
    });

    it('markiert geschätzte Stundenlöhne weiter', () => {
        zeichne([zeile({ quelle: 'STAMMSTUNDENLOHN', bruttoIstDefault: true })]);
        expect(screen.getAllByText(/geschätzt/i).length).toBeGreaterThan(0);
    });

    it('führt bei fehlenden produktiven Stunden zum Mitarbeiter-Editor', () => {
        render(<MemoryRouter><SchrittLeute ergebnis={testErgebnis({ datenLuecken: [
            { mitarbeiterId: 4, mitarbeiterName: 'Erika Musterfrau', problem: 'Bitte Stunden angeben.', art: 'PRODUKTIVE_STUNDEN_FEHLEN' },
        ] })} /></MemoryRouter>);
        expect(screen.getByRole('link', { name: /Beheben: Stunden pro Woche angeben/ }))
            .toHaveAttribute('href', '/mitarbeiter?mitarbeiterId=4&feld=produktive-stunden');
    });

    it('nennt den BG-Satz mit Herkunft und verlinkt zur Unfallversicherung', () => {
        render(<MemoryRouter><SchrittLeute ergebnis={testErgebnis({
            bgSatz: { prozent: 2.14, quelle: 'BESCHEID', bescheidJahr: 2025, gewerkName: null },
        })} /></MemoryRouter>);
        expect(screen.getByText(/^BG-Satz 2,14\s%/)).toHaveTextContent('aus deinem Bescheid für 2025');
        expect(screen.getByRole('link', { name: 'BG-Satz bearbeiten' })).toHaveAttribute('href', '/firma?reiter=unfallversicherung&unterreiter=gewerk');
    });

    it('zeigt ohne BG-Satz-Angabe keine Zeile', () => {
        render(<MemoryRouter><SchrittLeute ergebnis={testErgebnis({ bgSatz: null })} /></MemoryRouter>);
        expect(screen.queryByText(/BG-Satz/)).toBeNull();
    });
});
