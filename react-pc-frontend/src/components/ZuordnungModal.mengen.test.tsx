import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { DokumentPosition } from './zuordnung/positionen';
import { ConfirmProvider } from './ui/confirm-dialog';
import { ZuordnungModal } from './ZuordnungModal';

/** Eine Rechnungsposition nach Menge auf mehrere Ziele verteilen. Nur Dummy-Daten (DSGVO). */

vi.mock('./ui/PdfCanvasViewer', () => ({ PdfCanvasViewer: () => <div /> }));
vi.mock('./ui/toast', () => ({ useToast: () => ({ error: vi.fn(), success: vi.fn(), info: vi.fn() }) }));
vi.mock('./ProjektSearchModal', () => ({ ProjektSearchModal: () => null }));
vi.mock('./KostenstelleSelectModal', () => ({ KostenstelleSelectModal: () => null }));

const position = (id: number, extra: Partial<DokumentPosition> = {}): DokumentPosition => ({
    id, positionNr: id, positionsArt: 'WARE', externeArtikelnummer: null, bezeichnung: id === 1 ? 'Flachstahl 50x5' : 'Montagepauschale', menge: 10,
    mengeneinheit: 'm', einzelpreis: 5, preiseinheit: null, gesamtpreisNetto: 50, projektId: null, projektName: null, kostenstelleId: null, kostenstelleName: null, ...extra,
});
const OHNE_MENGE = position(2, { menge: null, mengeneinheit: null, projektId: 10, projektName: 'Halle Mustermann' });
const ZIELE = [
    { projektId: 10, projektName: 'Halle Mustermann', prozentanteil: 50, betrag: 50, beschreibung: '' },
    { projektId: 20, projektName: 'Carport Musterfrau', prozentanteil: 50, betrag: 50, beschreibung: '' },
];

const mockFetch = vi.fn();
const antwort = (body: unknown) => Promise.resolve({ ok: true, status: 200, json: () => Promise.resolve(body) });

async function oeffne(positionen: DokumentPosition[], zuordnungen: unknown[] = ZIELE) {
    mockFetch.mockImplementation((url: string) => {
        if (url.endsWith('/vorschau')) return antwort({ ziele: [], nichtZugeordnet: 0, warenwert: 100, nebenkosten: 0, abweichung: 0, speicherbar: true, hinweis: null });
        if (url.endsWith('/zuordnen')) return antwort({ success: true });
        if (url.includes('/positionen/')) {
            return antwort({
                geschaeftsdokumentId: 1, dokumentTyp: 'RECHNUNG', auslesbar: true, betragNetto: 100, betragBrutto: 119, summePositionen: 100,
                abweichung: 0, abweichungAuffaellig: false, nachPositionenAufgeteilt: true, positionen,
            });
        }
        if (url.includes('/geschaeftsdaten/')) return antwort({ id: 1, dokumentNummer: 'RE-1', dokumentDatum: '2026-09-01', betragNetto: 100, betragBrutto: 119 });
        if (url.includes('zuordnungen/')) return antwort(zuordnungen);
        return antwort({});
    });
    vi.stubGlobal('fetch', mockFetch);
    render(<ConfirmProvider><ZuordnungModal geschaeftsdokumentId={1} onClose={vi.fn()} onSuccess={vi.fn()} /></ConfirmProvider>);
    return within(await screen.findByRole('list', { name: 'Positionen der Rechnung' })).getAllByRole('listitem');
}

const letzteAnfrage = (ende: string) => {
    const aufruf = mockFetch.mock.calls.filter(([url]) => String(url).endsWith(ende)).at(-1);
    return aufruf && JSON.parse(aufruf[1].body as string);
};

async function waehle(feld: HTMLElement, option: string) {
    fireEvent.click(feld);
    fireEvent.click(await screen.findByRole('option', { name: option }));
}

describe('Position auf mehrere aufteilen', () => {
    beforeEach(() => vi.clearAllMocks());

    it('verteilt nach Menge, sperrt bis die Summe stimmt und speichert die Aufteilung', async () => {
        const [erste] = await oeffne([position(1), OHNE_MENGE]);
        fireEvent.click(within(erste).getByRole('button', { name: 'Position 1 auf mehrere aufteilen' }));

        const dialog = await screen.findByRole('dialog', { name: 'Auf mehrere aufteilen' });
        const uebernehmen = within(dialog).getByRole('button', { name: 'Übernehmen' });
        expect(uebernehmen).toBeDisabled();
        await waehle(within(dialog).getByRole('combobox', { name: 'Ziel 1' }), 'Halle Mustermann');
        await waehle(within(dialog).getByRole('combobox', { name: 'Ziel 2' }), 'Carport Musterfrau');
        fireEvent.change(within(dialog).getByRole('textbox', { name: 'Menge für Ziel 1' }), { target: { value: '6,5' } });
        expect(within(dialog).getByText('noch 3,5 m offen')).toBeInTheDocument();
        fireEvent.change(within(dialog).getByRole('textbox', { name: 'Menge für Ziel 2' }), { target: { value: '3' } });
        expect(within(dialog).getByText('Die Teilmengen müssen zusammen 10 m ergeben: noch 0,5 m offen.')).toBeInTheDocument();
        expect(uebernehmen).toBeDisabled();
        fireEvent.change(within(dialog).getByRole('textbox', { name: 'Menge für Ziel 2' }), { target: { value: '3,5' } });
        fireEvent.click(uebernehmen);

        const zeile = screen.getByRole('listitem', { name: 'Position 1: Flachstahl 50x5' });
        expect(zeile).toHaveTextContent('6,5 m');
        expect(zeile).toHaveTextContent('Halle Mustermann');
        expect(screen.getByText('Alle 2 zugeordnet')).toBeInTheDocument();
        await waitFor(() => expect(screen.getByRole('button', { name: /Speichern/ })).toBeEnabled());
        const erwartet = [{ positionId: 1, aufteilung: [{ projektId: 10, menge: 6.5 }, { projektId: 20, menge: 3.5 }] }, { positionId: 2, projektId: 10 }];
        expect(letzteAnfrage('/vorschau').positionen).toEqual(erwartet);
        fireEvent.click(screen.getByRole('button', { name: /Speichern/ }));
        await waitFor(() => expect(letzteAnfrage('/zuordnen')?.positionen).toEqual(erwartet));
    });

    it('fragt beim Schließen nur nach, wenn schon etwas eingetragen ist', async () => {
        const [erste] = await oeffne([position(1), OHNE_MENGE]);
        const oeffner = within(erste).getByRole('button', { name: 'Position 1 auf mehrere aufteilen' });
        fireEvent.click(oeffner);
        fireEvent.click(within(await screen.findByRole('dialog', { name: 'Auf mehrere aufteilen' })).getByRole('button', { name: 'Abbrechen' }));
        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Auf mehrere aufteilen' })).toBeNull());
        expect(screen.queryByRole('dialog', { name: 'Änderungen verwerfen?' })).toBeNull();

        fireEvent.click(oeffner);
        const dialog = await screen.findByRole('dialog', { name: 'Auf mehrere aufteilen' });
        fireEvent.change(within(dialog).getByRole('textbox', { name: 'Menge für Ziel 1' }), { target: { value: '6,5' } });
        fireEvent.keyDown(dialog, { key: 'Escape' });
        const frage = await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' });
        expect(dialog).toBeInTheDocument();
        fireEvent.click(within(frage).getByRole('button', { name: 'Verwerfen' }));
        await waitFor(() => expect(screen.queryByRole('dialog', { name: 'Auf mehrere aufteilen' })).toBeNull());
    });

    it('teilt auch eine Gutschrift mit negativer Menge, gezeigt und gespeichert ohne Minus', async () => {
        const [erste] = await oeffne([position(1, { menge: -10, gesamtpreisNetto: -50 }), OHNE_MENGE]);
        fireEvent.click(within(erste).getByRole('button', { name: 'Position 1 auf mehrere aufteilen' }));
        const dialog = await screen.findByRole('dialog', { name: 'Auf mehrere aufteilen' });
        expect(dialog).toHaveTextContent('Flachstahl 50x5 · 10 m');
        await waehle(within(dialog).getByRole('combobox', { name: 'Ziel 1' }), 'Halle Mustermann');
        await waehle(within(dialog).getByRole('combobox', { name: 'Ziel 2' }), 'Carport Musterfrau');
        for (const [ziel, menge] of [['1', '6'], ['2', '4']]) fireEvent.change(within(dialog).getByRole('textbox', { name: `Menge für Ziel ${ziel}` }), { target: { value: menge } });
        fireEvent.click(within(dialog).getByRole('button', { name: 'Übernehmen' }));
        await waitFor(() => expect(letzteAnfrage('/vorschau').positionen[0]).toEqual({ positionId: 1, aufteilung: [{ projektId: 10, menge: 6 }, { projektId: 20, menge: 4 }] }));
    });

    it('behält beim Entfernen eines Ziels die Felder der übrigen Zeilen', async () => {
        const [erste] = await oeffne([position(1), OHNE_MENGE], [...ZIELE, { projektId: 30, projektName: 'Garage Musterweg', prozentanteil: 0, betrag: 0, beschreibung: '' }]);
        fireEvent.click(within(erste).getByRole('button', { name: 'Position 1 auf mehrere aufteilen' }));
        const dialog = await screen.findByRole('dialog', { name: 'Auf mehrere aufteilen' });
        fireEvent.click(within(dialog).getByRole('button', { name: 'Ziel hinzufügen' }));
        const drittes = within(dialog).getByRole('textbox', { name: 'Menge für Ziel 3' });
        fireEvent.change(drittes, { target: { value: '7' } });
        fireEvent.click(within(dialog).getByRole('button', { name: 'Ziel 1 entfernen' }));
        expect(within(dialog).getByRole('textbox', { name: 'Menge für Ziel 2' })).toBe(drittes);
        expect(drittes).toHaveValue('7');
    });

    it('sperrt den Knopf bei Positionen ohne Menge und nennt den Grund', async () => {
        const [, zweite] = await oeffne([position(1), OHNE_MENGE]);
        const knopf = within(zweite).getByRole('button', { name: 'Position 2 auf mehrere aufteilen' });
        expect(knopf).toBeDisabled();
        expect(knopf).toHaveAccessibleDescription('Ohne Menge lässt sich die Position nicht aufteilen.');
    });

    it('lädt eine gespeicherte Aufteilung samt fehlender Ziele und lässt sie wieder aufheben', async () => {
        const teil = (projektId: number, projektName: string, menge: number) => ({
            projektId, projektName, projektAuftragsnummer: null, projektKunde: null, kostenstelleId: null, kostenstelleName: null, menge,
        });
        const [erste] = await oeffne([position(1, { aufteilung: [teil(10, 'Halle Mustermann', 6), teil(30, 'Garage Musterweg', 4)] })], [ZIELE[0]]);
        expect(erste).toHaveTextContent('4 m');
        expect(screen.getByRole('group', { name: 'Ziel Garage Musterweg' })).toHaveTextContent('1 Position');
        expect(screen.getByText('Alle 1 zugeordnet')).toBeInTheDocument();

        fireEvent.click(within(erste).getByRole('button', { name: 'Aufteilung von Position 1 bearbeiten' }));
        const dialog = await screen.findByRole('dialog', { name: 'Auf mehrere aufteilen' });
        expect(within(dialog).getByRole('textbox', { name: 'Menge für Ziel 1' })).toHaveValue('6');
        fireEvent.click(within(dialog).getByRole('button', { name: 'Aufteilung entfernen' }));
        expect(screen.getByText('Noch 1 Position nicht zugeordnet')).toBeInTheDocument();
        expect(within(erste).getByRole('combobox', { name: 'Ziel für Position 1' })).toBeInTheDocument();
    });

    it('öffnet eine Position wieder, wenn eines ihrer Ziele wegfällt', async () => {
        const teil = (projektId: number, menge: number) => ({
            projektId, projektName: 'x', projektAuftragsnummer: null, projektKunde: null, kostenstelleId: null, kostenstelleName: null, menge,
        });
        await oeffne([position(1, { aufteilung: [teil(10, 6), teil(20, 4)] })]);
        const karte = screen.getByRole('group', { name: 'Ziel Carport Musterfrau' });
        fireEvent.click(within(karte).getByRole('button', { name: /entfernen/i }));
        expect(await screen.findByText('Noch 1 Position nicht zugeordnet')).toBeInTheDocument();
    });
});
