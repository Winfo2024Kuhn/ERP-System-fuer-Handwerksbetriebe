import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';
import { ErfolgsKennzahlen } from './ErfolgsKennzahlen';
import type { ErfolgsSumme } from './erfolgsRechnung';

const admin: ErfolgsSumme = {
    netto: 20_000, einkauf: 6_000, belegausgaben: 500, kundenabzuege: 0, loehne: 4_000, festeKosten: 1_000, ausgaben: 11_500, bleibtUebrig: 8_500,
};

const karte = (name: string) => screen.getByRole('group', { name });

describe('ErfolgsKennzahlen', () => {
    it('zeigt alle Karten mit echtem Geld', () => {
        render(<ErfolgsKennzahlen erfolg={admin} laedt={false} />);

        expect(karte('Bleibt übrig')).toHaveTextContent(/8\.500,00\s€.*Umsatz minus Ausgaben, vor Steuern/);
        expect(screen.queryByText(/Gewinn|Überschuss/)).toBeNull();
        expect(karte('Umsatz (netto)')).toHaveTextContent('20.000,00 €');
        expect(karte('Umsatz (netto)')).toHaveTextContent('Gestellte Kundenrechnungen');
        expect(screen.queryByRole('group', { name: 'Brutto' })).toBeNull();
        expect(screen.queryByRole('group', { name: 'MwSt' })).toBeNull();
        expect(karte('Einkauf')).toHaveTextContent('6.000,00 €');
        expect(karte('Einkauf')).toHaveTextContent('Bezahlte Eingangsrechnungen');
        expect(karte('Kassenbons & Barausgaben')).toHaveTextContent(/500,00\s€.*Geprüft, ohne Lieferantenrechnung/);
        expect(screen.getAllByRole('group').map(k => k.getAttribute('aria-label'))).toEqual([
            'Bleibt übrig', 'Umsatz (netto)', 'Ausgaben', 'Einkauf', 'Kassenbons & Barausgaben', 'Löhne', 'Feste Kosten',
        ]);
        expect(karte('Löhne')).toHaveTextContent('Laut Lohnabrechnung');
        expect(karte('Ausgaben')).toHaveTextContent('Einkauf, Kassenbons, Löhne und feste Kosten');
        expect(karte('Feste Kosten')).toHaveTextContent(/1\.000,00\s€.*Miete, Versicherung & Co\./);
        expect(karte('Löhne')).toHaveTextContent('4.000,00 €');
        expect(karte('Ausgaben')).toHaveTextContent('11.500,00 €');
        expect(screen.queryByText(/Material|Arbeit|Gemeinkosten/)).toBeNull();
        expect(screen.queryByRole('status')).toBeNull();
    });

    it('zeigt „Skonto & Nachlässe“ nur, wenn Kunden etwas abgezogen haben, und erklärt es', async () => {
        const { rerender } = render(<ErfolgsKennzahlen erfolg={admin} laedt={false} />);
        expect(screen.queryByRole('group', { name: 'Skonto & Nachlässe' })).toBeNull();

        rerender(<ErfolgsKennzahlen erfolg={{ ...admin, kundenabzuege: 400, bleibtUebrig: 8_100 }} laedt={false} />);
        expect(karte('Skonto & Nachlässe')).toHaveTextContent(/400,00\s€.*Von Kunden abgezogen/);
        expect(karte('Bleibt übrig')).toHaveTextContent('Umsatz minus Abzüge und Ausgaben, vor Steuern');
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Skonto & Nachlässe' }));
        const info = await screen.findByRole('dialog', { name: 'Skonto & Nachlässe' });
        expect(info).toHaveTextContent('Hier steht netto, was Kunden bei der Zahlung abgezogen haben: Skonto und Beträge, die du erlassen hast.');
        expect(info).toHaveTextContent('Der Umsatz bleibt so hoch wie berechnet, der Abzug mindert „Bleibt übrig“ in dem Monat, in dem der Kunde gezahlt hat.');
    });

    it('erklärt „Bleibt übrig“ und Löhne per Info-Knopf', async () => {
        render(<ErfolgsKennzahlen erfolg={admin} laedt={false} />);

        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: So wird „Bleibt übrig“ gerechnet' }));
        expect(await screen.findByText(/Vom Umsatz \(netto\) aller gebuchten oder verschickten Kundenrechnungen, auch der noch nicht bezahlten, werden die bezahlten Eingangsrechnungen, die geprüften Kassenbons und Barausgaben ohne Lieferantenrechnung, die gezahlten Löhne und die festen Kosten abgezogen/)).toBeVisible();
        expect(await screen.findByText(/Deine eigenen Stunden und die Stundensätze aus der Kalkulation werden hier nicht abgezogen\. Noch nicht geprüfte Belege fehlen\. Steuern sind noch nicht abgezogen\. Die Auswertung deines Steuerberaters ersetzt die Zahl nicht\./)).toBeVisible();
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Woher kommen die Löhne?' }));
        expect(await screen.findByText(/nach den hinterlegten Sätzen dazugerechnet, nicht aus der Abrechnung abgelesen/)).toBeVisible();
        expect(screen.getByText(/Für Jahre mit eingetragenem BG-Bescheid zählt genau der Beitrag laut Bescheid, verteilt nach den Löhnen der Monate\. Für die anderen Jahre gilt der Satz für die Kalkulation/)).toBeVisible();
        expect(screen.getByText(/Erfasst du Bescheide der Berufsgenossenschaft oder der Krankenkasse zusätzlich als Eingangsrechnung, zählen diese Beträge doppelt/)).toBeVisible();
    });

    it('erklärt Kassenbons und Barausgaben per Info-Knopf an der Kachel', async () => {
        render(<ErfolgsKennzahlen erfolg={admin} laedt={false} />);

        await userEvent.click(within(karte('Kassenbons & Barausgaben')).getByRole('button', { name: 'Mehr zu: Kassenbons & Barausgaben' }));
        const info = await screen.findByRole('dialog', { name: 'Kassenbons & Barausgaben' });
        expect(info).toHaveTextContent('Hier zählen geprüfte Kassenbons und Barausgaben, zu denen es keine Lieferantenrechnung im Programm gibt, z. B. Tanken oder Baumarkt. Jeder Beleg zählt mit seinem Nettobetrag im Monat des Belegdatums, bei gemischten Bons nur der Anteil für die Firma. Als Kleinunternehmer zählt der Betrag mit Umsatzsteuer.');
        expect(info).toHaveTextContent('Diese Ausgaben senken „Bleibt übrig“. Belege, die noch nicht geprüft oder noch nicht bezahlt sind, fehlen hier. Steht die Rechnung schon beim Lieferanten, zählt sie unter „Einkauf“, sobald sie bezahlt ist. Löhne, Privatentnahmen und Geld zwischen Kasse und Bank zählen hier nicht. Doppelt zählt eine Ausgabe, wenn am Bon der Lieferant fehlt oder die Rechnung später mit anderer Nummer kommt, und wenn du sie zusätzlich als feste Kosten einträgst.');
    });

    it('zeigt ohne Lohnrecht statt Lohn, Ausgaben und „Bleibt übrig“ einen neutralen Hinweis', () => {
        render(<ErfolgsKennzahlen erfolg={{ ...admin, loehne: null, ausgaben: null, bleibtUebrig: null }} laedt={false} />);

        for (const name of ['Bleibt übrig', 'Löhne', 'Ausgaben']) {
            expect(karte(name)).toHaveTextContent('Nur mit Recht auf Löhne sichtbar');
            expect(karte(name)).not.toHaveTextContent('€');
        }
        expect(karte('Kassenbons & Barausgaben')).toHaveTextContent('500,00 €');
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
        expect(screen.getByText(/Trag nichts ein, wofür schon eine Rechnung oder ein Kassenbon im Programm ist, sonst zählt es doppelt\./)).toBeVisible();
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
