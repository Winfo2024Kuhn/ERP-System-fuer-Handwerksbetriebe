import { render, screen, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { SatzVergleichKarte } from './SatzVergleichKarte';
import { testErgebnis, testSatz } from './stundensatzTestdaten';

const zuNiedrig = testSatz({ arbeitsgangId: 1, bezeichnung: 'Schweißen', abteilungName: 'Werkstatt', aktuellerSatz: 72, vorschlag: 83.63, differenzEuro: 11.63, differenzProzent: 16.2, zuNiedrig: true });
const ohneSatz = testSatz({ arbeitsgangId: 2, bezeichnung: 'Aufmaß', abteilungName: null, aktuellerSatz: null, satzAusJahr: null, vorschlag: 79.13, differenzEuro: null, differenzProzent: null, zuNiedrig: true });
const passt = testSatz({ arbeitsgangId: 3, bezeichnung: 'Treppenbau', abteilungName: 'Werkstatt', aktuellerSatz: 90, vorschlag: 83.63, differenzEuro: -6.37, differenzProzent: -7.1, zuNiedrig: false });

describe('SatzVergleichKarte', () => {
    it('zeigt je Arbeitsgang Satz, Vorschlag und Differenz in der Reihenfolge des Servers', () => {
        render(<SatzVergleichKarte ergebnis={testErgebnis({ satzVergleich: [zuNiedrig, ohneSatz, passt], anzahlZuNiedrig: 2 })} />);
        const zeilen = within(screen.getByRole('table')).getAllByRole('row').slice(1);
        expect(zeilen.map(z => within(z).getAllByRole('cell')[0].textContent)).toEqual(['Schweißen', 'Aufmaß', 'Treppenbau']);
        expect(zeilen[0]).toHaveTextContent(/Werkstatt.*72,00\s€.*83,63\s€.*\+11,63\s€ \/ \+16,2\s%.*zu niedrig/);
        expect(zeilen[1]).toHaveTextContent('noch keiner');
        expect(zeilen[1]).toHaveTextContent('zu niedrig');
        expect(zeilen[2]).not.toHaveTextContent('zu niedrig');
        expect(screen.getByText('2 Sätze liegen unter dem, was eine Stunde kosten muss.')).toBeVisible();
        expect(screen.getByRole('button', { name: 'Mehr zu: Deine Sätze im Vergleich' })).toBeVisible();
    });

    it('meldet ruhig, wenn alle Sätze passen', () => {
        render(<SatzVergleichKarte ergebnis={testErgebnis({ satzVergleich: [passt], anzahlZuNiedrig: 0 })} />);
        expect(screen.getByText('Alle Sätze passen.')).toBeVisible();
        expect(screen.queryByText('zu niedrig')).toBeNull();
    });

    it('erklärt eine leere Liste', () => {
        render(<SatzVergleichKarte ergebnis={testErgebnis({ satzVergleich: [], anzahlZuNiedrig: 0 })} />);
        expect(screen.getByText('Noch keine Arbeitsgänge zum Vergleichen.')).toBeVisible();
        expect(screen.queryByRole('table')).toBeNull();
    });

    it('vergleicht ohne verkaufbare Stunden nichts', () => {
        render(<SatzVergleichKarte ergebnis={testErgebnis({ verkaufspreisProStunde: 0, satzVergleich: [], anzahlZuNiedrig: 0 })} />);
        expect(screen.getByText('Sobald es einen Verkaufspreis gibt, steht hier der Vergleich mit deinen Arbeitsgängen.')).toBeVisible();
    });

    it('nennt das Jahr, wenn der Satz aus einem früheren Jahr gilt', () => {
        const alt = testSatz({ arbeitsgangId: 9, bezeichnung: 'Entgraten', aktuellerSatz: 44, satzAusJahr: 2025 });
        const aktuell = testSatz({ arbeitsgangId: 10, bezeichnung: 'Lackieren', aktuellerSatz: 50, satzAusJahr: 2026 });
        render(<SatzVergleichKarte ergebnis={testErgebnis({ jahr: 2026, satzVergleich: [alt, aktuell], anzahlZuNiedrig: 2 })} />);
        expect(screen.getByRole('row', { name: /Entgraten/ })).toHaveTextContent(/44,00\s€aus 2025/);
        expect(screen.getByRole('row', { name: /Lackieren/ })).not.toHaveTextContent('aus 20');
        expect(screen.queryByText('noch keiner')).toBeNull();
    });
});
