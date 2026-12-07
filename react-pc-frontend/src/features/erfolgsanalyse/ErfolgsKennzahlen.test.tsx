import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { ErfolgsKennzahlen } from './ErfolgsKennzahlen';
import type { ErfolgsSumme } from './erfolgsRechnung';

const admin: ErfolgsSumme = {
    brutto: 23_800, netto: 20_000, mwst: 3_800, einkauf: 6_000, loehne: 4_000, ausgaben: 10_000, gewinn: 10_000,
};

const karte = (name: string) => screen.getByRole('group', { name });

describe('ErfolgsKennzahlen', () => {
    it('zeigt alle Karten mit echtem Geld', () => {
        render(<ErfolgsKennzahlen erfolg={admin} laedt={false} />);

        expect(karte('Gewinn')).toHaveTextContent('10.000,00 €');
        expect(karte('Brutto')).toHaveTextContent('23.800,00 €');
        expect(karte('Netto')).toHaveTextContent('20.000,00 €');
        expect(karte('MwSt')).toHaveTextContent('3.800,00 €');
        expect(karte('Einkauf')).toHaveTextContent('6.000,00 €');
        expect(karte('Einkauf')).toHaveTextContent('Bezahlte Eingangsrechnungen');
        expect(karte('Löhne')).toHaveTextContent('Laut Lohnabrechnung');
        expect(karte('Ausgaben')).toHaveTextContent('Einkauf und Löhne');
        expect(karte('Löhne')).toHaveTextContent('4.000,00 €');
        expect(karte('Ausgaben')).toHaveTextContent('10.000,00 €');
        expect(screen.queryByText(/Material|Arbeit|Kosten/)).toBeNull();
        expect(screen.queryByRole('status')).toBeNull();
    });

    it('erklärt Gewinn und Löhne per Info-Knopf', async () => {
        render(<ErfolgsKennzahlen erfolg={admin} laedt={false} />);

        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: So wird der Gewinn gerechnet' }));
        expect(await screen.findByText(/werden die bezahlten Eingangsrechnungen und die gezahlten Löhne abgezogen/)).toBeVisible();
        expect(await screen.findByText(/Ihre eigenen Stunden und die Stundensätze aus der Kalkulation werden hier nicht abgezogen\. Ausgaben, die nur im Kassenbuch stehen, sind noch nicht enthalten\./)).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Woher kommen die Löhne?' }));
        expect(await screen.findByText(/nach den hinterlegten Sätzen dazugerechnet, nicht aus der Abrechnung abgelesen/)).toBeVisible();
        expect(screen.getByText(/Für Jahre mit eingetragenem BG-Bescheid zählt genau der Beitrag laut Bescheid, verteilt nach den Löhnen der Monate\. Für die anderen Jahre gilt der Satz für die Kalkulation/)).toBeVisible();
        expect(screen.getByText(/zusätzlich als Eingangsrechnung, zählen diese Beträge doppelt/)).toBeVisible();
    });

    it('zeigt ohne Lohnrecht statt Lohn, Ausgaben und Gewinn einen neutralen Hinweis', () => {
        render(<ErfolgsKennzahlen erfolg={{ ...admin, loehne: null, ausgaben: null, gewinn: null }} laedt={false} />);

        for (const name of ['Gewinn', 'Löhne', 'Ausgaben']) {
            expect(karte(name)).toHaveTextContent('Nur für Admins und Geschäftsführer sichtbar');
            expect(karte(name)).not.toHaveTextContent('€');
        }
        expect(karte('Einkauf')).toHaveTextContent('6.000,00 €');
    });

    it('zeigt beim Laden Platzhalter statt Beträgen', () => {
        render(<ErfolgsKennzahlen erfolg={admin} laedt />);

        expect(karte('Gewinn')).not.toHaveTextContent('€');
        expect(karte('Gewinn')).toHaveAttribute('aria-busy', 'true');
    });

    it('zeigt ohne Daten einen Strich', () => {
        render(<ErfolgsKennzahlen erfolg={null} laedt={false} />);

        expect(karte('Brutto')).toHaveTextContent('–');
        expect(karte('Gewinn')).toHaveTextContent('–');
    });
});
