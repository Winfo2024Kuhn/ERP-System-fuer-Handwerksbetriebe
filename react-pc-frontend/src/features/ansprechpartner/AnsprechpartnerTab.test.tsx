import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ToastProvider } from '../../components/ui/toast';
import { ConfirmProvider } from '../../components/ui/confirm-dialog';
import { setzeTelefonBerechtigungZurueck } from '../telefon/useTelefonBerechtigung';
import { AnsprechpartnerTab } from './AnsprechpartnerTab';
import { KUNDE_BEREICH, LIEFERANT_BEREICH } from './ansprechpartnerBereich';
import type { Ansprechpartner } from './ansprechpartnerEntwurf';

/** Dummy-Daten (DSGVO): Max Mustermann, Erika Musterfrau. */
const leer = { anrede: null, vorname: null, aufgabe: null, telefon: null, mobiltelefon: null, email: null, notiz: null };
const MAX: Ansprechpartner = {
    ...leer, id: 1, anrede: 'HERR', vorname: 'Max', nachname: 'Mustermann', aufgabe: 'Außendienst',
    mobiltelefon: '0171 1234567', email: 'max@muster.de', notiz: 'Montags nicht erreichbar', geburtstag: '1980-05-01',
};
const ERIKA: Ansprechpartner = { ...leer, id: 2, vorname: 'Erika', nachname: 'Musterfrau', telefon: '0511 123-12' };

function antwort(body: unknown, status = 200): Response {
    return { ok: status < 400, status, json: () => Promise.resolve(body) } as Response;
}

function stubbe(liste: Ansprechpartner[] | 'fehler', darfTelefon = false, domains: string[] = []) {
    const fetchMock = vi.fn().mockImplementation(async (url: string, init?: RequestInit) => {
        if (url === '/api/telefon/berechtigung') return antwort({ darfTelefonSehen: darfTelefon });
        if (url === '/api/lieferanten/7/email-domains') return antwort({ domains });
        if (init?.method === 'POST') return antwort({ ...leer, id: 9, ...JSON.parse(String(init.body)) }, 201);
        if (init?.method === 'DELETE') return antwort(null, 204);
        if (liste === 'fehler') return antwort({ message: 'Lieferant nicht gefunden.' }, 404);
        return antwort(liste);
    });
    vi.stubGlobal('fetch', fetchMock);
    return fetchMock;
}

function zeige(hauptDomain?: string) {
    const onAnzahl = vi.fn();
    render(
        <ToastProvider>
            <ConfirmProvider>
                <AnsprechpartnerTab bereich={LIEFERANT_BEREICH} besitzerId={7} onAnzahl={onAnzahl} hauptDomain={hauptDomain} />
            </ConfirmProvider>
        </ToastProvider>
    );
    return onAnzahl;
}

beforeEach(() => setzeTelefonBerechtigungZurueck());
afterEach(() => vi.unstubAllGlobals());

describe('AnsprechpartnerTab', () => {
    it('zeigt erst den Ladezustand, dann den Leer-Zustand mit Knopf zum Anlegen', async () => {
        stubbe([]);
        const onAnzahl = zeige();
        expect(screen.getByText('Ansprechpartner werden geladen…')).toBeInTheDocument();
        expect(await screen.findByText('Noch keine Ansprechpartner.')).toBeInTheDocument();
        expect(screen.getAllByRole('button', { name: 'Ansprechpartner hinzufügen' })).toHaveLength(1);
        await waitFor(() => expect(onAnzahl).toHaveBeenLastCalledWith(0));
    });

    it('zeigt Name, Aufgabe, Nummern, E-Mail und Notiz je Person', async () => {
        stubbe([MAX, ERIKA]);
        zeige();
        const max = await screen.findByRole('listitem', { name: 'Herr Max Mustermann' });
        const m = within(max);
        expect(m.getByText('Außendienst')).toBeInTheDocument();
        expect(m.getByRole('link', { name: '0171 1234567' })).toHaveAttribute('href', 'tel:0171 1234567');
        expect(m.getByRole('link', { name: 'max@muster.de' })).toHaveAttribute('href', 'mailto:max@muster.de');
        expect(m.getByText('Montags nicht erreichbar')).toBeInTheDocument();
        // Geburtstag ohne Jahr, also ohne Rückschluss aufs Alter.
        expect(m.getByText('1. Mai')).toBeInTheDocument();
        expect(max).not.toHaveTextContent('1980');
        expect(m.getByRole('button', { name: 'Max Mustermann bearbeiten' })).toHaveAttribute('title', 'Ansprechpartner bearbeiten');
        expect(m.getByRole('button', { name: 'Max Mustermann löschen' })).toHaveAttribute('title', 'Ansprechpartner löschen');
        expect(within(screen.getByRole('listitem', { name: 'Erika Musterfrau' })).getByRole('link', { name: '0511 123-12' })).toBeInTheDocument();
    });

    it('bietet mit Telefon-Recht das Anrufen über die FRITZ!Box an', async () => {
        stubbe([MAX], true);
        zeige();
        expect(await screen.findByRole('button', { name: 'Max Mustermann anrufen' })).toBeInTheDocument();
    });

    it('erklärt per Info-Knopf, was mit den Nummern passiert', async () => {
        const user = userEvent.setup();
        stubbe([MAX]);
        zeige();
        await user.click(await screen.findByRole('button', { name: 'Mehr zu: Ansprechpartner' }));
        expect(await screen.findByText(/kennt auch die Anruferkennung/)).toBeInTheDocument();
        expect(screen.getByText(/Frühere Anrufe bleiben beim Lieferanten/)).toBeInTheDocument();
    });

    it('legt an und zählt den Reiter hoch', async () => {
        const user = userEvent.setup();
        const fetchMock = stubbe([MAX]);
        const onAnzahl = zeige();
        await screen.findByRole('listitem', { name: 'Herr Max Mustermann' });
        await waitFor(() => expect(onAnzahl).toHaveBeenLastCalledWith(1));

        await user.click(screen.getByRole('button', { name: 'Ansprechpartner hinzufügen' }));
        const dialog = screen.getByRole('dialog', { name: 'Ansprechpartner hinzufügen' });
        await user.type(within(dialog).getByLabelText('Nachname *'), 'Musterfrau');
        await user.click(within(dialog).getByRole('button', { name: 'Speichern' }));

        expect(await screen.findByRole('listitem', { name: 'Musterfrau' })).toBeInTheDocument();
        await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
        expect(fetchMock.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(true);
        await waitFor(() => expect(onAnzahl).toHaveBeenLastCalledWith(2));
    });

    it('reicht die Endung der Haupt-E-Mail an den Dialog weiter', async () => {
        const user = userEvent.setup();
        const fetchMock = stubbe([MAX]);
        zeige('musterstahl.example');
        await user.click(await screen.findByRole('button', { name: 'Ansprechpartner hinzufügen' }));
        const dialog = screen.getByRole('dialog', { name: 'Ansprechpartner hinzufügen' });
        await user.type(within(dialog).getByLabelText('Nachname *'), 'Musterfrau');
        await user.type(within(dialog).getByLabelText('E-Mail'), 'erika.musterfrau');
        await user.click(within(dialog).getByRole('button', { name: 'Speichern' }));

        await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
        const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
        expect(JSON.parse(String(post?.[1]?.body))).toMatchObject({ email: 'erika.musterfrau@musterstahl.example' });
    });

    it('lädt beim Öffnen die bekannten Endungen und bietet sie zur Auswahl an', async () => {
        const user = userEvent.setup();
        const fetchMock = stubbe([MAX], false, ['musterstahl.example', 'musterstahl-handel.example']);
        zeige('musterstahl.example');
        await user.click(await screen.findByRole('button', { name: 'Ansprechpartner hinzufügen' }));
        const dialog = screen.getByRole('dialog', { name: 'Ansprechpartner hinzufügen' });
        const endung = await within(dialog).findByRole('combobox', { name: 'E-Mail-Endung' });
        expect(endung).toHaveTextContent('@musterstahl.example');
        expect(fetchMock.mock.calls.filter(([url]) => url === '/api/lieferanten/7/email-domains')).toHaveLength(1);
    });

    it('löscht nach Rückfrage und zählt herunter', async () => {
        const user = userEvent.setup();
        stubbe([MAX]);
        const onAnzahl = zeige();
        await user.click(await screen.findByRole('button', { name: 'Max Mustermann löschen' }));
        await user.click(await screen.findByRole('button', { name: 'Ansprechpartner löschen' }));

        expect(await screen.findByText('Noch keine Ansprechpartner.')).toBeInTheDocument();
        await waitFor(() => expect(onAnzahl).toHaveBeenLastCalledWith(0));
    });

    it('zeigt beim Ladefehler einen eigenen Zustand mit „Erneut laden“', async () => {
        const user = userEvent.setup();
        const fetchMock = stubbe('fehler');
        zeige();
        expect(await screen.findByText('Ansprechpartner konnten nicht geladen werden.')).toBeInTheDocument();
        expect(screen.getByText('Lieferant nicht gefunden.')).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Erneut laden' }));
        await waitFor(() => expect(fetchMock.mock.calls.filter(([url]) => url === '/api/lieferanten/7/ansprechpartner')).toHaveLength(2));
    });
});

describe('AnsprechpartnerTab beim Kunden', () => {
    const HAUPT: Ansprechpartner = { ...MAX, hauptansprechpartner: true };
    const ZWEITE: Ansprechpartner = { ...ERIKA, hauptansprechpartner: false };

    function zeigeKunde(start: Ansprechpartner[]) {
        let liste = start;
        const fetchMock = vi.fn().mockImplementation(async (url: string, init?: RequestInit) => {
            if (url === '/api/telefon/berechtigung') return antwort({ darfTelefonSehen: false });
            if (init?.method === 'PUT' && url.endsWith('/haupt')) {
                const id = Number(url.split('/').at(-2));
                liste = liste.map(a => ({ ...a, hauptansprechpartner: a.id === id })).sort((a, b) => Number(b.hauptansprechpartner) - Number(a.hauptansprechpartner));
                return antwort(liste);
            }
            if (init?.method === 'PUT') return antwort({ ...liste.find(a => url.endsWith(`/${a.id}`)), ...JSON.parse(String(init.body)) });
            if (init?.method === 'POST') return antwort({ ...leer, id: 9, hauptansprechpartner: liste.length === 0, ...JSON.parse(String(init.body)) }, 201);
            if (init?.method === 'DELETE') return antwort(null, 204);
            return antwort(liste);
        });
        vi.stubGlobal('fetch', fetchMock);
        const onHauptGeaendert = vi.fn();
        render(
            <ToastProvider>
                <ConfirmProvider>
                    <AnsprechpartnerTab bereich={KUNDE_BEREICH} besitzerId={5} onHauptGeaendert={onHauptGeaendert} />
                </ConfirmProvider>
            </ToastProvider>
        );
        return { fetchMock, onHauptGeaendert };
    }
    const namen = () => screen.getAllByRole('listitem').map(li => within(li).getAllByText(/Muster/)[0].textContent);

    it('kennzeichnet die Hauptperson und bietet den anderen an, sie zu werden', async () => {
        const user = userEvent.setup();
        const { fetchMock, onHauptGeaendert } = zeigeKunde([HAUPT, ZWEITE]);
        const max = await screen.findByRole('listitem', { name: 'Herr Max Mustermann' });
        expect(within(max).getByText('Hauptansprechpartner')).toBeInTheDocument();
        expect(within(max).queryByRole('button', { name: /Hauptansprechpartner festlegen/ })).toBeNull();

        await user.click(screen.getByRole('button', { name: 'Erika Musterfrau als Hauptansprechpartner festlegen' }));
        await waitFor(() => expect(namen()).toEqual(['Erika Musterfrau', 'Herr Max Mustermann']));
        expect(fetchMock).toHaveBeenCalledWith('/api/kunden/5/ansprechpartner/2/haupt', expect.objectContaining({ method: 'PUT' }));
        expect(within(screen.getByRole('listitem', { name: 'Erika Musterfrau' })).getByText('Hauptansprechpartner')).toBeInTheDocument();
        expect(onHauptGeaendert).toHaveBeenCalledTimes(1);
    });

    it('meldet nur Änderungen, die die Hauptperson betreffen', async () => {
        const user = userEvent.setup();
        const { onHauptGeaendert } = zeigeKunde([HAUPT, ZWEITE]);
        await user.click(await screen.findByRole('button', { name: 'Erika Musterfrau bearbeiten' }));
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull());
        expect(onHauptGeaendert).not.toHaveBeenCalled();

        await user.click(screen.getByRole('button', { name: 'Max Mustermann bearbeiten' }));
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(onHauptGeaendert).toHaveBeenCalledTimes(1));
        // Die Hauptperson bleibt vorn, auch wenn ihr Name im Alphabet dahinter kommt.
        expect(namen()).toEqual(['Herr Max Mustermann', 'Erika Musterfrau']);
    });

    it('sagt beim Löschen der Hauptperson, was danach auf Dokumenten steht', async () => {
        const user = userEvent.setup();
        const { onHauptGeaendert } = zeigeKunde([HAUPT, ZWEITE]);
        await user.click(await screen.findByRole('button', { name: 'Max Mustermann löschen' }));
        expect(await screen.findByText(/Neue Dokumente und E-Mails verwenden danach den Kundennamen/)).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Ansprechpartner löschen' }));
        await waitFor(() => expect(onHauptGeaendert).toHaveBeenCalledTimes(1));

        await user.click(screen.getByRole('button', { name: 'Erika Musterfrau löschen' }));
        await screen.findByRole('button', { name: 'Ansprechpartner löschen' });
        expect(screen.queryByText(/verwenden danach den Kundennamen/)).toBeNull();
    });

    it('meldet die erste Person, weil sie von selbst Hauptansprechpartner wird', async () => {
        const user = userEvent.setup();
        const { fetchMock, onHauptGeaendert } = zeigeKunde([]);
        await user.click(await screen.findByRole('button', { name: 'Ansprechpartner hinzufügen' }));
        expect(screen.queryByText(/Trag beim Lieferanten/)).toBeNull();
        await user.type(screen.getByLabelText('Nachname *'), 'Mustermann');
        await user.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Hauptansprechpartner')).toBeInTheDocument();
        expect(onHauptGeaendert).toHaveBeenCalledTimes(1);
        const post = fetchMock.mock.calls.find(([, init]) => init?.method === 'POST');
        expect(JSON.parse(String(post?.[1]?.body))).not.toHaveProperty('hauptansprechpartner');
        expect(fetchMock.mock.calls.some(([url]) => String(url).includes('email-domains'))).toBe(false);
    });

    it('erklärt per Info-Knopf Hintergrund und Wirkung für Kunden', async () => {
        const user = userEvent.setup();
        zeigeKunde([HAUPT]);
        await user.click(await screen.findByRole('button', { name: 'Mehr zu: Ansprechpartner' }));
        expect(await screen.findByText(KUNDE_BEREICH.info.hintergrund)).toBeInTheDocument();
        expect(screen.getByText(KUNDE_BEREICH.info.wirkung)).toBeInTheDocument();
    });
});
