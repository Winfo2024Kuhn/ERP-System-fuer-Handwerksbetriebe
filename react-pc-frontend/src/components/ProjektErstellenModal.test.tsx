import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ProjektErstellenModal } from './ProjektErstellenModal';

/** DSGVO: nur Fantasie-Daten. */
const anfrage = {
    id: 42,
    anfragesnummer: 'A-2026-007',
    bauvorhaben: 'Geländer Musterstraße',
    kundenId: 7,
    kundenName: 'Max Mustermann',
    kundennummer: '10007',
    projektStrasse: 'Musterstraße 1',
    projektPlz: '12345',
    projektOrt: 'Musterstadt',
};

const kunde = { id: 8, name: 'Erika Musterfrau', kundennummer: '10008', kundenEmails: [] };

function antwort(body: unknown, status = 200): Response {
    return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function postBody(): Record<string, unknown> {
    const aufruf = vi.mocked(fetch).mock.calls.find(([url, init]) =>
        String(url) === '/api/projekte' && (init as RequestInit | undefined)?.method === 'POST');
    expect(aufruf).toBeDefined();
    return JSON.parse((aufruf![1] as RequestInit).body as string);
}

function zeige() {
    const onSuccess = vi.fn();
    const onClose = vi.fn();
    render(<ProjektErstellenModal isOpen onClose={onClose} onSuccess={onSuccess} />);
    return { onSuccess, onClose };
}

describe('ProjektErstellenModal – Anfrage übernehmen', () => {
    beforeEach(() => {
        vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
            const url = String(input);
            if (url.startsWith('/api/anfragen?')) return antwort([anfrage]);
            if (url.includes('/produktkategorien-vorschlag')) return antwort([]);
            if (url === '/api/kunden/7') return antwort({ id: 7, name: 'Max Mustermann', kundennummer: '10007', kundenEmails: [] });
            if (url.startsWith('/api/kunden?')) return antwort([kunde]);
            if (url.startsWith('/api/projekte/naechste-auftragsnummer')) return antwort({ prefix: '2026/10/', zaehler: 1 });
            if (url.startsWith('/api/projekte/auftragsnummer-verfuegbar')) return antwort({ verfuegbar: true });
            if (url === '/api/projekte' && init?.method === 'POST') return antwort({ id: 99 });
            return antwort({}, 404);
        }));
    });

    afterEach(() => {
        vi.unstubAllGlobals();
    });

    it('zeigt beim Übernehmen den Hinweis, dass die Anfrage in das Projekt übergeht', async () => {
        zeige();
        await userEvent.click(await screen.findByText('Geländer Musterstraße'));

        expect(screen.getByText(/Nach dem Anlegen gehört die Anfrage zum Projekt/)).toBeInTheDocument();
    });

    it('schickt die gewählte Anfrage beim Übernehmen mit', async () => {
        const { onSuccess } = zeige();
        await userEvent.click(await screen.findByText('Geländer Musterstraße'));
        await screen.findByText('(10007)');

        await userEvent.click(screen.getByRole('button', { name: 'Projekt speichern' }));

        await waitFor(() => expect(onSuccess).toHaveBeenCalledWith(99));
        expect(postBody().anfrageIds).toEqual([42]);
    });

    it('übernimmt die Anfrage nicht mehr, wenn danach auf „Ohne Anfrage“ gewechselt wird', async () => {
        const { onSuccess } = zeige();
        await userEvent.click(await screen.findByText('Geländer Musterstraße'));
        await screen.findByText('(10007)');

        await userEvent.click(screen.getByRole('button', { name: /Ohne Anfrage/ }));

        // Alles aus der Anfrage ist wieder leer: kein Hinweis, kein Kunde, kein Bauvorhaben.
        expect(screen.queryByText(/Basierend auf Anfrage/)).not.toBeInTheDocument();
        expect(screen.getByText('Kein Kunde ausgewählt')).toBeInTheDocument();
        expect(screen.getByPlaceholderText('z.B. Neubau Einfamilienhaus')).toHaveValue('');

        await userEvent.type(screen.getByPlaceholderText('z.B. Neubau Einfamilienhaus'), 'Carport Musterweg');
        await userEvent.click(screen.getByRole('button', { name: /Kunde auswählen/ }));
        await userEvent.click(await screen.findByText('Erika Musterfrau'));
        await userEvent.click(screen.getByRole('button', { name: 'Projekt speichern' }));

        await waitFor(() => expect(onSuccess).toHaveBeenCalledWith(99));
        const body = postBody();
        expect(body).not.toHaveProperty('anfrageIds');
        expect(body.bauvorhaben).toBe('Carport Musterweg');
        expect(body.kundenId).toBe(8);
    });
});

describe('ProjektErstellenModal – Auftragsnummer', () => {
    let vorschlag: (url: string) => unknown;

    beforeEach(() => {
        vorschlag = () => ({ auftragsnummer: '2026/10/00001', prefix: '2026/10/', zaehler: 1 });
        vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
            const url = String(input);
            if (url.startsWith('/api/anfragen?')) return antwort([]);
            if (url.startsWith('/api/kunden?')) return antwort([kunde]);
            if (url.startsWith('/api/projekte/naechste-auftragsnummer')) return antwort(vorschlag(url));
            if (url.startsWith('/api/projekte/auftragsnummer-verfuegbar')) return antwort({ verfuegbar: !url.includes('VERGEBEN') });
            if (url === '/api/projekte' && init?.method === 'POST') return antwort({ id: 99 });
            if (url === '/api/projekte/5' && init?.method === 'PUT') return antwort({ id: 5 });
            return antwort({}, 404);
        }));
    });

    afterEach(() => vi.unstubAllGlobals());

    const projekt = (auftragsnummer: string) => ({
        id: 5, bauvorhaben: 'Carport Musterweg', kunde: kunde.name, kundennummer: kunde.kundennummer,
        kundenId: 8, auftragsnummer, projektArt: 'PAUSCHAL' as const,
    });

    async function bearbeiteUndSpeichere(auftragsnummer: string) {
        const onSuccess = vi.fn();
        render(<ProjektErstellenModal isOpen onClose={vi.fn()} onSuccess={onSuccess} editProjekt={projekt(auftragsnummer)} />);
        await userEvent.click(screen.getByRole('button', { name: 'Änderungen speichern' }));
        await waitFor(() => expect(onSuccess).toHaveBeenCalledWith(5));
        const put = vi.mocked(fetch).mock.calls.find(([, init]) => (init as RequestInit | undefined)?.method === 'PUT')!;
        return JSON.parse((put[1] as RequestInit).body as string) as Record<string, unknown>;
    }

    it.each(['A-2026-1042-2', '43', '2026/11/123', '2026/11/09600'])(
        'schickt beim Bearbeiten die bestehende Nummer %s unverändert und lädt keine neue', async (nummer) => {
            const body = await bearbeiteUndSpeichere(nummer);
            expect(body.auftragsnummer).toBe(nummer);
            expect(body).not.toHaveProperty('auftragsnummerAutomatisch');
            expect(vi.mocked(fetch).mock.calls.some(([url]) => String(url).includes('naechste-auftragsnummer'))).toBe(false);
        });

    it('zeigt beim Bearbeiten eine Nummer in fremdem Format vollständig an', () => {
        render(<ProjektErstellenModal isOpen onClose={vi.fn()} onSuccess={vi.fn()} editProjekt={projekt('A-2026-1042-2')} />);
        expect(screen.getByText('A-2026-1042-2')).toBeInTheDocument();
        expect(screen.queryByText('wird beim Speichern vergeben')).not.toBeInTheDocument();
    });

    async function neuesProjekt() {
        const { onSuccess } = zeige();
        await userEvent.click(screen.getByRole('button', { name: /Ohne Anfrage/ }));
        await userEvent.type(screen.getByPlaceholderText('z.B. Neubau Einfamilienhaus'), 'Carport');
        return onSuccess;
    }
    async function waehleKunde() {
        await userEvent.click(screen.getByRole('button', { name: /Kunde auswählen/ }));
        await userEvent.click(await screen.findByText('Erika Musterfrau'));
    }

    it('zeigt bei eigenem Muster die ganze Nummer als Vorschau und lässt den Server vergeben', async () => {
        vorschlag = (url) => url.includes('kundeId=8')
            ? { auftragsnummer: '2026-10008-2', prefix: '', zaehler: 0, kundenLogik: false, eigenesMuster: true, hinweis: null }
            : { auftragsnummer: '', prefix: '', zaehler: 0, kundenLogik: false, eigenesMuster: true, hinweis: 'Bitte zuerst einen Kunden auswählen.' };
        const onSuccess = await neuesProjekt();
        expect(await screen.findByText('Bitte zuerst einen Kunden auswählen.')).toBeInTheDocument();

        await waehleKunde();
        expect(await screen.findByText('2026-10008-2')).toBeInTheDocument();
        expect(screen.getByText('wird beim Speichern vergeben')).toBeInTheDocument();

        await userEvent.click(screen.getByRole('button', { name: 'Projekt speichern' }));
        await waitFor(() => expect(onSuccess).toHaveBeenCalledWith(99));
        expect(postBody()).toMatchObject({ auftragsnummerAutomatisch: true });
        expect(vi.mocked(fetch).mock.calls.some(([url]) => String(url).includes('auftragsnummer-verfuegbar'))).toBe(false);
    });

    it('nimmt bei eigenem Muster auf Wunsch eine frei getippte Nummer und prüft sie', async () => {
        vorschlag = () => ({ auftragsnummer: '2026-0043', prefix: '', zaehler: 0, kundenLogik: false, eigenesMuster: true, hinweis: null });
        const onSuccess = await neuesProjekt();
        await waehleKunde();
        await screen.findByText('2026-0043');
        await userEvent.click(screen.getByRole('checkbox', { name: 'Auftragsnummer manuell vergeben' }));

        const feld = screen.getByRole('textbox', { name: 'Auftragsnummer' });
        await userEvent.clear(feld);
        await userEvent.type(feld, 'VERGEBEN-1');
        await userEvent.tab();
        expect(await screen.findByText('Diese Auftragsnummer ist bereits vergeben.')).toBeInTheDocument();

        await userEvent.clear(feld);
        await userEvent.type(feld, 'Sonder-7');
        await userEvent.click(screen.getByRole('button', { name: 'Projekt speichern' }));
        await waitFor(() => expect(onSuccess).toHaveBeenCalledWith(99));
        expect(postBody()).toMatchObject({ auftragsnummer: 'Sonder-7', auftragsnummerAutomatisch: false });
    });

    /** Hält die Antworten auf „nächste Auftragsnummer“ zurück, bis der Test sie freigibt. */
    function haltVorschlagZurueck() {
        const offen: (() => void)[] = [];
        const normal = vi.mocked(fetch).getMockImplementation()!;
        vi.mocked(fetch).mockImplementation(async (input, init) => {
            if (String(input).startsWith('/api/projekte/naechste-auftragsnummer')) {
                await new Promise<void>((fertig) => { offen.push(fertig); });
            }
            return normal(input, init);
        });
        return () => act(async () => { offen.splice(0).forEach((fertig) => fertig()); });
    }
    const manuellHaken = () => screen.getByRole('checkbox', { name: 'Auftragsnummer manuell vergeben' });

    it('sperrt „manuell“ bis zur ersten Antwort und zeigt dann bei eigenem Muster gleich das freie Feld', async () => {
        vorschlag = () => ({ auftragsnummer: '2026-0043', prefix: '', zaehler: 0, kundenLogik: false, eigenesMuster: true, hinweis: null });
        const freigeben = haltVorschlagZurueck();
        await neuesProjekt();
        expect(manuellHaken()).toBeDisabled();
        expect(manuellHaken()).toHaveAccessibleDescription('Nummer wird geladen …');

        await freigeben();
        expect(manuellHaken()).toBeEnabled();
        expect(screen.queryByText('Nummer wird geladen …')).not.toBeInTheDocument();
        await userEvent.click(manuellHaken());
        expect(screen.getByRole('textbox', { name: 'Auftragsnummer' })).toHaveValue('2026-0043');
        expect(screen.queryByLabelText('Jahr der Auftragsnummer')).not.toBeInTheDocument();
    });

    it('behält die von Hand getippte Zahl, wenn der Vorschlag zum Kunden erst danach ankommt', async () => {
        await neuesProjekt();
        await waitFor(() => expect(manuellHaken()).toBeEnabled());
        const freigeben = haltVorschlagZurueck();
        await waehleKunde();
        await userEvent.click(manuellHaken());
        const feld = screen.getByPlaceholderText('00001');
        await userEvent.clear(feld);
        await userEvent.type(feld, '00777');
        await freigeben();
        expect(screen.getByPlaceholderText('00001')).toHaveValue('00777');
    });

    it('gibt „manuell“ nach einem Ladefehler frei', async () => {
        const normal = vi.mocked(fetch).getMockImplementation()!;
        vi.mocked(fetch).mockImplementation(async (input, init) => (
            String(input).startsWith('/api/projekte/naechste-auftragsnummer') ? antwort({}, 500) : normal(input, init)));
        await neuesProjekt();
        expect(await screen.findByText(/Die nächste Auftragsnummer konnte nicht geladen werden/)).toBeInTheDocument();
        expect(manuellHaken()).toBeEnabled();
    });

    it('sperrt „manuell“ beim Bearbeiten nie', () => {
        render(<ProjektErstellenModal isOpen onClose={vi.fn()} onSuccess={vi.fn()} editProjekt={projekt('A-2026-1042-2')} />);
        expect(manuellHaken()).toBeEnabled();
    });

    it('verhält sich ohne eigenes Muster wie bisher', async () => {
        const onSuccess = await neuesProjekt();
        await waehleKunde();
        await waitFor(() => expect(screen.getByPlaceholderText('00001')).toHaveValue('00001'));
        await userEvent.click(screen.getByRole('button', { name: 'Projekt speichern' }));
        await waitFor(() => expect(onSuccess).toHaveBeenCalledWith(99));
        const body = postBody();
        expect(body.auftragsnummer).toBe('2026/10/00001');
        expect(body).not.toHaveProperty('auftragsnummerAutomatisch');
    });
});
