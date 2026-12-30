import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import EingangsrechnungenTab from '../../../components/EingangsrechnungenTab';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import { ToastProvider } from '../../../components/ui/toast';

/** Rechnungen, die wegen des Wareneingangs warten: Schild, Grund, Zähler, Sperre und Rückfrage vor „Bezahlt“. */
const SPERRE = 'Zurückgestellt – Ware noch klären';
const zurueckgestellt = {
    id: 1, dokumentId: 10, lieferantId: 20, lieferantName: 'Musterstahl GmbH', dokumentNummer: 'RE-4711', dokumentDatum: '2026-12-01', zahlungsziel: '2026-12-31',
    betragNetto: 100, betragBrutto: 119, bezahlt: false, genehmigt: true, darfGenehmigen: true, fehlendeAngaben: [], ueberweisungSperrgrund: SPERRE,
    zurueckgestellt: { grund: 'WARE_FEHLT', text: '2 Stk Rohr 60,3 fehlen (Lieferschein 4711).', lieferungId: 71 },
};
const frei = { ...zurueckgestellt, id: 2, dokumentNummer: 'RE-5000', ueberweisungSperrgrund: null, zurueckgestellt: null };
let rechnungen: object[];

beforeEach(() => {
    rechnungen = [zurueckgestellt, frei];
    vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify(rechnungen))));
});
afterEach(() => vi.unstubAllGlobals());

const zeige = () => render(<MemoryRouter><ToastProvider><ConfirmProvider><EingangsrechnungenTab /></ConfirmProvider></ToastProvider></MemoryRouter>);
const zeile = async (nummer: string) => (await screen.findByText(nummer)).closest('tr')!;

describe('Zurückgestellte Rechnung', () => {
    it('sagt in der Zeile, warum sie wartet, und führt zur Lieferung', async () => {
        zeige();
        const wartend = within(await zeile('RE-4711'));
        expect(wartend.getByText('Zurückgestellt')).toBeInTheDocument();
        expect(wartend.getByText('2 Stk Rohr 60,3 fehlen (Lieferschein 4711).')).toBeInTheDocument();
        expect(wartend.getByRole('link', { name: 'Lieferung ansehen (Rechnung RE-4711)' })).toHaveAttribute('href', '/bestellungen?tab=wareneingang&lieferung=71');
        expect(within(await zeile('RE-5000')).queryByText('Zurückgestellt')).not.toBeInTheDocument();
    });

    it('zählt sie über der Tabelle und erklärt, was das heißt', async () => {
        zeige();
        expect(await screen.findByText('1 Rechnung zurückgestellt')).toBeInTheDocument();
        await userEvent.click(screen.getByRole('button', { name: 'Mehr zu: Zurückgestellt' }));
        expect(await screen.findByText(/Einzeln bezahlen kannst du sie trotzdem, zum Beispiel wegen Skonto/)).toBeInTheDocument();
    });

    it('lässt sich nicht für die Sammelüberweisung ankreuzen', async () => {
        zeige();
        const haken = within(await zeile('RE-4711')).getByRole('checkbox', { name: 'RE-4711 für Überweisung auswählen' });
        expect(haken).toBeDisabled();
        expect(haken).toHaveAccessibleDescription(SPERRE);
    });

    it('fragt vor „Bezahlt“ nach: zuerst die Lieferung, daneben „Trotzdem bezahlen“, dann der gewohnte Dialog', async () => {
        zeige();
        await userEvent.click(within(await zeile('RE-4711')).getByRole('checkbox', { name: 'Offen' }));
        const frage = await screen.findByRole('dialog', { name: 'Rechnung RE-4711 ist zurückgestellt' });
        expect(frage).toHaveTextContent('2 Stk Rohr 60,3 fehlen (Lieferschein 4711).');
        // Gilt für eine offene Reklamation und für fehlende Ware
        expect(frage).toHaveTextContent('Sieh dir am besten erst die Lieferung an. Dort steht, was noch offen ist.');
        const wege = [within(frage).getByRole('link', { name: 'Lieferung ansehen' }), within(frage).getByRole('button', { name: 'Trotzdem bezahlen' })];
        expect(wege[0].compareDocumentPosition(wege[1])).toBe(Node.DOCUMENT_POSITION_FOLLOWING);
        await userEvent.click(wege[1]);
        expect(await screen.findByRole('dialog', { name: 'Wie viel hast du bezahlt?' })).toBeInTheDocument();
        expect(screen.queryByRole('dialog', { name: /zurückgestellt/ })).not.toBeInTheDocument();
        await userEvent.keyboard('{Escape}');
        await waitFor(() => expect(screen.getAllByRole('checkbox', { name: 'Offen' })[0]).toHaveFocus());
    });

    it('fragt bei einer freien Rechnung nicht extra nach', async () => {
        zeige();
        await userEvent.click(within(await zeile('RE-5000')).getByRole('checkbox', { name: 'Offen' }));
        expect(await screen.findByRole('dialog', { name: 'Wie viel hast du bezahlt?' })).toBeInTheDocument();
    });

    it('zeigt nach dem Bezahlen und bei älteren Antworten ohne das Feld nichts mehr an', async () => {
        rechnungen = [{ ...zurueckgestellt, bezahlt: true, ueberweisungSperrgrund: null }, { ...frei, zurueckgestellt: undefined }];
        zeige();
        await zeile('RE-4711');
        expect(screen.queryByText(/urückgestellt/)).not.toBeInTheDocument();
    });
});
