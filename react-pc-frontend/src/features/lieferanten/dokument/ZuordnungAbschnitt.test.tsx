import { useEffect } from 'react';
import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../../components/ui/toast';
import { ZuordnungAbschnitt } from './ZuordnungAbschnitt';
import { useDokumentZuordnung, type DokumentZuordnung } from './useDokumentZuordnung';

const FUHRPARK = { kostenstelleId: 3, kostenstelleName: 'Fuhrpark', prozentanteil: 100, betrag: 29.51, streckungJahre: 1 };
const GARAGE = { projektId: 30, projektName: 'Garage Musterweg', prozentanteil: 60, betrag: 17.71 };

/** Zugriff auf den Hook-Stand (geaendert, pruefe, speichern) wie der Dialog ihn nutzt. */
const aktuell: { zuordnung: DokumentZuordnung | null } = { zuordnung: null };

function Rahmen({ netto = 29.51, gutschrift = false, onNachPositionen }: { netto?: number; gutschrift?: boolean; onNachPositionen?: () => void }) {
    const zuordnung = useDokumentZuordnung({ dokumentId: 42, netto, gutschrift, aktiv: true, neuLadenSchluessel: 'a' });
    useEffect(() => { aktuell.zuordnung = zuordnung; });
    return <ZuordnungAbschnitt zuordnung={zuordnung} gesperrt={false} onNachPositionen={onNachPositionen} />;
}

function stubFetch(zuordnungen: unknown[], positionen: Response | (() => Response) = () => new Response(null, { status: 404 })) {
    const fetchMock = vi.fn(async (url: RequestInfo | URL, init?: RequestInit) => {
        const adresse = String(url);
        if (init?.method === 'POST' || init?.method === 'DELETE') return new Response('{}', { status: 200 });
        if (adresse.includes('/zuordnungen/42')) return new Response(JSON.stringify(zuordnungen));
        if (adresse.includes('/positionen/42')) return typeof positionen === 'function' ? positionen() : positionen;
        return new Response(null, { status: 404 });
    });
    vi.stubGlobal('fetch', fetchMock);
    return fetchMock;
}

const renderAbschnitt = (props: Parameters<typeof Rahmen>[0] = {}) =>
    render(<ToastProvider><Rahmen {...props} /></ToastProvider>);

afterEach(() => {
    vi.unstubAllGlobals();
    aktuell.zuordnung = null;
});

describe('ZuordnungAbschnitt', () => {
    it('zeigt die gespeicherte Zuordnung mit Anteil und Betrag', async () => {
        stubFetch([FUHRPARK]);
        renderAbschnitt();

        expect(await screen.findByText('Fuhrpark')).toBeInTheDocument();
        expect(screen.getByText('100 % · 29,51 €')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Mehr zu: Zuordnung' })).toBeInTheDocument();
        expect(aktuell.zuordnung?.geaendert).toBe(false);
    });

    it('zeigt Projekte mit Nummer, Bauvorhaben und Kunde', async () => {
        stubFetch([{ ...GARAGE, prozentanteil: 100, projektAuftragsnummer: '2026/11/09600', projektKunde: 'Max Mustermann' }]);
        renderAbschnitt();

        const anzeige = '2026/11/09600 – Garage Musterweg (Max Mustermann)';
        expect(await screen.findByText(anzeige)).toHaveAttribute('title', anzeige);
        expect(screen.getByRole('button', { name: `${anzeige} entfernen` })).toBeInTheDocument();
    });

    it('gibt dem letzten Eintrag den Rest und speichert nur bei Änderung', async () => {
        const user = userEvent.setup();
        const fetchMock = stubFetch([GARAGE, { ...FUHRPARK, prozentanteil: 40 }]);
        renderAbschnitt({ netto: 100 });

        const feld = await screen.findByRole('textbox', { name: 'Anteil Garage Musterweg in Prozent' });
        expect(screen.getByText('40 % · 40,00 €')).toBeInTheDocument();
        await user.clear(feld);
        await user.type(feld, '75');

        expect(screen.getByText('25 % · 25,00 €')).toBeInTheDocument();
        expect(aktuell.zuordnung?.geaendert).toBe(true);
        await aktuell.zuordnung?.speichern();

        const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
        expect(String(post?.[0])).toBe('/api/bestellungen-uebersicht/zuordnen');
        expect(JSON.parse(String(post?.[1]?.body))).toMatchObject({
            geschaeftsdokumentId: 42,
            projektAnteile: [{ projektId: 30, prozentanteil: 75, betrag: null }, { kostenstelleId: 3, prozentanteil: 25 }],
        });
    });

    it('Gutschrift: zeigt gespeicherte Minus-Beträge ohne Minus, rechnet und schickt sie positiv', async () => {
        const user = userEvent.setup();
        const fetchMock = stubFetch([{ ...GARAGE, prozentanteil: null, betrag: -60 }, { ...FUHRPARK, prozentanteil: null, betrag: -40 }]);
        renderAbschnitt({ netto: -100, gutschrift: true });

        const feld = await screen.findByRole('textbox', { name: /Garage Musterweg in Euro/ });
        expect(feld).toHaveValue('60');
        expect(screen.getByText(/von den Kosten abgezogen/)).toBeInTheDocument();
        expect(aktuell.zuordnung?.geaendert).toBe(false);
        await user.clear(feld);
        await user.type(feld, '75');
        expect(aktuell.zuordnung?.pruefe()).toBeNull();
        await aktuell.zuordnung?.speichern();

        const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
        expect(JSON.parse(String(post?.[1]?.body)).projektAnteile).toMatchObject([{ projektId: 30, betrag: 75 }, { kostenstelleId: 3, betrag: 25 }]);
    });

    it('Gutschrift in Prozent: rechnet mit dem Betrag ohne Minus', async () => {
        stubFetch([{ ...GARAGE, betrag: -60 }, { ...FUHRPARK, prozentanteil: 40, betrag: -40 }]);
        renderAbschnitt({ netto: -100, gutschrift: true });
        expect(await screen.findByText('40 % · 40,00 €')).toBeInTheDocument();
        expect(aktuell.zuordnung?.geaendert).toBe(false);
    });

    it('zeigt beim Speichern die Meldung des Servers, auch wenn sie in message steht', async () => {
        const user = userEvent.setup();
        stubFetch([FUHRPARK]).mockImplementation(async (url, init) => {
            if (init?.method === 'POST') return new Response(JSON.stringify({ message: 'Der Betrag muss größer als 0 sein.' }), { status: 400 });
            return String(url).includes('/zuordnungen/42') ? new Response(JSON.stringify([FUHRPARK])) : new Response(null, { status: 404 });
        });
        renderAbschnitt();
        await user.type(await screen.findByRole('textbox', { name: 'Notiz zu Fuhrpark' }), 'x');
        await expect(aktuell.zuordnung?.speichern()).rejects.toThrow('Der Betrag muss größer als 0 sein.');
    });

    it('hebt die Zuordnung auf, wenn alle Einträge entfernt wurden', async () => {
        const user = userEvent.setup();
        const fetchMock = stubFetch([FUHRPARK]);
        renderAbschnitt();

        await user.click(await screen.findByRole('button', { name: 'Fuhrpark entfernen' }));
        expect(screen.getByText('Die Zuordnung wird beim Speichern entfernt.')).toBeInTheDocument();
        expect(aktuell.zuordnung?.gespeicherteZiele).toEqual(['Fuhrpark']);
        await aktuell.zuordnung?.speichern();

        const loeschen = fetchMock.mock.calls.find(([, init]) => init?.method === 'DELETE');
        expect(String(loeschen?.[0])).toBe('/api/bestellungen-uebersicht/zuordnung/42');
    });

    it('meldet mehr als 100 % vor dem Speichern', async () => {
        const user = userEvent.setup();
        stubFetch([GARAGE, FUHRPARK]);
        renderAbschnitt({ netto: 100 });

        const feld = await screen.findByRole('textbox', { name: 'Anteil Garage Musterweg in Prozent' });
        await user.clear(feld);
        await user.type(feld, '120');

        expect(aktuell.zuordnung?.pruefe()).toBe('Die Anteile ergeben zusammen mehr als 100 %.');
    });

    it('lässt eine Aufteilung nach Positionen stehen und bietet das große Zuordnungsfenster an', async () => {
        const user = userEvent.setup();
        const onNachPositionen = vi.fn();
        stubFetch([{ ...GARAGE, prozentanteil: null, betrag: 20 }], () => new Response(JSON.stringify({
            geschaeftsdokumentId: 42, dokumentTyp: 'RECHNUNG', auslesbar: true, nachPositionenAufgeteilt: true, positionen: [],
            betragNetto: 20, betragBrutto: 23.8, summePositionen: 20, abweichung: 0, abweichungAuffaellig: false,
        })));
        renderAbschnitt({ netto: 20, onNachPositionen });

        expect(await screen.findByText('Nach Positionen aufgeteilt.')).toBeInTheDocument();
        expect(screen.queryByRole('textbox')).not.toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Aufteilung bearbeiten' }));
        expect(onNachPositionen).toHaveBeenCalled();
    });

    it('zeigt einen Ladefehler mit „Erneut laden“', async () => {
        const fetchMock = vi.fn(async () => new Response(null, { status: 500 }));
        vi.stubGlobal('fetch', fetchMock);
        renderAbschnitt();

        expect(await screen.findByText('Die Zuordnung konnte nicht geladen werden.')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Erneut laden' })).toBeInTheDocument();
        await waitFor(() => expect(aktuell.zuordnung?.status).toBe('fehler'));
    });

    it('zeigt eine geladene Streckung und schickt sie unverändert zurück', async () => {
        const user = userEvent.setup();
        const fetchMock = stubFetch([{ ...FUHRPARK, streckungJahre: 3 }]);
        renderAbschnitt();

        expect(await screen.findByRole('textbox', { name: 'Kosten Fuhrpark verteilen über Jahre' })).toHaveValue('3');
        expect(screen.getByText(/verteilen über/)).toHaveTextContent('Jahre');
        expect(aktuell.zuordnung?.geaendert).toBe(false);

        await user.type(screen.getByRole('textbox', { name: 'Notiz zu Fuhrpark' }), 'Vignette');
        await aktuell.zuordnung?.speichern();

        const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
        expect(JSON.parse(String(post?.[1]?.body)).projektAnteile).toEqual([
            expect.objectContaining({ kostenstelleId: 3, streckungJahre: 3, beschreibung: 'Vignette' }),
        ]);
    });
});
