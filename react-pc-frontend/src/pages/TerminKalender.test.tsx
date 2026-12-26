import { render, screen, fireEvent, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import TerminKalender from './TerminKalender';
const { toast } = vi.hoisted(() => ({ toast: { error: vi.fn(), success: vi.fn() } }));
vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ isAdmin: true, loading: false }) }));
vi.mock('../components/ui/toast', () => ({ useToast: () => toast }));
vi.mock('../components/ui/confirm-dialog', () => ({ useConfirm: () => vi.fn().mockResolvedValue(true) }));
vi.mock('../features/zeiterfassung/useZeiterfassungSichtbarkeit', () => ({ useZeiterfassungSichtbarkeit: () => true }));
const fetchMock = vi.fn();
beforeEach(() => { vi.clearAllMocks(); localStorage.clear(); fetchMock.mockResolvedValue({ ok: true, json: async () => [] }); vi.stubGlobal('fetch', fetchMock); });

/** Dummy-Termin (DSGVO: nur Mustermann-Daten). */
const termin = (teil: Partial<Record<string, unknown>> = {}) => ({
    id: 11, titel: 'Montage Treppe', beschreibung: null, datum: '2026-09-30', startZeit: '09:00:00', endeZeit: '11:00:00',
    ganztaegig: false, farbe: '#7c3aed', projektId: null, projektName: null, kundeId: null, kundeName: null,
    lieferantId: null, lieferantName: null, anfrageId: null, anfrageBetreff: null, erstellerId: 1, erstellerName: 'Max Mustermann',
    teilnehmer: [] as { id: number; name: string }[], darfBearbeiten: true, ...teil,
});

type Abwesenheit = { id: number; datum: string; typ: string; stunden: number; mitarbeiterId: number; mitarbeiterName: string } & Record<string, unknown>;

interface Stand {
    termine?: ReturnType<typeof termin>[];
    feiertage?: { datum: string; bezeichnung: string; halbTag?: boolean }[];
    abwesenheiten?: Abwesenheit[];
    kalender?: () => { ok: boolean; status?: number; json: () => Promise<unknown> };
    schreiben?: () => { ok: boolean; status?: number; json: () => Promise<unknown> };
}

function stubKalender(stand: Stand = {}) {
    fetchMock.mockImplementation(async (input: string, init?: RequestInit) => {
        if (init?.method && init.method !== 'GET') return stand.schreiben?.() ?? { ok: true, json: async () => ({ id: 11 }) };
        // Eigener Endpunkt unter /api/kalender: ohne diese Zeile bekäme er die Termine als Geburtstage.
        if (input.startsWith('/api/kalender/geburtstage')) return { ok: true, json: async () => [] };
        if (input.startsWith('/api/kalender')) return stand.kalender?.() ?? { ok: true, json: async () => stand.termine ?? [] };
        if (input.startsWith('/api/zeiterfassung/feiertage')) {
            const jahr = new URL(input, 'http://localhost').searchParams.get('jahr');
            return { ok: true, json: async () => (stand.feiertage ?? []).filter(f => f.datum.startsWith(`${jahr}-`)) };
        }
        if (input.startsWith('/api/abwesenheit/team')) return { ok: true, json: async () => stand.abwesenheiten ?? [] };
        if (input === '/api/mitarbeiter') return { ok: true, json: async () => [
            { id: 1, vorname: 'Max', nachname: 'Mustermann', aktiv: true },
            { id: 2, vorname: 'Erika', nachname: 'Musterfrau', aktiv: true },
        ] };
        return { ok: true, json: async () => [] };
    });
}

const zeigeAm = (datum: string) => render(<MemoryRouter initialEntries={[`/kalender?date=${datum}`]}><TerminKalender /></MemoryRouter>);
const kalenderAbrufe = () => fetchMock.mock.calls.map(([url]) => String(url)).filter(url => url.startsWith('/api/kalender?'));
const schreibAufrufe = () => fetchMock.mock.calls.filter(([, init]) => init?.method && init.method !== 'GET');
const ansicht = (name: 'Monat' | 'Woche' | 'Tag') => fireEvent.click(screen.getByRole('radio', { name }));

/** Termin anklicken, im Seitenpanel „Bearbeiten“ – öffnet den Termin-Dialog. */
async function bearbeite(titel: RegExp) {
    fireEvent.click(await screen.findByRole('button', { name: titel }));
    fireEvent.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Bearbeiten' }));
    return screen.getByRole('dialog', { name: 'Termin bearbeiten' });
}

describe('Terminuhrzeiten im eigenen Eingabefeld', () => {
    it('bewahrt ungültige Entwürfe und sendet erst vollständige Uhrzeiten', async () => {
        stubKalender();
        render(<MemoryRouter><TerminKalender /></MemoryRouter>);
        fireEvent.click(await screen.findByRole('button', { name: 'Neuer Termin' }));
        fireEvent.change(screen.getByLabelText(/Titel/), { target: { value: 'Testtermin' } });
        const von = screen.getByRole('textbox', { name: 'Von' });
        const bis = screen.getByRole('textbox', { name: 'Bis' });
        fireEvent.change(von, { target: { value: '25:99' } });
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(von).toHaveValue('25:99');
        expect(schreibAufrufe()).toHaveLength(0);
        expect(toast.error).toHaveBeenCalled();
        fireEvent.change(von, { target: { value: '09:05' } });
        fireEvent.change(bis, { target: { value: '' } });
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        expect(schreibAufrufe()).toHaveLength(0);
        fireEvent.change(bis, { target: { value: '10:15' } });
        fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(schreibAufrufe()).toHaveLength(1));
        expect(JSON.parse(schreibAufrufe()[0][1].body)).toMatchObject({ startZeit: '09:05:00', endeZeit: '10:15:00' });
        await waitFor(() => expect(toast.success).toHaveBeenCalledWith('Termin gespeichert.'));
        // Nach dem Speichern: Dialog zu, Kalender neu geladen.
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    });
});

describe('Team-Abwesenheiten ohne Einblick (#268)', () => {
    it('zeigt „ABWESEND" als neutrales „Abwesend" statt auf Urlaub zurückzufallen, ohne Notiz', async () => {
        stubKalender({ abwesenheiten: [{ id: 7, datum: '2026-10-15', typ: 'ABWESEND', stunden: 8, mitarbeiterId: 3, mitarbeiterName: 'Max Mustermann',
            zeitraumVon: '2026-10-15', zeitraumBis: '2026-10-16', tageImBlock: 2, notiz: null }] });
        zeigeAm('2026-10-15');
        ansicht('Monat');
        const balken = await screen.findByRole('button', { name: 'Max Mustermann, Abwesend, 15.10.2026 – 16.10.2026' });
        // Neutrales Slate wie Krankheit, nicht das Urlaubs-Blau.
        expect(balken).toHaveStyle({ borderLeftColor: '#64748b' });
        fireEvent.click(balken);
        const panel = screen.getByRole('dialog', { name: 'Abwesend' });
        expect(panel).toHaveTextContent('15.10.2026 – 16.10.2026');
        expect(screen.getByRole('button', { name: 'Abwesend', pressed: true })).toBeInTheDocument();
    });
});

describe('Sichtbarer Zeitraum (#267)', () => {
    it('lädt in Tag, Woche und Monat genau den sichtbaren Zeitraum – auch über die Monatsgrenze', async () => {
        stubKalender();
        zeigeAm('2026-09-30');
        await waitFor(() => expect(kalenderAbrufe()).toContain('/api/kalender?von=2026-09-30&bis=2026-09-30'));
        expect(screen.getByRole('heading', { name: 'Mittwoch, 30. September 2026' })).toBeInTheDocument();

        ansicht('Woche');
        await waitFor(() => expect(kalenderAbrufe()).toContain('/api/kalender?von=2026-09-28&bis=2026-10-04'));

        fireEvent.click(await screen.findByRole('button', { name: 'Nächste Woche' }));
        await waitFor(() => expect(kalenderAbrufe()).toContain('/api/kalender?von=2026-10-05&bis=2026-10-11'));
        expect(screen.getByRole('heading', { name: 'KW 41 05.10. – 11.10.2026' })).toBeInTheDocument();

        ansicht('Monat');
        await waitFor(() => expect(kalenderAbrufe()).toContain('/api/kalender?von=2026-09-28&bis=2026-11-01'));
        expect(screen.getByRole('heading', { name: 'Oktober 2026' })).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Nächster Monat' }));
        await waitFor(() => expect(kalenderAbrufe()).toContain('/api/kalender?von=2026-10-26&bis=2026-12-06'));
        expect(kalenderAbrufe().some(url => url.includes('jahr='))).toBe(false);
    });

    it('lädt am Jahreswechsel die Feiertage beider Jahre', async () => {
        stubKalender({ feiertage: [{ datum: '2027-01-01', bezeichnung: 'Neujahr' }] });
        zeigeAm('2026-12-30');
        ansicht('Woche');
        await waitFor(() => expect(kalenderAbrufe()).toContain('/api/kalender?von=2026-12-28&bis=2027-01-03'));
        const feiertagAbrufe = fetchMock.mock.calls.map(([url]) => String(url)).filter(url => url.startsWith('/api/zeiterfassung/feiertage'));
        expect(feiertagAbrufe).toEqual(expect.arrayContaining(['/api/zeiterfassung/feiertage?jahr=2026', '/api/zeiterfassung/feiertage?jahr=2027']));
        expect(await screen.findByText('Neujahr')).toBeInTheDocument();
    });

    it('zeigt einen Ladefehler sichtbar mit der Meldung vom Server', async () => {
        stubKalender({ kalender: () => ({ ok: false, status: 400, json: async () => ({ status: 400, message: 'Der Zeitraum darf höchstens 100 Tage umfassen.' }) }) });
        zeigeAm('2026-09-30');
        expect(await screen.findByRole('alert')).toHaveTextContent('Der Zeitraum darf höchstens 100 Tage umfassen.');
        expect(toast.error).toHaveBeenCalledWith('Der Zeitraum darf höchstens 100 Tage umfassen.');
        expect(screen.getByRole('button', { name: /Erneut versuchen/ })).toBeInTheDocument();
    });

    it('zeigt den Leer-Zustand, wenn im Zeitraum nichts steht', async () => {
        stubKalender();
        zeigeAm('2026-09-30');
        expect(await screen.findByText('Keine Einträge in diesem Zeitraum.')).toBeInTheDocument();
    });
});

describe('Feiertage und Abwesenheiten öffnen ihr Seitenpanel', () => {
    it('zeigt Details statt eines Termin-Dialogs und legt nichts an', async () => {
        stubKalender({
            feiertage: [{ datum: '2026-10-03', bezeichnung: 'Tag der Deutschen Einheit' }],
            abwesenheiten: [{ id: 5, datum: '2026-10-01', typ: 'URLAUB', stunden: 8, mitarbeiterId: 2, mitarbeiterName: 'Erika Musterfrau',
                zeitraumVon: '2026-10-01', zeitraumBis: '2026-10-02', tageImBlock: 2, urlaubsantragId: 4, antragStatus: 'GENEHMIGT', notiz: 'Familienfeier' }],
        });
        zeigeAm('2026-10-01');
        ansicht('Woche');

        fireEvent.click(await screen.findByRole('button', { name: 'Tag der Deutschen Einheit, Feiertag, 03.10.2026' }));
        expect(screen.getByRole('dialog', { name: 'Tag der Deutschen Einheit' })).toHaveTextContent('Ganzer Tag frei');
        fireEvent.keyDown(document, { key: 'Escape' });

        fireEvent.click(screen.getByRole('button', { name: 'Erika Musterfrau, Urlaub, 01.10.2026 – 02.10.2026' }));
        const panel = screen.getByRole('dialog', { name: 'Urlaub' });
        expect(panel).toHaveTextContent('2 Tage');
        expect(panel).toHaveTextContent('Familienfeier');
        expect(schreibAufrufe()).toHaveLength(0);
    });

    it('Legende blendet Urlaub aus und wieder ein', async () => {
        stubKalender({ abwesenheiten: [{ id: 5, datum: '2026-10-01', typ: 'URLAUB', stunden: 8, mitarbeiterId: 2, mitarbeiterName: 'Erika Musterfrau' }] });
        zeigeAm('2026-10-01');
        expect(await screen.findByRole('button', { name: /Erika Musterfrau, Urlaub/ })).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Urlaub', pressed: true }));
        expect(screen.queryByRole('button', { name: /Erika Musterfrau, Urlaub/ })).not.toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Urlaub', pressed: false }));
        expect(screen.getByRole('button', { name: /Erika Musterfrau, Urlaub/ })).toBeInTheDocument();
    });
});

describe('Termin-Dialog (#267)', () => {
    beforeEach(() => localStorage.setItem('frontendUserSelection', JSON.stringify({ mitarbeiterId: 1 })));

    it('sendet beim Entfernen aller Teilnehmer eine leere Liste und keinen Ersteller', async () => {
        stubKalender({ termine: [termin({ teilnehmer: [{ id: 1, name: 'Max Mustermann' }] })] });
        zeigeAm('2026-09-30');
        const dialog = await bearbeite(/Montage Treppe/);
        const max = await within(dialog).findByRole('checkbox', { name: 'Max Mustermann' });
        expect(max).toBeChecked();
        fireEvent.click(max);
        expect(within(dialog).getByText('Keine Teilnehmer ausgewählt')).toBeInTheDocument();
        fireEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));

        await waitFor(() => expect(schreibAufrufe()).toHaveLength(1));
        const [url, init] = schreibAufrufe()[0];
        expect(url).toBe('/api/kalender/11');
        expect(init.method).toBe('PUT');
        const body = JSON.parse(init.body);
        expect(body.teilnehmerIds).toEqual([]);
        expect(body).not.toHaveProperty('erstellerId');
        expect(body).not.toHaveProperty('mitarbeiterId');
        await waitFor(() => expect(toast.success).toHaveBeenCalledWith('Termin gespeichert.'));
    });

    it('Abbrechen beim Bearbeiten öffnet wieder das Seitenpanel des Termins', async () => {
        stubKalender({ termine: [termin()] });
        zeigeAm('2026-09-30');
        const dialog = await bearbeite(/Montage Treppe/);
        fireEvent.click(within(dialog).getByRole('button', { name: 'Abbrechen' }));
        expect(screen.queryByRole('dialog', { name: 'Termin bearbeiten' })).not.toBeInTheDocument();
        expect(screen.getByRole('dialog', { name: 'Montage Treppe' })).toBeInTheDocument();
    });

    it('wählt den eigenen Benutzer nur bei neuen Terminen vor', async () => {
        stubKalender({ termine: [termin()] });
        zeigeAm('2026-09-30');
        const dialog = await bearbeite(/Montage Treppe/);
        expect(await within(dialog).findByRole('checkbox', { name: 'Max Mustermann' })).not.toBeChecked();
        fireEvent.click(within(dialog).getByRole('button', { name: 'Abbrechen' }));

        fireEvent.click(screen.getByRole('button', { name: 'Neuer Termin' }));
        expect(await within(screen.getByRole('dialog', { name: 'Neuer Termin' })).findByRole('checkbox', { name: 'Max Mustermann' })).toBeChecked();
    });

    it('zeigt fremde Termine nur lesend im Seitenpanel', async () => {
        stubKalender({ termine: [termin({ darfBearbeiten: false, erstellerName: 'Erika Musterfrau' })] });
        zeigeAm('2026-09-30');
        fireEvent.click(await screen.findByRole('button', { name: /Montage Treppe/ }));
        const panel = screen.getByRole('dialog', { name: 'Montage Treppe' });
        expect(panel).toHaveTextContent('Diesen Termin können nur der Ersteller, die Teilnehmer und Admins ändern.');
        expect(panel).toHaveTextContent('Erika Musterfrau');
        expect(within(panel).queryByRole('button', { name: 'Bearbeiten' })).not.toBeInTheDocument();
        expect(within(panel).queryByRole('button', { name: 'Löschen' })).not.toBeInTheDocument();
        expect(schreibAufrufe()).toHaveLength(0);
    });

    it('zeigt die 403-Meldung vom Server und lässt den Dialog offen', async () => {
        stubKalender({
            termine: [termin()],
            schreiben: () => ({ ok: false, status: 403, json: async () => ({ status: 403, message: 'Diesen Termin können nur der Ersteller, die Teilnehmer und Admins ändern.' }) }),
        });
        zeigeAm('2026-09-30');
        const dialog = await bearbeite(/Montage Treppe/);
        fireEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Diesen Termin können nur der Ersteller, die Teilnehmer und Admins ändern.'));
        expect(screen.getByRole('dialog', { name: 'Termin bearbeiten' })).toBeInTheDocument();
    });

    it('sperrt Speichern, wenn das Ende vor dem Beginn liegt', async () => {
        stubKalender();
        zeigeAm('2026-09-30');
        fireEvent.click(await screen.findByRole('button', { name: 'Neuer Termin' }));
        fireEvent.change(screen.getByLabelText(/Titel/), { target: { value: 'Aufmaß' } });
        fireEvent.change(screen.getByRole('textbox', { name: 'Von' }), { target: { value: '10:00' } });
        fireEvent.change(screen.getByRole('textbox', { name: 'Bis' }), { target: { value: '09:00' } });
        expect(screen.getByText('Das Ende liegt vor dem Beginn.')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeDisabled();
        fireEvent.change(screen.getByRole('textbox', { name: 'Bis' }), { target: { value: '10:30' } });
        expect(screen.queryByText('Das Ende liegt vor dem Beginn.')).not.toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Speichern' })).toBeEnabled();
    });

    it('bietet keine rote oder pinke Farbe mehr an', async () => {
        stubKalender();
        zeigeAm('2026-09-30');
        fireEvent.click(await screen.findByRole('button', { name: 'Neuer Termin' }));
        const farben = within(screen.getByRole('group', { name: 'Farbe' })).getAllByRole('button').map(b => b.getAttribute('aria-label'));
        expect(farben).toEqual(['Violett', 'Blau', 'Türkis', 'Grün', 'Gelb', 'Orange']);
        expect(screen.getByRole('button', { name: 'Violett', pressed: true })).toBeInTheDocument();
    });
});

describe('Sprung zu Monat und Jahr', () => {
    it('springt in der Monatsansicht in Monat und Jahr', async () => {
        stubKalender();
        zeigeAm('2026-10-14');
        ansicht('Monat');
        fireEvent.click(await screen.findByRole('button', { name: /Oktober 2026/ }));
        fireEvent.click(screen.getByRole('button', { name: 'Nächstes Jahr' }));
        fireEvent.click(screen.getByRole('button', { name: 'Februar' }));
        expect(screen.getByRole('heading', { name: /Februar 2027/ })).toBeInTheDocument();
        await waitFor(() => expect(kalenderAbrufe()).toContain('/api/kalender?von=2027-02-01&bis=2027-02-28'));
    });

    it('springt in der Woche auf den 1. des Monats und bleibt in der Wochenansicht', async () => {
        stubKalender();
        zeigeAm('2026-09-30');
        ansicht('Woche');
        fireEvent.click(await screen.findByRole('button', { name: /KW 40/ }));
        fireEvent.click(screen.getByRole('button', { name: 'Februar' }));
        expect(screen.getByRole('heading', { name: /KW 5 26\.01\. – 01\.02\.2026/ })).toBeInTheDocument();
        expect(screen.getByRole('radio', { name: 'Woche' })).toBeChecked();
    });

    it('springt in der Tagesansicht auf den 1. des Monats', async () => {
        stubKalender();
        zeigeAm('2026-09-30');
        fireEvent.click(await screen.findByRole('button', { name: /Mittwoch, 30\. September 2026/ }));
        fireEvent.click(screen.getByRole('button', { name: 'Mai' }));
        expect(screen.getByRole('heading', { name: /Freitag, 1\. Mai 2026/ })).toBeInTheDocument();
    });
});

describe('Darstellung (#267)', () => {
    it('zeigt alte rote Termine in Violett', async () => {
        stubKalender({ termine: [termin({ farbe: '#dc2626' })] });
        zeigeAm('2026-09-30');
        const knopf = await screen.findByRole('button', { name: /Montage Treppe/ });
        expect(knopf).toHaveStyle({ borderLeftColor: '#7c3aed' });
    });

    it('„+N weitere“ ist ein Knopf und öffnet die Tagesansicht mit allen Einträgen', async () => {
        const termine = [1, 2, 3].map(i => termin({ id: i, titel: `Termin ${i}`, startZeit: `0${i + 6}:00:00`, endeZeit: `0${i + 7}:00:00`, datum: '2026-10-14' }));
        stubKalender({
            termine,
            abwesenheiten: [1, 2].map(i => ({ id: i, datum: '2026-10-14', typ: 'URLAUB', stunden: 8, mitarbeiterId: i, mitarbeiterName: `Max Mustermann ${i}` })),
        });
        zeigeAm('2026-10-14');
        ansicht('Monat');
        // Zwei Balkenspuren und ein Termin passen in die Zelle, zwei Termine rutschen in „weitere“.
        const weitere = await screen.findByRole('button', { name: '+2 weitere' });
        expect(screen.getByRole('button', { name: /Termin 1/ })).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /Termin 3/ })).not.toBeInTheDocument();
        fireEvent.click(weitere);
        expect(await screen.findByRole('heading', { name: 'Mittwoch, 14. Oktober 2026' })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /Termin 3/ })).toBeInTheDocument();
        expect(screen.getByRole('button', { name: /Max Mustermann 2, Urlaub/ })).toBeInTheDocument();
        expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    });

    it('erweitert das Stundenraster für frühe und späte Termine', async () => {
        stubKalender({ termine: [termin({ startZeit: '05:30:00', endeZeit: '06:00:00' }), termin({ id: 12, titel: 'Abendtermin', startZeit: '20:00:00', endeZeit: '21:30:00' })] });
        zeigeAm('2026-09-30');
        expect(await screen.findByText('05:00')).toBeInTheDocument();
        expect(screen.getByText('21:00')).toBeInTheDocument();
        expect(document.querySelector('[data-datum="2026-09-30"]')).toHaveAttribute('aria-hidden', 'true');
        expect(screen.queryByText('04:00')).not.toBeInTheDocument();
    });

    it('Klick auf freie Fläche eines Tages legt dort einen Termin an', async () => {
        stubKalender();
        zeigeAm('2026-10-14');
        ansicht('Monat');
        await screen.findByText('Keine Einträge in diesem Zeitraum.');
        const flaeche = document.querySelector('[data-datum="2026-10-20"]')!;
        // Nur für die Maus; per Tastatur legt „Neuer Termin“ an.
        expect(flaeche).toHaveAttribute('aria-hidden', 'true');
        fireEvent.click(flaeche);
        expect(screen.getByRole('dialog', { name: 'Neuer Termin' })).toHaveTextContent('Dienstag, 20. Oktober 2026');
    });
});
