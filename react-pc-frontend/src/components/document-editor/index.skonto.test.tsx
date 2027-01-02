import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ToastProvider } from '../ui/toast';
import { ConfirmProvider } from '../ui/confirm-dialog';
import DocumentEditor from './index';
import { DOKUMENT_MIT_STEUER } from './steuer/steuerTestHilfe';
import type { SkontoModus } from '../../lib/skonto';

/**
 * Skonto im Editor: laden, ändern, speichern, rückgängig und im PDF.
 * Regeln und Popover prüfen die Tests in `skonto/`. Nur Dummy-Daten (DSGVO).
 */

const basisDokument = {
    id: 1, typ: 'RECHNUNG', dokumentNummer: 'RE-2027-0001', datum: '2027-01-02', betreff: 'Dachsanierung', betragNetto: 1000,
    htmlInhalt: '', kundenName: 'Max Mustermann', ...DOKUMENT_MIT_STEUER, gebucht: false, storniert: false, zahlungszielTage: 14,
    leistungsdatum: null, leistungsdatumBis: null, skontoProzent: null, skontoTage: null,
    positionenJson: JSON.stringify({ blocks: [{ id: 's1', type: 'SERVICE', title: 'Dach', quantity: 1, unit: 'Stk', price: 1000 }], globalRabatt: 0 }),
};

function antwort(body: unknown) {
    return Promise.resolve(new Response(JSON.stringify(body), { headers: { 'Content-Type': 'application/json' } }));
}

function mockFetch(abweichung: Record<string, unknown>, modus: SkontoModus) {
    let stand: Record<string, unknown> = { ...basisDokument, ...abweichung };
    return vi.fn((url: string, init?: RequestInit) => {
        const koerper = init?.body ? JSON.parse(init.body as string) as Record<string, unknown> : {};
        if (url === '/api/firma/skonto') return antwort(modus === 'AUS' ? { modus, prozent: null, tage: null } : { modus, prozent: 2, tage: 10 });
        if (url === '/api/kunden/7/skonto') return antwort({ prozent: 3, tage: 8, herkunft: 'KUNDE' });
        if (url === '/api/projekte/5') return antwort({ id: 5, bauvorhaben: 'Dachsanierung', kunde: 'Max Mustermann', kundenId: 7 });
        if (url === '/api/ausgangs-dokumente/1' && init?.method === 'PUT') return antwort(stand = { ...stand, ...koerper });
        if (url === '/api/ausgangs-dokumente' && init?.method === 'POST') return antwort(stand = { ...stand, ...koerper });
        if (url === '/api/ausgangs-dokumente/1') return antwort(stand);
        if (url.startsWith('/api/dokument-generator/')) return Promise.resolve(new Response('%PDF-1.4', { headers: { 'Content-Type': 'application/pdf' } }));
        return antwort([]);
    });
}

let fetchMock: ReturnType<typeof mockFetch>;
const koerper = (methode: string, pfad: string) => fetchMock.mock.calls
    .filter(([url, init]) => url === pfad && init?.method === methode)
    .map(([, init]) => JSON.parse(init!.body as string) as Record<string, unknown>);
const letzteKopfdaten = () => koerper('POST', '/api/dokument-generator/preview').at(-1)?.kopfdaten;

async function starte(abweichung: Record<string, unknown> = {}, { modus = 'JE_KUNDE' as SkontoModus, neu = false } = {}) {
    fetchMock = mockFetch(abweichung, modus);
    global.fetch = fetchMock as unknown as typeof fetch;
    render(
        <MemoryRouter initialEntries={['/dokumente']}>
            <ConfirmProvider>
                <ToastProvider>
                    {neu
                        ? <DocumentEditor projektId={5} initialDokumentTyp="RECHNUNG" onClose={() => { }} />
                        : <DocumentEditor dokumentId={1} onClose={() => { }} />}
                </ToastProvider>
            </ConfirmProvider>
        </MemoryRouter>,
    );
    await screen.findByTestId('summenzeile');
}

const knopf = (name: string | RegExp) => screen.findByRole('button', { name });

beforeEach(() => {
    global.URL.createObjectURL = vi.fn(() => 'blob:test');
    global.URL.revokeObjectURL = vi.fn();
});

describe('Skonto im Dokument-Editor', () => {
    it('einschalten, speichern, ins PDF und wieder rückgängig', async () => {
        const user = userEvent.setup();
        await starte();
        await user.click(await knopf('Skonto: aus'));
        await user.click(await screen.findByRole('switch', { name: 'Skonto auf dieser Rechnung' }));
        expect(await knopf(/^Skonto: 2\s% in 10\sTagen$/)).toBeInTheDocument();
        expect(screen.getByTestId('skonto-vorschau')).toHaveTextContent(/bis 12\.01\.2027: 1\.166,20\s€/);
        expect(screen.getAllByText(/Ungespeichert/).length).toBeGreaterThan(0);

        await user.click(await knopf(/^Speichern/));
        await waitFor(() => expect(koerper('PUT', '/api/ausgangs-dokumente/1')).toHaveLength(1));
        expect(koerper('PUT', '/api/ausgangs-dokumente/1')[0]).toMatchObject({ skontoAktiv: true, skontoProzent: 2, skontoTage: 10 });
        await waitFor(() => expect(screen.queryByText(/Ungespeichert/)).not.toBeInTheDocument());
        await waitFor(() => expect(letzteKopfdaten()).toMatchObject({ skontoProzent: 2, skontoTage: 10 }), { timeout: 5000 });

        await user.click(await knopf('Rückgängig'));
        expect(await knopf('Skonto: aus')).toBeInTheDocument();
        expect(screen.getAllByText(/Ungespeichert/).length).toBeGreaterThan(0);
    });

    it('gespeichertes Skonto steht da, ohne dass die Rechnung als geändert gilt', async () => {
        await starte({ skontoProzent: 3, skontoTage: 8 });
        expect(await knopf(/^Skonto: 3\s% in 8\sTagen$/)).toBeInTheDocument();
        expect(screen.queryByText(/Ungespeichert/)).not.toBeInTheDocument();
    });

    it('neue Rechnung: Skonto des Kunden, beim Anlegen mitgeschickt', async () => {
        const user = userEvent.setup();
        await starte({}, { neu: true });
        expect(await knopf(/^Skonto: 3\s% in 8\sTagen$/)).toBeInTheDocument();
        await user.click(await knopf(/^Speichern/));
        await waitFor(() => expect(koerper('POST', '/api/ausgangs-dokumente')).toHaveLength(1));
        expect(koerper('POST', '/api/ausgangs-dokumente')[0]).toMatchObject({ skontoAktiv: true, skontoProzent: 3, skontoTage: 8 });
    });

    it('gebucht: nur lesen', async () => {
        await starte({ gebucht: true, skontoProzent: 2, skontoTage: 10 }, { modus: 'AUS' });
        expect(await screen.findByText(/^2\s% in 10\sTagen$/)).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /^Skonto/ })).not.toBeInTheDocument();
    });

    it('in den Einstellungen ausgeschaltet: kein Skonto in der Summenzeile', async () => {
        await starte({}, { modus: 'AUS' });
        await waitFor(() => expect(fetchMock.mock.calls.map(([url]) => url)).toContain('/api/firma/skonto'));
        expect(screen.queryByText('Skonto:')).not.toBeInTheDocument();
    });

    it.each([
        ['als Satz vom Server', JSON.stringify({ message: 'Skonto ist in den Einstellungen ausgeschaltet. Einschalten kann es nur ein Admin.' }), /^Speichern fehlgeschlagen: Skonto ist in den Einstellungen ausgeschaltet\. Einschalten kann es nur ein Admin\.$/],
        ['ohne lesbare Meldung', JSON.stringify({ timestamp: 'x', status: 403, error: 'Forbidden', path: '/api' }), /^Speichern fehlgeschlagen: Bitte versuch es noch einmal\.$/],
    ])('abgelehntes Speichern (403) steht %s im Toast, die Eingabe bleibt', async (_fall, body, meldung) => {
        const user = userEvent.setup();
        await starte();
        const weiter = global.fetch as unknown as (url: string, init?: RequestInit) => Promise<Response>;
        global.fetch = vi.fn((url: string, init?: RequestInit) => init?.method === 'PUT'
            ? Promise.resolve(new Response(body, { status: 403, headers: { 'Content-Type': 'application/json' } }))
            : weiter(url, init)) as unknown as typeof fetch;
        await user.click(await knopf('Skonto: aus'));
        await user.click(await screen.findByRole('switch', { name: 'Skonto auf dieser Rechnung' }));
        await user.click(await knopf(/^Speichern/));
        expect(await screen.findByText(meldung)).toBeInTheDocument();
        expect(await knopf(/^Skonto: 2\s% in 10\sTagen$/)).toBeInTheDocument();
        expect(screen.getByText(/Ungespeichert/)).toBeInTheDocument();
    });

    describe('offene Eingabe beim Speichern', () => {
        const puts = () => koerper('PUT', '/api/ausgangs-dokumente/1');
        const tippeProzent = async (user: ReturnType<typeof userEvent.setup>, wert: string) => {
            await user.click(await knopf(/^Skonto: 2/));
            const feld = await screen.findByLabelText('Skonto in Prozent');
            await user.clear(feld);
            await user.type(feld, wert);
        };

        it('Strg+S übernimmt einen fertigen Wert', async () => {
            const user = userEvent.setup();
            await starte({ skontoProzent: 2, skontoTage: 10 });
            await tippeProzent(user, '4');
            await user.keyboard('{Control>}s{/Control}');
            await waitFor(() => expect(puts()).toHaveLength(1));
            expect(puts()[0]).toMatchObject({ skontoAktiv: true, skontoProzent: 4, skontoTage: 10 });
            expect(await knopf(/^Skonto: 4\s% in 10\sTagen$/)).toBeInTheDocument();
        });

        it('Strg+S mit falschem Wert: der alte bleibt, kein Zwischenstand', async () => {
            const user = userEvent.setup();
            await starte({ skontoProzent: 2, skontoTage: 10 });
            await tippeProzent(user, '100');
            await user.keyboard('{Control>}s{/Control}');
            expect(await screen.findByText(/^Skonto nicht übernommen\./)).toBeInTheDocument();
            await waitFor(() => expect(puts()).toHaveLength(1));
            expect(puts()[0]).toMatchObject({ skontoProzent: 2, skontoTage: 10 });
            expect(await knopf(/^Skonto: 2\s% in 10\sTagen$/)).toBeInTheDocument();
        });

        it('Knopf „Speichern“ mit falschem Wert: der letzte fertige bleibt', async () => {
            const user = userEvent.setup();
            await starte({ skontoProzent: 2, skontoTage: 10 });
            await tippeProzent(user, '4');
            await user.keyboard('{Enter}0');
            await user.click(await knopf(/^Speichern/));
            expect(await screen.findByText(/^Skonto nicht übernommen\..*Es bleibt bei 4\s%/)).toBeInTheDocument();
            await waitFor(() => expect(puts()).toHaveLength(1));
            expect(puts()[0]).toMatchObject({ skontoProzent: 4, skontoTage: 10 });
        });

        it('Strg+S mit weniger als zugesagt fragt erst und speichert dann', async () => {
            const user = userEvent.setup();
            await starte({ skontoProzent: 2, skontoTage: 10, skontoZusage: { dokumentNummer: 'AN-2027-001', dokumentArt: 'Angebot', prozent: 2, tage: 10 } });
            await tippeProzent(user, '1');
            await user.keyboard('{Control>}s{/Control}');
            await knopf('Trotzdem ändern');
            expect(puts()).toHaveLength(0);
            await user.click(await knopf('Trotzdem ändern'));
            await waitFor(() => expect(puts()).toHaveLength(1));
            expect(puts()[0]).toMatchObject({ skontoProzent: 1, skontoTage: 10, skontoAbweichungBestaetigt: true });
        });

        it('automatisches Speichern lässt die offene Eingabe in Ruhe', async () => {
            const intervalle = vi.spyOn(globalThis, 'setInterval');
            const user = userEvent.setup();
            await starte({ skontoProzent: 2, skontoTage: 10 });
            await user.click(await knopf(/^Skonto: 2/));
            await user.click(await screen.findByRole('switch', { name: 'Skonto auf dieser Rechnung' }));
            const feld = async () => screen.findByLabelText('Skonto in Prozent');
            await user.click(screen.getByRole('switch', { name: 'Skonto auf dieser Rechnung' }));
            await user.clear(await feld());
            await user.type(await feld(), '3');
            await user.keyboard('{Enter}');
            await user.type(await feld(), '5');
            const automatik = intervalle.mock.calls.filter(([, ms]) => ms === 10000).at(-1)![0] as () => void;
            act(() => automatik());
            await waitFor(() => expect(puts()).toHaveLength(1));
            expect(puts()[0]).toMatchObject({ skontoProzent: 3, skontoTage: 10 });
            expect(await feld()).toHaveValue('35');
            intervalle.mockRestore();
        });
    });

    it('in den Einstellungen ausgeschaltet: aus Versehen abgeschaltet geht es bis zum Speichern wieder an', async () => {
        const user = userEvent.setup();
        await starte({ skontoProzent: 2, skontoTage: 10 }, { modus: 'AUS' });
        await user.click(await knopf(/^Skonto: 2/));
        const schalter = await screen.findByRole('switch', { name: 'Skonto auf dieser Rechnung' });
        await user.click(schalter);
        expect(await knopf('Skonto: aus')).toBeInTheDocument();
        await user.click(schalter);
        expect(await knopf(/^Skonto: 2\s% in 10\sTagen$/)).toBeInTheDocument();
        expect(screen.queryByText(/Ungespeichert/)).not.toBeInTheDocument();
    });

    it('in den Einstellungen ausgeschaltet: nach dem Speichern holt Rückgängig das Skonto nicht zurück', async () => {
        const user = userEvent.setup();
        await starte({ skontoProzent: 2, skontoTage: 10 }, { modus: 'AUS' });
        await user.click(await knopf(/^Skonto: 2/));
        await user.click(await screen.findByRole('switch', { name: 'Skonto auf dieser Rechnung' }));
        await user.click(await knopf(/^Speichern/));
        await waitFor(() => expect(screen.queryByText('Skonto:')).not.toBeInTheDocument());
        await user.click(await knopf('Rückgängig'));
        expect(await screen.findByText(/deshalb kommt es nicht zurück/)).toBeInTheDocument();
        expect(screen.queryByText('Skonto:')).not.toBeInTheDocument();
        expect(screen.queryByText(/Ungespeichert/)).not.toBeInTheDocument();
    });

    it('„ohne Abzug“ im Text neben Skonto: Hinweis. Der Name des Bauvorhabens zählt nicht', async () => {
        const text = (content: string) => JSON.stringify({ blocks: [{ id: 't1', type: 'TEXT', content }], globalRabatt: 0 });
        await starte({ skontoProzent: 2, skontoTage: 10, betreff: 'Anbau Skonto-Halle', positionenJson: text('<p>Anbau Skonto-Halle: zahlbar netto ohne Abzug.</p>') });
        expect(await screen.findByText(/^Im Text steht „ohne Abzug“, hier gibt es aber 2\s% Skonto\./)).toBeInTheDocument();
        expect(screen.queryByText(/von Hand geschriebenes Skonto/)).not.toBeInTheDocument();
    });

    describe('ab dem Angebot', () => {
        const SATZ = '2 % Skonto bei Zahlung innerhalb von 10 Tagen nach Rechnungsdatum';
        const mitText = (content: string) => JSON.stringify({
            blocks: [{ id: 's1', type: 'SERVICE', title: 'Dach', quantity: 1, unit: 'Stk', price: 1000 }, { id: 't1', type: 'TEXT', content }], globalRabatt: 0,
        });
        const textbloecke = () => (koerper('POST', '/api/dokument-generator/preview').at(-1)?.contentBlocks as { type: string; content: string }[] | undefined)?.filter(b => b.type === 'TEXT');

        it('der Satz steht ohne Zutun unter der Summe und ist nach dem Ausschalten weg', async () => {
            const user = userEvent.setup();
            await starte({ typ: 'ANGEBOT', skontoProzent: 2, skontoTage: 10 });
            expect(await screen.findByTestId('skonto-satz')).toHaveTextContent(SATZ);
            await waitFor(() => expect(letzteKopfdaten()).toMatchObject({ skontoProzent: 2, skontoImText: false }), { timeout: 5000 });

            await user.click(await knopf(/^Skonto: 2/));
            await user.click(await screen.findByRole('switch', { name: 'Skonto auf diesem Angebot' }));
            expect(screen.queryByTestId('skonto-satz')).not.toBeInTheDocument();
            expect(await knopf('Skonto: aus')).toBeInTheDocument();
        });

        it('mit Platzhalter steht der Satz nur im Text', async () => {
            await starte({ typ: 'ANGEBOT', skontoProzent: 2, skontoTage: 10, positionenJson: mitText('<p>{{SKONTO}}</p>') });
            await waitFor(() => expect(letzteKopfdaten()).toMatchObject({ skontoImText: true }), { timeout: 5000 });
            expect(textbloecke()).toMatchObject([{ content: `<p>${SATZ}</p>` }]);
            expect(screen.queryByTestId('skonto-satz')).not.toBeInTheDocument();
            await waitFor(() => expect(document.querySelector('[data-skonto-chip="satz"]')).toHaveTextContent(SATZ));
        });

        it('ohne Skonto zeigt der Chip das an, im PDF fehlt der Textblock', async () => {
            await starte({ typ: 'ANGEBOT', positionenJson: mitText('<p>{{SKONTO}}</p>') });
            await waitFor(() => expect(document.querySelector('[data-skonto-chip="satz"]')).toHaveTextContent('kein Skonto'));
            await waitFor(() => expect(textbloecke()).toEqual([]), { timeout: 5000 });
        });

        it('weist auf von Hand geschriebenes Skonto hin', async () => {
            await starte({ typ: 'ANGEBOT', positionenJson: mitText('<p>2 % Skonto in 10 Tagen</p>') });
            expect(await screen.findByText(/Im Text steht noch Skonto, obwohl es hier ausgeschaltet ist/)).toBeInTheDocument();
        });
    });

    describe('zugesagtes Skonto', () => {
        const ZUSAGE = { dokumentNummer: 'AN-2027-001', dokumentArt: 'Angebot', prozent: 2, tage: 10 };
        const puts = () => koerper('PUT', '/api/ausgangs-dokumente/1');

        it('ausschalten fragt nach, speichert mit Bestätigung und bleibt als Hinweis sichtbar', async () => {
            const user = userEvent.setup();
            await starte({ skontoProzent: 2, skontoTage: 10, skontoZusage: ZUSAGE });
            await user.click(await knopf(/^Skonto: 2/));
            expect(await screen.findByText(/^Zugesagt im Angebot AN-2027-001: 2\s%, 10\sTage$/)).toBeInTheDocument();
            await user.click(screen.getByRole('switch', { name: 'Skonto auf dieser Rechnung' }));
            await user.click(await knopf('Trotzdem ändern'));
            expect(await screen.findByText(/^Weniger Skonto als im Angebot AN-2027-001 zugesagt/)).toBeInTheDocument();

            await user.click(await knopf(/^Speichern/));
            await waitFor(() => expect(puts()).toHaveLength(1));
            expect(puts()[0]).toMatchObject({ skontoAktiv: false, skontoAbweichungBestaetigt: true });

            await user.click(await knopf('Zusage übernehmen'));
            expect(await knopf(/^Skonto: 2\s% in 10\sTagen$/)).toBeInTheDocument();
            expect(screen.queryByText(/^Weniger Skonto als/)).not.toBeInTheDocument();
        });

        it('lehnt der Server ab, fragt der Editor einmal und speichert dann', async () => {
            const user = userEvent.setup();
            await starte({ skontoProzent: 3, skontoTage: 8 });
            const weiter = fetchMock;
            let abgelehnt = 0;
            global.fetch = vi.fn((url: string, init?: RequestInit) => {
                if (url === '/api/ausgangs-dokumente/1' && init?.method !== 'PUT') return antwort({ ...basisDokument, skontoProzent: 3, skontoTage: 8, skontoZusage: ZUSAGE });
                if (init?.method === 'PUT' && !(JSON.parse(init.body as string) as Record<string, unknown>).skontoAbweichungBestaetigt) {
                    abgelehnt++;
                    return Promise.resolve(new Response(JSON.stringify({ message: 'Im Angebot AN-2027-001 sind dem Kunden 2 % Skonto bei Zahlung in 10 Tagen zugesagt.' }), { status: 409, headers: { 'Content-Type': 'application/json' } }));
                }
                return weiter(url, init);
            }) as unknown as typeof fetch;
            await user.click(await knopf(/^Skonto: 3/));
            await user.click(await screen.findByRole('switch', { name: 'Skonto auf dieser Rechnung' }));
            await user.click(await knopf(/^Speichern/));
            await user.click(await knopf('Trotzdem ändern'));
            await waitFor(() => expect(puts()).toHaveLength(1));
            expect(abgelehnt).toBe(1);
            expect(puts()[0]).toMatchObject({ skontoAktiv: false, skontoAbweichungBestaetigt: true });
            await waitFor(() => expect(screen.queryByText(/Ungespeichert/)).not.toBeInTheDocument());
        });

        it('fehlt die Bearbeitungssperre, kommt deren Meldung und keine Frage zum Skonto', async () => {
            const user = userEvent.setup();
            await starte({ skontoProzent: 3, skontoTage: 8 });
            const weiter = global.fetch as unknown as (url: string, init?: RequestInit) => Promise<Response>;
            const gelesen = vi.fn();
            global.fetch = vi.fn((url: string, init?: RequestInit) => {
                if (init?.method === 'PUT') return Promise.resolve(new Response('Das Dokument wird gerade von Erika Musterfrau bearbeitet.', { status: 409, headers: { 'Content-Type': 'text/plain' } }));
                if (url === '/api/ausgangs-dokumente/1') gelesen();
                return weiter(url, init);
            }) as unknown as typeof fetch;
            await user.click(await knopf(/^Skonto: 3/));
            await user.click(await screen.findByRole('switch', { name: 'Skonto auf dieser Rechnung' }));
            await user.click(await knopf(/^Speichern/));
            expect(await screen.findByText('Das Dokument wird gerade von Erika Musterfrau bearbeitet.')).toBeInTheDocument();
            expect(screen.queryByText('Zugesagtes Skonto ändern?')).not.toBeInTheDocument();
            expect(gelesen).not.toHaveBeenCalled();
        });

        it('Skonto im Betrieb ausgeschaltet: die Zusage lässt sich trotzdem übernehmen und speichern', async () => {
            const user = userEvent.setup();
            await starte({ skontoZusage: ZUSAGE }, { modus: 'AUS' });
            await user.click(await knopf('Zusage übernehmen'));
            await user.click(await knopf(/^Speichern/));
            await waitFor(() => expect(puts()).toHaveLength(1));
            expect(puts()[0]).toMatchObject({ skontoAktiv: true, skontoProzent: 2, skontoTage: 10 });
        });
    });
});
