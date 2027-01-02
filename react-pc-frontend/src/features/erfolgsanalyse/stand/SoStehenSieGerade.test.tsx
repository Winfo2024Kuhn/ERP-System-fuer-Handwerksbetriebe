import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { SoStehenSieGerade } from './SoStehenSieGerade';
import type { ErfolgsSumme } from '../erfolgsRechnung';
import type { StandSpalten } from './standUebersicht';

const summe = (werte: Partial<ErfolgsSumme> = {}): ErfolgsSumme => ({
    netto: 20_000, einkauf: 4_000, belegausgaben: 500, kundenabzuege: 0, loehne: 3_000, festeKosten: 1_000,
    ausgaben: 8_500, bleibtUebrig: 11_500, ...werte,
});

const SPALTEN: StandSpalten = {
    monatTitel: 'November',
    jahrTitel: 'bis heute (2026)',
    monat: summe(),
    bisHeute: summe({ netto: 200_000, einkauf: 60_000, belegausgaben: 2_400, loehne: 50_000, festeKosten: 30_000, bleibtUebrig: -5_000 }),
};

const zeile = (name: RegExp) => screen.getByRole('row', { name });

describe('SoStehenSieGerade', () => {
    it('zeigt wie ein Kontoauszug, was reinkam, was abging und was übrig bleibt', () => {
        render(<SoStehenSieGerade spalten={SPALTEN} laedt={false} offene={null} bwaAbgleich={null} />);

        expect(screen.getByRole('heading', { name: 'So stehst du gerade' })).toBeInTheDocument();
        expect(screen.getByRole('columnheader', { name: 'November' })).toBeInTheDocument();
        expect(screen.getByRole('columnheader', { name: 'bis heute (2026)' })).toBeInTheDocument();
        expect(zeile(/Umsatz/)).toHaveTextContent(/gestellte Rechnungen, netto.*20\.000,00\s€.*200\.000,00\s€/);
        expect(screen.queryByText(/Reingekommen/)).toBeNull();
        expect(zeile(/Material & Einkauf/)).toHaveTextContent(/4\.000,00\s€/);
        expect(zeile(/– Kassenbons & Barausgaben/)).toHaveTextContent(/500,00\s€.*2\.400,00\s€/);
        expect(screen.getAllByRole('rowheader').map(z => z.textContent)).toEqual([
            expect.stringMatching(/^Umsatz/), '– Material & Einkauf', '– Kassenbons & Barausgaben', '– Löhne',
            expect.stringMatching(/^– Feste Kosten/), expect.stringMatching(/^= Bleibt übrig/),
        ]);
        expect(zeile(/Löhne/)).toHaveTextContent(/3\.000,00\s€/);
        expect(zeile(/Feste Kosten/)).toHaveTextContent(/Miete, Versicherung/);
        const bleibt = zeile(/Bleibt übrig/);
        expect(bleibt).toHaveTextContent(/= Bleibt übrig.*vor Steuern/);
        expect(within(bleibt).getByText(/11\.500,00\s€/)).toHaveClass('text-emerald-700');
        expect(within(bleibt).getByText(/-5\.000,00\s€/)).toHaveClass('text-red-700');
        expect(screen.queryByText(/Kommt noch rein/)).toBeNull();
        expect(screen.queryByText(/Steuerberater/)).toBeNull();
        expect(screen.queryByText(/Debitoren|Gemeinkosten|BWA|Kostenart/)).toBeNull();
    });

    it('zeigt „Skonto & Nachlässe“ gleich unter dem Umsatz, sobald eine Spalte etwas hat', () => {
        render(<SoStehenSieGerade spalten={{ ...SPALTEN, bisHeute: summe({ kundenabzuege: 400 }) }} laedt={false} offene={null} bwaAbgleich={null} />);
        expect(zeile(/– Skonto & Nachlässe/)).toHaveTextContent(/von Kunden abgezogen, netto.*0,00\s€.*400,00\s€/);
        expect(screen.getAllByRole('rowheader')[1]).toHaveTextContent('Skonto & Nachlässe');
    });

    it('zeigt ohne Lohnrecht „nicht sichtbar“ statt Lohn und Ergebnis', () => {
        render(<SoStehenSieGerade
            spalten={{ ...SPALTEN, monat: summe({ loehne: null, ausgaben: null, bleibtUebrig: null }) }}
            laedt={false} offene={null} bwaAbgleich={null} />);

        expect(zeile(/Löhne/)).toHaveTextContent('nicht sichtbar');
        expect(zeile(/Bleibt übrig/)).toHaveTextContent('nicht sichtbar');
    });

    it('nennt offene Kundenrechnungen und den Vergleich mit dem Steuerberater samt Erklärung', async () => {
        render(<SoStehenSieGerade spalten={SPALTEN} laedt={false}
            offene={{ anzahl: 4, summeBrutto: 17_850 }}
            bwaAbgleich={{ jahr: 2026, bisMonat: 11, ergebnisVorSteuern: 91_463.19 }} programmBisBwa={80_250} />);

        expect(screen.getByText(/Kommt noch rein:/).closest('p')).toHaveTextContent(/17\.850,00\s€ brutto aus 4 offenen Kundenrechnungen/);
        expect(screen.getByText(/Zum Vergleich: dein Steuerberater/).closest('p'))
            .toHaveTextContent(/^Zum Vergleich: dein Steuerberater bis November 2026: 91\.463,19\s€\. Das Programm bis November: 80\.250,00\s€\.$/);

        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Kommt noch rein' }));
        expect(await screen.findByText(/Summe aller Kundenrechnungen, die noch nicht als bezahlt markiert sind/)).toBeVisible();
        expect(screen.getByText(/Im Umsatz und in „Bleibt übrig“ oben sind sie schon enthalten/)).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Zum Vergleich: dein Steuerberater' }));
        expect(await screen.findByText(/Ist der Unterschied groß, fehlen meist feste Kosten oder Belege sind noch nicht geprüft\./)).toBeVisible();
    });

    it('sagt bei einer offenen Rechnung „Kundenrechnung“ und blendet 0 offene aus', () => {
        const { rerender } = render(<SoStehenSieGerade spalten={SPALTEN} laedt={false} offene={{ anzahl: 1, summeBrutto: 119 }} bwaAbgleich={null} />);
        expect(screen.getByText(/Kommt noch rein:/).closest('p')).toHaveTextContent(/aus 1 offenen Kundenrechnung$/);

        rerender(<SoStehenSieGerade spalten={SPALTEN} laedt={false} offene={{ anzahl: 0, summeBrutto: 0 }} bwaAbgleich={null} />);
        expect(screen.queryByText(/Kommt noch rein/)).toBeNull();
    });

    it('zeigt beim Laden Platzhalter statt Zahlen', () => {
        render(<SoStehenSieGerade spalten={SPALTEN} laedt offene={null} bwaAbgleich={null} />);

        expect(screen.getByRole('region', { name: 'So stehst du gerade' })).toHaveAttribute('aria-busy', 'true');
        expect(screen.queryByText(/€/)).toBeNull();
    });

    it('lässt den Programmwert weg, wenn er ohne Lohnrecht nicht feststeht', () => {
        render(<SoStehenSieGerade spalten={SPALTEN} laedt={false} offene={null}
            bwaAbgleich={{ jahr: 2026, bisMonat: 11, ergebnisVorSteuern: 91_463.19 }} programmBisBwa={null} />);
        expect(screen.getByText(/Zum Vergleich: dein Steuerberater/).closest('p'))
            .toHaveTextContent(/^Zum Vergleich: dein Steuerberater bis November 2026: 91\.463,19\s€\.$/);
    });
});
