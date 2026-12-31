import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../../components/ui/confirm-dialog';
import { ToastProvider } from '../../../components/ui/toast';
import { antwort, aufrufe, stubbeFetch } from '../../telefon/telefonTestdaten';
import { FesteKostenDialog } from './FesteKostenDialog';
import type { FesteKostenDto, FesteKostenVorschlag } from './festeKostenTypen';

const MIETE: FesteKostenDto = {
    id: 7, bezeichnung: 'Miete Werkstatt', betrag: 1200, rhythmus: 'MONATLICH', kostengruppe: 'RAUM',
    kostengruppeName: 'Miete, Strom & Werkstatt', abMonat: '2026-01', bisMonat: null, bwaKontonummer: null,
    betragJeMonat: 1200, version: 2,
};

const VERSICHERUNG: FesteKostenVorschlag = {
    kontonummer: '4360', bezeichnung: 'Versicherungen', kostengruppe: 'VERSICHERUNG_BEITRAG',
    betragBisher: 5_500, monate: 11, betragJeMonat: 500, meistMitRechnung: false,
};
const STROM: FesteKostenVorschlag = {
    kontonummer: '4240', bezeichnung: 'Strom, Gas & Wasser', kostengruppe: 'RAUM',
    betragBisher: 2_200, monate: 11, betragJeMonat: 200, meistMitRechnung: true,
};

interface Stand {
    liste: FesteKostenDto[];
    vorschlaege: FesteKostenVorschlag[];
    speichernAntwort?: { status: number; body: unknown };
    listeScheitert?: boolean;
}

let stand: Stand;

function stubbe() {
    return stubbeFetch(async (url, init) => {
        const methode = init?.method ?? 'GET';
        if (url.pathname === '/api/feste-kosten' && methode === 'GET') {
            if (stand.listeScheitert) return antwort({ message: 'Datenbank nicht erreichbar.' }, 500);
            return antwort({ eintraege: stand.liste, gesamt: stand.liste.length, seite: 0, seitenGroesse: 50 });
        }
        if (url.pathname === '/api/feste-kosten/summe') {
            return antwort({ jeMonatAktuell: stand.liste.reduce((s, k) => s + k.betragJeMonat, 0) });
        }
        if (url.pathname === '/api/feste-kosten/vorschlaege') {
            return antwort({ quelle: stand.vorschlaege.length ? { jahr: 2026, bisMonat: 11 } : null, vorschlaege: stand.vorschlaege });
        }
        if (url.pathname.startsWith('/api/feste-kosten') && (methode === 'POST' || methode === 'PUT')) {
            if (stand.speichernAntwort) return antwort(stand.speichernAntwort.body, stand.speichernAntwort.status);
            const eingabe = JSON.parse(String(init?.body));
            const neu: FesteKostenDto = { ...MIETE, ...eingabe, id: 50 + stand.liste.length, betragJeMonat: eingabe.betrag, version: 0 };
            stand.liste = [...stand.liste, neu];
            stand.vorschlaege = stand.vorschlaege.filter(v => v.kontonummer !== eingabe.bwaKontonummer);
            return antwort(neu, methode === 'POST' ? 201 : 200);
        }
        if (methode === 'DELETE') {
            stand.liste = stand.liste.filter(k => `/api/feste-kosten/${k.id}` !== url.pathname);
            return new Response(null, { status: 204 });
        }
        return undefined;
    });
}

function zeichne() {
    const onGeaendert = vi.fn();
    render(
        <ToastProvider><ConfirmProvider>
            <FesteKostenDialog offen onOffenChange={vi.fn()} onGeaendert={onGeaendert} />
        </ConfirmProvider></ToastProvider>,
    );
    return { onGeaendert, dialog: () => screen.getByRole('dialog', { name: 'Was zahlst du regelmäßig ohne Rechnung?' }) };
}

const meldungen = () => screen.getByTestId('toast-container');

beforeEach(() => {
    stand = { liste: [], vorschlaege: [] };
});
afterEach(() => vi.unstubAllGlobals());

describe('FesteKostenDialog', () => {
    it('erklärt oben, was hinein gehört, und zeigt den Leer-Zustand', async () => {
        stubbe();
        const { dialog } = zeichne();

        expect(await within(dialog()).findByText(/Noch keine festen Kosten eingetragen/)).toBeVisible();
        expect(dialog()).toHaveTextContent('Trag hier ein, was regelmäßig vom Konto abgeht, ohne dass eine Rechnung oder ein Kassenbon ins Programm kommt. Strom, Tanken oder Telefon nicht eintragen, wenn die Rechnung oder der Kassenbon schon im Programm ist.');
        expect(within(dialog()).queryByText(/Vorschläge von deinem Steuerberater/)).toBeNull();
    });

    it('legt über einen Schnellknopf eine Zeile vor und speichert sie mit der passenden Gruppe', async () => {
        const fetchMock = stubbe();
        const { dialog, onGeaendert } = zeichne();
        await within(dialog()).findByText(/Noch keine festen Kosten/);

        await userEvent.click(within(dialog()).getByRole('button', { name: 'Miete' }));
        const zeile = within(dialog()).getByRole('group', { name: 'Miete' });
        expect(within(zeile).getByRole('textbox', { name: 'Wofür' })).toHaveValue('Miete');
        await userEvent.type(within(zeile).getByRole('textbox', { name: 'Betrag' }), '1250');
        await userEvent.click(within(zeile).getByRole('button', { name: 'Speichern' }));

        await waitFor(() => expect(aufrufe(fetchMock, '/api/feste-kosten', 'POST')).toHaveLength(1));
        const body = JSON.parse(String(aufrufe(fetchMock, '/api/feste-kosten', 'POST')[0][1]?.body));
        expect(body).toEqual({
            bezeichnung: 'Miete', betrag: 1250, rhythmus: 'MONATLICH', kostengruppe: 'RAUM',
            abMonat: `${new Date().getFullYear()}-01`, bisMonat: null, bwaKontonummer: null,
        });
        await waitFor(() => expect(onGeaendert).toHaveBeenCalled());
        await waitFor(() => expect(within(dialog()).getByText(/Zusammen: ca\./).closest('p')).toHaveTextContent(/Zusammen: ca\. 1\.250,00\s€ im Monat/));
    });

    it('speichert nichts und meldet es, wenn der Betrag fehlt', async () => {
        const fetchMock = stubbe();
        const { dialog } = zeichne();
        await within(dialog()).findByText(/Noch keine festen Kosten/);

        await userEvent.click(within(dialog()).getByRole('button', { name: 'Versicherungen' }));
        const zeile = within(dialog()).getByRole('group', { name: 'Versicherungen' });
        await userEvent.click(within(zeile).getByRole('button', { name: 'Speichern' }));

        expect(await within(meldungen()).findByText('Der Betrag muss größer als 0 sein.')).toBeVisible();
        expect(aufrufe(fetchMock, '/api/feste-kosten', 'POST')).toHaveLength(0);
    });

    it('übernimmt einen Vorschlag des Steuerberaters und warnt bei Kosten, die meist als Rechnung kommen', async () => {
        stand.vorschlaege = [VERSICHERUNG, STROM];
        const fetchMock = stubbe();
        const { dialog, onGeaendert } = zeichne();

        const bereich = await within(dialog()).findByRole('region', { name: /Vorschläge von deinem Steuerberater/ });
        const strom = within(bereich).getByRole('listitem', { name: 'Strom, Gas & Wasser' });
        expect(strom).toHaveTextContent('Kommt meist als Rechnung oder Kassenbon. Nur speichern, wenn beides nicht im Programm ist.');
        const versicherung = within(bereich).getByRole('listitem', { name: 'Versicherungen' });
        expect(versicherung).toHaveTextContent(/bis November: 5\.500,00\s€ → ca\. 500,00\s€ im Monat/);
        expect(versicherung).not.toHaveTextContent('Kommt meist als Rechnung');

        await userEvent.click(within(versicherung).getByRole('button', { name: 'Speichern' }));

        await waitFor(() => expect(aufrufe(fetchMock, '/api/feste-kosten', 'POST')).toHaveLength(1));
        expect(JSON.parse(String(aufrufe(fetchMock, '/api/feste-kosten', 'POST')[0][1]?.body))).toEqual({
            bezeichnung: 'Versicherungen', betrag: 500, rhythmus: 'MONATLICH', kostengruppe: 'VERSICHERUNG_BEITRAG',
            abMonat: '2026-01', bisMonat: null, bwaKontonummer: '4360',
        });
        await waitFor(() => expect(within(bereich).queryByRole('listitem', { name: 'Versicherungen' })).toBeNull());
        expect(within(dialog()).getByRole('group', { name: 'Versicherungen' })).toBeInTheDocument();
        expect(onGeaendert).toHaveBeenCalled();
    });

    it('löscht erst nach Rückfrage', async () => {
        stand.liste = [MIETE];
        const fetchMock = stubbe();
        const { dialog } = zeichne();
        const zeile = await within(dialog()).findByRole('group', { name: 'Miete Werkstatt' });

        await userEvent.click(within(zeile).getByRole('button', { name: 'Miete Werkstatt löschen' }));
        const rueckfrage = await screen.findByRole('dialog', { name: 'Feste Kosten löschen?' });
        expect(rueckfrage).toHaveTextContent('Miete Werkstatt');
        await userEvent.click(within(rueckfrage).getByRole('button', { name: 'Abbrechen' }));
        expect(aufrufe(fetchMock, '/api/feste-kosten/7', 'DELETE')).toHaveLength(0);

        await userEvent.click(within(zeile).getByRole('button', { name: 'Miete Werkstatt löschen' }));
        await userEvent.click(within(await screen.findByRole('dialog', { name: 'Feste Kosten löschen?' })).getByRole('button', { name: 'Löschen' }));
        await waitFor(() => expect(aufrufe(fetchMock, '/api/feste-kosten/7', 'DELETE')).toHaveLength(1));
        expect(await within(dialog()).findByText(/Noch keine festen Kosten/)).toBeVisible();
    });

    it('zeigt bei einem Versionskonflikt die Meldung des Servers und lädt neu', async () => {
        stand.liste = [MIETE];
        stand.speichernAntwort = { status: 409, body: { message: 'Jemand anderes hat die Kosten inzwischen geändert.' } };
        const fetchMock = stubbe();
        const { dialog } = zeichne();
        const zeile = await within(dialog()).findByRole('group', { name: 'Miete Werkstatt' });

        const betrag = within(zeile).getByRole('textbox', { name: 'Betrag' });
        await userEvent.clear(betrag);
        await userEvent.type(betrag, '1300');
        await userEvent.click(within(zeile).getByRole('button', { name: 'Speichern' }));

        expect(await within(meldungen()).findByText('Jemand anderes hat die Kosten inzwischen geändert.')).toBeVisible();
        expect(JSON.parse(String(aufrufe(fetchMock, '/api/feste-kosten/7', 'PUT')[0][1]?.body))).toMatchObject({ betrag: 1300, version: 2 });
        await waitFor(() => expect(within(zeile).getByRole('textbox', { name: 'Betrag' })).toHaveValue('1200,00'));
        expect(aufrufe(fetchMock, '/api/feste-kosten', 'GET').length).toBeGreaterThanOrEqual(2);
    });

    it('zeigt einen Fehler-Zustand, wenn die Liste nicht lädt', async () => {
        stand.listeScheitert = true;
        stubbe();
        const { dialog } = zeichne();

        expect(await within(dialog()).findByRole('alert')).toHaveTextContent('Datenbank nicht erreichbar.');
        expect(within(meldungen()).getByText('Datenbank nicht erreichbar.')).toBeVisible();
        expect(within(dialog()).queryByText(/Noch keine festen Kosten/)).toBeNull();
    });
    it('fragt vor dem Schließen, wenn noch Zeilen ungespeichert sind', async () => {
        stubbe();
        const onOffenChange = vi.fn();
        render(
            <ToastProvider><ConfirmProvider>
                <FesteKostenDialog offen onOffenChange={onOffenChange} onGeaendert={vi.fn()} />
            </ConfirmProvider></ToastProvider>,
        );
        const dialog = screen.getByRole('dialog', { name: 'Was zahlst du regelmäßig ohne Rechnung?' });
        await within(dialog).findByText(/Noch keine festen Kosten/);
        await userEvent.click(within(dialog).getByRole('button', { name: 'Kfz-Steuer' }));

        await userEvent.click(within(dialog).getByRole('button', { name: 'Schließen' }));
        const rueckfrage = await screen.findByRole('dialog', { name: 'Eingaben verwerfen?' });
        await userEvent.click(within(rueckfrage).getByRole('button', { name: 'Weiter bearbeiten' }));
        expect(onOffenChange).not.toHaveBeenCalled();

        await userEvent.click(within(dialog).getByRole('button', { name: 'Schließen' }));
        await userEvent.click(within(await screen.findByRole('dialog', { name: 'Eingaben verwerfen?' })).getByRole('button', { name: 'Verwerfen' }));
        expect(onOffenChange).toHaveBeenCalledWith(false);
    });
});
