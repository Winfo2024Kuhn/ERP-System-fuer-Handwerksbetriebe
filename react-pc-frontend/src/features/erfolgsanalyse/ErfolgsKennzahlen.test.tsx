import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ErfolgsKennzahlen } from './ErfolgsKennzahlen';
import type { ErfolgsSumme } from './erfolgsRechnung';

const admin: ErfolgsSumme = {
    netto: 20_000, einkauf: 6_000, loehne: 4_000, festeKosten: 1_000, ausgaben: 11_000, bleibtUebrig: 9_000,
};

const karte = (name: string) => screen.getByRole('group', { name });

describe('ErfolgsKennzahlen', () => {
    it('zeigt alle Karten mit echtem Geld', () => {
        render(<ErfolgsKennzahlen erfolg={admin} laedt={false} />);

        expect(karte('Bleibt übrig')).toHaveTextContent(/9\.000,00\s€.*Umsatz minus Ausgaben, vor Steuern/);
        expect(screen.queryByText(/Gewinn|Überschuss/)).toBeNull();
        expect(karte('Umsatz (netto)')).toHaveTextContent('20.000,00 €');
        expect(karte('Umsatz (netto)')).toHaveTextContent('Gestellte Kundenrechnungen');
        expect(screen.queryByRole('group', { name: 'Brutto' })).toBeNull();
        expect(screen.queryByRole('group', { name: 'MwSt' })).toBeNull();
        expect(karte('Einkauf')).toHaveTextContent('6.000,00 €');
        expect(karte('Einkauf')).toHaveTextContent('Bezahlte Eingangsrechnungen');
        expect(karte('Löhne')).toHaveTextContent('Laut Lohnabrechnung');
        expect(karte('Ausgaben')).toHaveTextContent('Einkauf, Löhne und feste Kosten');
        expect(karte('Feste Kosten')).toHaveTextContent(/1\.000,00\s€.*Miete, Versicherung & Co\./);
        expect(karte('Löhne')).toHaveTextContent('4.000,00 €');
        expect(karte('Ausgaben')).toHaveTextContent('11.000,00 €');
        expect(screen.queryByText(/Material|Arbeit|Gemeinkosten/)).toBeNull();
        expect(screen.queryByRole('status')).toBeNull();
    });

    it('erklärt „Bleibt übrig“ und Löhne per Info-Knopf', async () => {
        render(<ErfolgsKennzahlen erfolg={admin} laedt={false} />);

        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: So wird „Bleibt übrig“ gerechnet' }));
        expect(await screen.findByText(/Vom Umsatz \(netto\) aller gebuchten oder verschickten Kundenrechnungen, auch der noch nicht bezahlten, werden die bezahlten Eingangsrechnungen, die gezahlten Löhne und die festen Kosten abgezogen/)).toBeVisible();
        expect(await screen.findByText(/Deine eigenen Stunden und die Stundensätze aus der Kalkulation werden hier nicht abgezogen\. Ausgaben, die nur im Kassenbuch stehen, sind noch nicht enthalten\. Steuern sind noch nicht abgezogen\. Die Auswertung deines Steuerberaters ersetzt die Zahl nicht\./)).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Woher kommen die Löhne?' }));
        expect(await screen.findByText(/nach den hinterlegten Sätzen dazugerechnet, nicht aus der Abrechnung abgelesen/)).toBeVisible();
        expect(screen.getByText(/Für Jahre mit eingetragenem BG-Bescheid zählt genau der Beitrag laut Bescheid, verteilt nach den Löhnen der Monate\. Für die anderen Jahre gilt der Satz für die Kalkulation/)).toBeVisible();
        expect(screen.getByText(/Erfasst du Bescheide der Berufsgenossenschaft oder der Krankenkasse zusätzlich als Eingangsrechnung, zählen diese Beträge doppelt/)).toBeVisible();
    });

    it('zeigt ohne Lohnrecht statt Lohn, Ausgaben und „Bleibt übrig“ einen neutralen Hinweis', () => {
        render(<ErfolgsKennzahlen erfolg={{ ...admin, loehne: null, ausgaben: null, bleibtUebrig: null }} laedt={false} />);

        for (const name of ['Bleibt übrig', 'Löhne', 'Ausgaben']) {
            expect(karte(name)).toHaveTextContent('Nur mit Recht auf Löhne sichtbar');
            expect(karte(name)).not.toHaveTextContent('€');
        }
        expect(karte('Einkauf')).toHaveTextContent('6.000,00 €');
    });

    it('zeigt beim Laden Platzhalter statt Beträgen', () => {
        render(<ErfolgsKennzahlen erfolg={admin} laedt />);

        expect(karte('Bleibt übrig')).not.toHaveTextContent('€');
        expect(karte('Bleibt übrig')).toHaveAttribute('aria-busy', 'true');
    });

    it('zeigt ohne Daten einen Strich', () => {
        render(<ErfolgsKennzahlen erfolg={null} laedt={false} />);

        expect(karte('Umsatz (netto)')).toHaveTextContent('–');
        expect(karte('Bleibt übrig')).toHaveTextContent('–');
    });

    it('öffnet über die Kachel „Feste Kosten“ den Dialog und erklärt sie', async () => {
        const onFesteKosten = vi.fn();
        render(<ErfolgsKennzahlen erfolg={admin} laedt={false} onFesteKosten={onFesteKosten} />);

        // Der sichtbare Betrag ist der Name des Knopfs, was er tut, steht in der Beschreibung.
        const knopf = within(karte('Feste Kosten')).getByRole('button', { description: 'Feste Kosten eintragen' });
        expect(knopf).toHaveAccessibleName(/€/);
        expect(knopf).not.toHaveAccessibleName(/eintragen/);
        await userEvent.click(knopf);
        expect(onFesteKosten).toHaveBeenCalledTimes(1);

        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Feste Kosten' }));
        expect(await screen.findByText(/Jährliche Beträge verteilt das Programm gleichmäßig auf 12 Monate, vierteljährliche auf 3 Monate\./)).toBeVisible();
        expect(screen.getByText(/Bereits eingetragene Rechnungen ändern sich nicht\./)).toBeVisible();
    });

    it('warnt unter den Kacheln und an der „Bleibt übrig“-Kachel, solange keine festen Kosten eingetragen sind', async () => {
        const onFesteKosten = vi.fn();
        const { rerender } = render(<ErfolgsKennzahlen erfolg={admin} laedt={false} onFesteKosten={onFesteKosten} festeKostenFehlen />);

        const hinweis = screen.getByRole('status');
        expect(hinweis).toHaveTextContent('Feste Kosten fehlen noch. „Bleibt übrig“ ist dadurch zu hoch.');
        expect(karte('Bleibt übrig')).toHaveAccessibleDescription('Feste Kosten fehlen noch. „Bleibt übrig“ ist dadurch zu hoch.');
        await userEvent.click(within(hinweis).getByRole('button', { name: 'Jetzt eintragen' }));
        expect(onFesteKosten).toHaveBeenCalledTimes(1);

        rerender(<ErfolgsKennzahlen erfolg={admin} laedt={false} onFesteKosten={onFesteKosten} festeKostenFehlen={false} />);
        expect(screen.queryByRole('status')).toBeNull();
        expect(karte('Bleibt übrig')).not.toHaveAccessibleDescription();
    });

    it('zeigt ohne Finanzen-Recht bei den festen Kosten einen Hinweis', () => {
        render(<ErfolgsKennzahlen erfolg={{ ...admin, festeKosten: null }} laedt={false} />);

        expect(karte('Feste Kosten')).toHaveTextContent('Nicht sichtbar');
    });
});
