import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { ToastProvider } from '../../components/ui/toast';
import { antwort, aufrufe, stubbeFetch } from '../telefon/telefonTestdaten';
import { ErfolgsUebersicht } from './ErfolgsUebersicht';
import type { BwaAbgleich, MonatsumsatzDto } from './erfolgsanalyseTypen';

const monat = (m: number, teil: Partial<MonatsumsatzDto> = {}): MonatsumsatzDto => ({
    monat: m, letztesJahr: 0, diesesJahr: 10_000, lieferantenkosten: 2_000, lieferantenkostenVorjahr: 0,
    belegausgaben: 0, belegausgabenVorjahr: 0, kundenabzuege: 0, kundenabzuegeVorjahr: 0, lohnkosten: 3_000, lohnkostenVorjahr: 0,
    festeKosten: 0, festeKostenVorjahr: 0, ...teil,
});

function stubbe(gesamt: number) {
    return stubbeFetch(async (url, init) => {
        const methode = init?.method ?? 'GET';
        if (url.pathname === '/api/feste-kosten' && methode === 'GET') return antwort({ eintraege: [], gesamt });
        if (url.pathname === '/api/feste-kosten/summe') return antwort({ jeMonatAktuell: 0 });
        if (url.pathname === '/api/feste-kosten/vorschlaege') return antwort({ quelle: null, vorschlaege: [] });
        return undefined;
    });
}

function zeichne(monate: MonatsumsatzDto[], onNeuLaden = vi.fn(), bwaAbgleich: BwaAbgleich | null = null) {
    render(
        <ToastProvider><ConfirmProvider>
            <ErfolgsUebersicht monate={monate} jahr={2025} monat={null} laedt={false} offene={null} bwaAbgleich={bwaAbgleich} onNeuLaden={onNeuLaden} />
        </ConfirmProvider></ToastProvider>,
    );
    return onNeuLaden;
}

afterEach(() => vi.unstubAllGlobals());

describe('ErfolgsUebersicht', () => {
    it('vergleicht den Steuerberater mit dem Programm über dieselben Monate', () => {
        stubbe(2);
        zeichne([monat(1, { festeKosten: 1_000 }), monat(2, { festeKosten: 1_000 }), monat(3, { festeKosten: 1_000 })], vi.fn(),
            { jahr: 2025, bisMonat: 2, ergebnisVorSteuern: 7_500 });

        // Januar + Februar: 2 × (10.000 − 2.000 − 3.000 − 1.000) = 8.000; März zählt nicht.
        expect(screen.getByText(/Zum Vergleich: dein Steuerberater/).closest('p'))
            .toHaveTextContent(/bis Februar 2025: 7\.500,00\s€\. Das Programm bis Februar: 8\.000,00\s€\./);
    });

    it('zieht feste Kosten von „Bleibt übrig“ ab und zeigt die Übersicht „So stehst du gerade“', async () => {
        stubbe(2);
        zeichne([monat(1, { festeKosten: 1_000 }), monat(2, { festeKosten: 1_000 })]);

        // 2 × (10.000 − 2.000 − 3.000 − 1.000) = 8.000
        expect(screen.getByRole('group', { name: 'Bleibt übrig' })).toHaveTextContent(/8\.000,00\s€/);
        expect(screen.getByRole('group', { name: 'Feste Kosten' })).toHaveTextContent(/2\.000,00\s€/);
        expect(screen.getByRole('region', { name: 'So stehst du gerade' })).toBeInTheDocument();
        await waitFor(() => expect(screen.queryByText(/Feste Kosten fehlen noch/)).toBeNull());
    });

    it('warnt, solange keine festen Kosten eingetragen sind, und öffnet den Dialog', async () => {
        const fetchMock = stubbe(0);
        zeichne([monat(1)]);

        const hinweis = await screen.findByText('Feste Kosten fehlen noch. „Bleibt übrig“ ist dadurch zu hoch.');
        await userEvent.click(within(hinweis.closest('[role="status"]') as HTMLElement).getByRole('button', { name: 'Jetzt eintragen' }));

        expect(await screen.findByRole('dialog', { name: 'Was zahlst du regelmäßig ohne Rechnung?' })).toBeVisible();
        expect(aufrufe(fetchMock, '/api/feste-kosten/vorschlaege')).toHaveLength(1);
    });

    it('lädt keine festen Kosten und bietet nichts an, wenn sie nicht sichtbar sind', () => {
        const fetchMock = stubbe(0);
        zeichne([monat(1, { festeKosten: null, festeKostenVorjahr: null })]);

        expect(screen.queryByRole('button', { description: 'Feste Kosten eintragen' })).toBeNull();
        expect(screen.queryByText(/Feste Kosten fehlen noch/)).toBeNull();
        expect(aufrufe(fetchMock, '/api/feste-kosten')).toHaveLength(0);
    });
});
