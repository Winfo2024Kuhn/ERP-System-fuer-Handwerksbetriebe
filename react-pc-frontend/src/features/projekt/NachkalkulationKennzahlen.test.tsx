import { describe, expect, it } from 'vitest';
import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { NachkalkulationKennzahlen } from './NachkalkulationKennzahlen';

const kachel = (titel: string) => screen.getByText(titel).parentElement!;

describe('NachkalkulationKennzahlen', () => {
    it('zeigt die Beträge vom Server unverändert, positives Ergebnis grün', () => {
        // Absichtlich nicht aufgehende Zahlen: Die Oberfläche darf nichts nachrechnen.
        render(<NachkalkulationKennzahlen stand={{ daten: { netto: 10_000, arbeitskosten: 1_000, material: 2_000, kundenabzuege: 0, ergebnis: 4_000 }, laedt: false }} />);
        expect(kachel('Arbeitskosten')).toHaveTextContent(/1\.000,00\s€/);
        expect(kachel('Material')).toHaveTextContent(/2\.000,00\s€/);
        expect(screen.getByText(/4\.000,00\s€/)).toHaveClass('text-green-600');
        expect(screen.queryByText('Gewinn')).toBeNull();
    });

    it('zeigt „Skonto & Nachlässe“ nur, wenn Kunden etwas abgezogen haben', () => {
        const daten = { netto: 10_000, arbeitskosten: 1_000, material: 2_000, kundenabzuege: 200, ergebnis: 6_800 };
        const { rerender } = render(<NachkalkulationKennzahlen stand={{ daten, laedt: false }} />);
        expect(kachel('Skonto & Nachlässe')).toHaveTextContent(/200,00\s€/);
        // Der Server hat den Abzug schon verrechnet.
        expect(kachel('Ergebnis').parentElement).toHaveTextContent(/6\.800,00\s€/);
        rerender(<NachkalkulationKennzahlen stand={{ daten: { ...daten, kundenabzuege: 0 }, laedt: false }} />);
        expect(screen.queryByText('Skonto & Nachlässe')).toBeNull();
    });

    it('zeigt beim ersten Laden Platzhalter statt 0 €', () => {
        render(<NachkalkulationKennzahlen stand={{ daten: null, laedt: true }} />);
        for (const titel of ['Arbeitskosten', 'Material', 'Ergebnis']) {
            expect(kachel(titel)).toHaveTextContent(/wird geladen/);
            expect(kachel(titel)).not.toHaveTextContent('€');
        }
    });

    it('zeigt nach einem Fehler „–“ statt falscher Zahlen', () => {
        render(<NachkalkulationKennzahlen stand={{ daten: null, laedt: false }} />);
        for (const titel of ['Arbeitskosten', 'Material', 'Ergebnis']) {
            expect(kachel(titel)).toHaveTextContent('–');
            expect(kachel(titel)).not.toHaveTextContent('€');
        }
    });

    it('sagt ohne Recht auf Rechnungen bei Material und Ergebnis „nicht sichtbar“', () => {
        render(<NachkalkulationKennzahlen stand={{ daten: { netto: 1_000, arbeitskosten: 300, material: null, kundenabzuege: 0, ergebnis: null }, laedt: false }} />);
        expect(kachel('Arbeitskosten')).toHaveTextContent(/300,00\s€/);
        expect(kachel('Material')).toHaveTextContent('nicht sichtbar');
        expect(kachel('Ergebnis')).toHaveTextContent('nicht sichtbar');
    });

    it('erklärt das Ergebnis per Info-Knopf', async () => {
        render(<NachkalkulationKennzahlen stand={{ daten: { netto: 1, arbeitskosten: 0, material: 0, kundenabzuege: 0, ergebnis: 1 }, laedt: false }} />);
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Ergebnis' }));
        const info = await screen.findByRole('dialog', { name: 'Ergebnis' });
        expect(info).toHaveTextContent('Bestellte Ware zählt erst mit der Rechnung.');
        expect(info).toHaveTextContent('Hat der Kunde Skonto oder einen Nachlass abgezogen, geht das ebenfalls ab.');
        expect(info).toHaveTextContent('Steuern sind nicht abgezogen.');
    });
});
