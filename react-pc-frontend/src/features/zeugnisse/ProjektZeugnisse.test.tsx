import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import DocumentManager from '../../components/DocumentManager';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { ToastProvider } from '../../components/ui/toast';
import { positionRef, projektZeugnis, zeile, zuordnung } from './zeugnisTestdaten';
import type { ProjektZeugnis, Zuordnung } from './zeugnisTypen';

/** Bereich „Werkstoffzeugnisse“ im Projektordner „Zertifizierungsunterlagen“. Nur Dummy-Daten. */

vi.mock('../../components/DocumentPreviewModal', () => ({
    default: ({ doc }: { doc: { url: string; title: string } }) => <div role="dialog" aria-label={doc.title} data-url={doc.url} />,
}));

const seite = (eintraege: unknown[], gesamt = eintraege.length) => ({ eintraege, gesamt, seite: 0, seitenGroesse: 50 });
const json = (body: unknown, status = 200) => new Response(status === 204 ? null : JSON.stringify(body), { status });

interface Szenario {
    zeugnisse?: ProjektZeugnis[];
    status?: number;
    offeneVorschlaege?: number;
    /** Fehlt bei älteren Antworten. */
    neuAufteilen?: number;
    /** `null` = kein Recht auf Rechnungen. */
    ohneZeugnis?: number | null;
    darfBearbeiten?: boolean;
    /** Zuordnung der wartenden Zeile. */
    offen?: Partial<Zuordnung>;
    pdf?: () => Response;
}

function stubbe({ zeugnisse = [projektZeugnis()], status = 200, offeneVorschlaege = 0, neuAufteilen, ohneZeugnis = 0, darfBearbeiten = true, pdf, offen = { stand: 'VORSCHLAG', vorschlaege: [positionRef()] } }: Szenario = {}) {
    const liste = [...zeugnisse];
    const mock = vi.fn(async (url: string, init?: RequestInit) => {
        const methode = init?.method ?? 'GET';
        if (url.startsWith('/api/werkstoffzeugnisse/projekt/5/teile')) return json(null, 204);
        if (url.startsWith('/api/werkstoffzeugnisse/projekt/5/ohne-zeugnis')) return json(seite([{ position: positionRef({ positionId: 77, bezeichnung: 'Blech 3 mm' }), lieferantName: 'Musterstahl GmbH' }]));
        if (url.startsWith('/api/werkstoffzeugnisse/projekt/5/offen')) {
            return json(seite([{ dokumentId: 42, lieferantId: 7, lieferantName: 'Musterstahl GmbH', zeile: zeile({ zuordnung: zuordnung(offen) }) }]));
        }
        if (url === '/api/werkstoffzeugnisse/projekt/5/pdf') return pdf?.() ?? json({ message: 'Zu diesem Projekt gibt es noch keine Zeugnisse.' }, 404);
        if (url.startsWith('/api/werkstoffzeugnisse/projekt/5')) {
            return status === 200 ? json({ zeugnisse: seite(liste), offeneVorschlaege, positionenOhneZeugnis: ohneZeugnis, rechnungenNeuAufteilen: neuAufteilen, darfBearbeiten }) : json({ message: 'Kein Recht.' }, status);
        }
        if (url.startsWith('/api/werkstoffzeugnisse/suche')) {
            return json(seite([{ zeugnis: projektZeugnis(), schonImProjekt: true }, { zeugnis: projektZeugnis({ teilId: 9, material: 'Rohr 40x2', charge: '999' }), schonImProjekt: false }]));
        }
        if (url.startsWith('/api/werkstoffzeugnisse/zeilen/101/positionen')) return json(seite([positionRef()]));
        if (url === '/api/werkstoffzeugnisse/zeilen/101/zuordnung' && methode === 'DELETE') return json(zeile({ zuordnung: zuordnung(offen) }));
        if (url === '/api/werkstoffzeugnisse/zeilen/101/zuordnung' && methode === 'PUT') return json(zeile({ zuordnung: zuordnung({ stand: 'ZUGEORDNET', herkunft: 'HAND', positionen: [positionRef()] }) }));
        return json([]);
    });
    vi.stubGlobal('fetch', mock);
    return mock;
}

const aufrufe = (mock: ReturnType<typeof stubbe>, methode: string) => mock.mock.calls.filter(([, init]) => (init?.method ?? 'GET') === methode).map(([url]) => url);

async function oeffneOrdner(props: { projektId?: number; anfrageId?: number } = { projektId: 5 }) {
    render(<ToastProvider><ConfirmProvider><DocumentManager {...props} /></ConfirmProvider></ToastProvider>);
    const ordner = await screen.findByRole('button', { name: /Zertifizierungsunterlagen/ });
    fireEvent.click(ordner);
    return ordner;
}

afterEach(() => { vi.unstubAllGlobals(); });

describe('Werkstoffzeugnisse im Projektordner', () => {
    it('heißt „Zertifizierungsunterlagen“ mit Hinweis und zählt die Zeugnisse mit', async () => {
        stubbe({ zeugnisse: [projektZeugnis(), projektZeugnis({ teilId: 2, material: 'Rundstahl 20', charge: '777' })] });
        const ordner = await oeffneOrdner();
        expect(ordner).toHaveTextContent('z. B. EN 1090, Werkstoffzeugnisse');
        await waitFor(() => expect(ordner).toHaveTextContent('(2)'));

        const tabelle = await screen.findByRole('table', { name: 'Werkstoffzeugnisse' });
        const zeilen = within(tabelle).getAllByRole('row').slice(1);
        expect(zeilen).toHaveLength(2);
        for (const text of ['Flachstahl 50x5', 'S235JR', '123456', '50 x 5', '3.1', 'Musterstahl GmbH', 'LS-77', 'RE-2026-100']) expect(zeilen[0]).toHaveTextContent(text);
        expect(within(zeilen[0]).queryByRole('button', { name: /entfernen/i })).toBeNull();

        fireEvent.click(within(zeilen[0]).getByRole('button', { name: 'Zeugnis „Flachstahl 50x5“ öffnen' }));
        expect(await screen.findByRole('dialog', { name: 'Werkstoffzeugnis Flachstahl 50x5' })).toHaveAttribute('data-url', '/api/werkstoffzeugnisse/teile/1/pdf');
    });

    it('erscheint ohne Recht gar nicht und meldet nichts', async () => {
        const mock = stubbe({ status: 403 });
        const ordner = await oeffneOrdner();
        await waitFor(() => expect(mock.mock.calls.some(([url]) => url.startsWith('/api/werkstoffzeugnisse/projekt/5'))).toBe(true));
        await waitFor(() => expect(screen.queryByRole('region', { name: 'Werkstoffzeugnisse' })).toBeNull());
        expect(ordner).toHaveTextContent('(0)');
        expect(screen.queryByText('Kein Recht.')).toBeNull();
    });

    it('gibt es bei einer Anfrage nicht', async () => {
        const mock = stubbe();
        await oeffneOrdner({ anfrageId: 8 });
        expect(screen.queryByRole('region', { name: 'Werkstoffzeugnisse' })).toBeNull();
        expect(mock.mock.calls.some(([url]) => url.includes('werkstoffzeugnisse'))).toBe(false);
    });

    it.each([
        [1, /^Eine Rechnung dieses Projekts wurde neu ausgelesen\. Teile sie neu auf, im Reiter „Geschäftsdokumente“ unter „Eingangsrechnungen“ mit „Bearbeiten“\. Bis dahin/],
        [3, /^3 Rechnungen dieses Projekts wurden neu ausgelesen\. Teile sie neu auf, im Reiter/],
    ])('sagt, dass %i neu ausgelesene Rechnungen neu aufzuteilen sind und wo', async (neuAufteilen, text) => {
        stubbe({ neuAufteilen });
        await oeffneOrdner();
        expect(await screen.findByText(text)).toBeInTheDocument();
    });

    it.each([0, undefined])('zeigt ohne offene Aufteilung (%s) keinen Hinweis', async (neuAufteilen) => {
        stubbe({ neuAufteilen });
        await oeffneOrdner();
        await screen.findByRole('table', { name: 'Werkstoffzeugnisse' });
        expect(screen.queryByText(/neu ausgelesen/)).toBeNull();
    });

    it('erklärt den Leerzustand', async () => {
        stubbe({ zeugnisse: [] });
        await oeffneOrdner();
        expect(await screen.findByText('Noch keine Werkstoffzeugnisse in diesem Projekt.')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /Alle als PDF/ })).toBeDisabled();
    });

    it('zeigt von Hand hinzugefügte mit Name und Datum, entfernt sie und holt sie mit „Rückgängig“ zurück', async () => {
        const mock = stubbe({ zeugnisse: [projektZeugnis({ rechnung: null, vonHandHinzugefuegt: true, hinzugefuegtVon: 'Max Mustermann', hinzugefuegtAm: '2026-11-03T08:00:00' })] });
        await oeffneOrdner();
        expect(await screen.findByText('von Hand hinzugefügt, Max Mustermann am 03.11.2026')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Zeugnis „Flachstahl 50x5“ entfernen' }));
        await waitFor(() => expect(aufrufe(mock, 'DELETE')).toEqual(['/api/werkstoffzeugnisse/projekt/5/teile/1']));
        fireEvent.click(await screen.findByRole('button', { name: 'Rückgängig' }));
        await waitFor(() => expect(aufrufe(mock, 'POST')).toEqual(['/api/werkstoffzeugnisse/projekt/5/teile']));
    });

    it('listet auf Wunsch die Positionen ohne Zeugnis', async () => {
        stubbe({ ohneZeugnis: 1 });
        await oeffneOrdner();
        fireEvent.click(await screen.findByRole('radio', { name: 'Kein Zeugnis (1)' }));
        expect(await screen.findByText('Blech 3 mm')).toBeInTheDocument();
        expect(screen.queryByRole('table', { name: 'Werkstoffzeugnisse' })).toBeNull();
    });

    it('blendet „Kein Zeugnis“ ohne Recht auf Rechnungen aus', async () => {
        const mock = stubbe({ ohneZeugnis: null });
        await oeffneOrdner();
        expect(await screen.findByRole('table', { name: 'Werkstoffzeugnisse' })).toBeInTheDocument();
        expect(screen.queryByRole('radio')).toBeNull();
        expect(mock.mock.calls.some(([url]) => url.includes('/ohne-zeugnis'))).toBe(false);
    });

    describe('Liste „Kein Zeugnis“ nach einer Änderung', () => {
        const abrufe = (mock: ReturnType<typeof stubbe>) => aufrufe(mock, 'GET').filter(url => url.includes('/ohne-zeugnis')).length;
        const zeigeOhne = async () => {
            fireEvent.click(await screen.findByRole('radio', { name: 'Kein Zeugnis (1)' }));
            await screen.findByText('Blech 3 mm');
        };

        it('lädt nach dem Zuordnen neu', async () => {
            const mock = stubbe({ ohneZeugnis: 1, offeneVorschlaege: 1 });
            await oeffneOrdner();
            await zeigeOhne();
            fireEvent.click(screen.getByRole('button', { name: 'Zuordnen' }));
            fireEvent.click(await screen.findByRole('button', { name: 'Zuordnung speichern' }));
            await waitFor(() => expect(abrufe(mock)).toBe(2));
        });

        it('lädt nach „Rückgängig“ neu, auch wenn inzwischen umgeschaltet wurde', async () => {
            const mock = stubbe({ ohneZeugnis: 1, zeugnisse: [projektZeugnis({ vonHandHinzugefuegt: true })] });
            await oeffneOrdner();
            fireEvent.click(await screen.findByRole('button', { name: 'Zeugnis „Flachstahl 50x5“ entfernen' }));
            const zurueck = await screen.findByRole('button', { name: 'Rückgängig' });
            await zeigeOhne();
            fireEvent.click(zurueck);
            await waitFor(() => expect(abrufe(mock)).toBe(2));
        });
    });

    it('ordnet einen wartenden Vorschlag mit einem Klick zu', async () => {
        const mock = stubbe({ offeneVorschlaege: 1 });
        await oeffneOrdner();
        expect(await screen.findByText('1 Zeugnis wartet auf deine Zuordnung')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Zuordnen' }));
        const dialog = await screen.findByRole('dialog', { name: 'Zeugnisse zuordnen' });
        fireEvent.click(await within(dialog).findByRole('button', { name: 'Zuordnung speichern' }));
        await waitFor(() => expect(aufrufe(mock, 'PUT')).toEqual(['/api/werkstoffzeugnisse/zeilen/101/zuordnung']));
        expect(mock.mock.calls.find(([, init]) => init?.method === 'PUT')?.[1]?.body).toBe(JSON.stringify({ positionIds: [31] }));
        expect(await screen.findByText('Zuordnung von „Flachstahl 50x5“ gespeichert.')).toBeInTheDocument();
    });

    describe('wartende Zeugnisse ohne Vorschlag', () => {
        const put = (mock: ReturnType<typeof stubbe>) => mock.mock.calls.filter(([, init]) => init?.method === 'PUT').map(([, init]) => JSON.parse(init!.body as string).positionIds);
        const oeffneZuordnen = async (offen: Partial<Zuordnung>) => {
            const mock = stubbe({ offeneVorschlaege: 1, offen });
            await oeffneOrdner();
            fireEvent.click(await screen.findByRole('button', { name: 'Zuordnen' }));
            const dialog = await screen.findByRole('dialog', { name: 'Zeugnisse zuordnen' });
            return { mock, zeileImDialog: await within(dialog).findByRole('group', { name: 'Flachstahl 50x5' }) };
        };
        const waehle = async () => {
            const wahl = await screen.findByRole('dialog', { name: 'Position auswählen' });
            fireEvent.click(await within(wahl).findByRole('checkbox', { name: /Rechnung RE-2026-100, Pos. 1/ }));
            fireEvent.click(within(wahl).getByRole('button', { name: 'Speichern' }));
        };

        it('nur auf dem Lieferschein gefunden: sagt das, die Lieferscheinposition bleibt beim Speichern', async () => {
            const { mock, zeileImDialog } = await oeffneZuordnen({ stand: 'ZUGEORDNET', herkunft: 'AUTOMATISCH', positionen: [positionRef({ positionId: 21, dokumentTyp: 'LIEFERSCHEIN', dokumentNummer: 'LS-77' })] });
            expect(zeileImDialog).toHaveTextContent('Auf der Rechnung fehlt noch die passende Position');
            expect(zeileImDialog).not.toHaveTextContent('Automatisch zugeordnet');
            expect(within(zeileImDialog).getByRole('list', { name: 'Schon zugeordnet' })).toHaveTextContent('LS-77');
            fireEvent.click(within(zeileImDialog).getByRole('button', { name: 'Position auswählen' }));
            await waehle();
            await waitFor(() => expect(put(mock)).toEqual([[21, 31]]));
            await waitFor(() => expect(zeileImDialog).not.toHaveTextContent('Auf der Rechnung fehlt'));
        });

        it('nichts gefunden: Position auswählen oder festlegen, dass es keine gibt', async () => {
            const { mock, zeileImDialog } = await oeffneZuordnen({ stand: 'OFFEN' });
            expect(zeileImDialog).toHaveTextContent('Noch keine passende Position gefunden');
            expect(within(zeileImDialog).getByRole('button', { name: 'Position auswählen' })).toBeEnabled();
            fireEvent.click(within(zeileImDialog).getByRole('button', { name: 'Gehört zu keiner Position' }));
            await waitFor(() => expect(put(mock)).toEqual([[]]));
            fireEvent.click(await screen.findByRole('button', { name: 'Rückgängig' }));
            await waitFor(() => expect(aufrufe(mock, 'DELETE')).toHaveLength(1));
        });
    });

    it('sucht Zeugnisse zum Hinzufügen; schon enthaltene sind gesperrt', async () => {
        const mock = stubbe();
        await oeffneOrdner();
        fireEvent.click(await screen.findByRole('button', { name: /Zeugnis hinzufügen/ }));
        const dialog = await screen.findByRole('dialog', { name: 'Zeugnis hinzufügen' });
        const feld = within(dialog).getByRole('searchbox');
        fireEvent.change(feld, { target: { value: 'R' } });
        await new Promise(r => setTimeout(r, 450));
        expect(mock.mock.calls.some(([url]) => url.includes('/suche'))).toBe(false);
        fireEvent.change(feld, { target: { value: 'Rohr & Co' } });
        const knopf = await within(dialog).findByRole('button', { name: 'Zeugnis „Rohr 40x2“ hinzufügen' });
        expect(mock.mock.calls.find(([url]) => url.includes('/suche'))?.[0]).toBe('/api/werkstoffzeugnisse/suche?q=Rohr+%26+Co&projektId=5&seite=0&groesse=20');
        expect(within(dialog).getByText('Schon im Projekt')).toBeInTheDocument();
        expect(within(dialog).queryByRole('button', { name: 'Zeugnis „Flachstahl 50x5“ hinzufügen' })).toBeNull();
        fireEvent.click(knopf);
        await waitFor(() => expect(mock.mock.calls.find(([, init]) => init?.method === 'POST')?.[1]?.body).toBe(JSON.stringify({ teilId: 9 })));
        await waitFor(() => expect(within(dialog).getAllByText('Schon im Projekt')).toHaveLength(2));
    });

    it('zeigt den Fehlertext, wenn die gemeinsame PDF nicht klappt', async () => {
        stubbe({ pdf: () => json({ message: 'Zusammen sind die Zeugnisse zu groß.' }, 422) });
        await oeffneOrdner();
        fireEvent.click(await screen.findByRole('button', { name: /Alle als PDF/ }));
        expect(await screen.findByText('Zusammen sind die Zeugnisse zu groß.')).toBeInTheDocument();
    });

    it('lässt ohne Bearbeiten-Recht nur lesen', async () => {
        stubbe({ darfBearbeiten: false, offeneVorschlaege: 2, zeugnisse: [projektZeugnis({ vonHandHinzugefuegt: true })] });
        await oeffneOrdner();
        await screen.findByRole('table', { name: 'Werkstoffzeugnisse' });
        expect(screen.queryByRole('button', { name: /Zeugnis hinzufügen/ })).toBeNull();
        expect(screen.queryByRole('button', { name: 'Zuordnen' })).toBeNull();
        expect(screen.queryByRole('button', { name: /entfernen$/ })).toBeNull();
    });
});
