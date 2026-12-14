import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { EintragDetail } from './EintragDetail';
import type { AbwesenheitBlock, DetailEintrag, Termin } from './kalenderTypen';

const { toast, bestaetigen, sichtbarkeit } = vi.hoisted(() => ({
    toast: { error: vi.fn(), success: vi.fn() },
    bestaetigen: vi.fn(),
    sichtbarkeit: { wert: true as boolean | null },
}));
vi.mock('../../components/ui/toast', () => ({ useToast: () => toast }));
vi.mock('../../components/ui/confirm-dialog', () => ({ useConfirm: () => bestaetigen }));
vi.mock('../zeiterfassung/useZeiterfassungSichtbarkeit', () => ({ useZeiterfassungSichtbarkeit: () => sichtbarkeit.wert }));

const fetchMock = vi.fn();
beforeEach(() => {
    vi.clearAllMocks();
    sichtbarkeit.wert = true;
    bestaetigen.mockResolvedValue(true);
    fetchMock.mockResolvedValue({ ok: true, json: async () => ({}) });
    vi.stubGlobal('fetch', fetchMock);
});

/** Dummy-Daten (DSGVO): nur Mustermann-Namen. */
const termin = (teil: Partial<Termin> = {}): Termin => ({
    id: 11, titel: 'Montage Treppe', beschreibung: 'Treppe mit Podest\nGerüst steht', datum: '2026-12-15',
    startZeit: '09:00:00', endeZeit: '11:30:00', ganztaegig: false, farbe: '#2563eb',
    projektId: 7, projektName: 'Treppe Musterstraße', kundeId: 8, kundeName: 'Max Mustermann', lieferantId: null, lieferantName: null,
    anfrageId: 9, anfrageBetreff: 'Geländer Anfrage', erstellerId: 1, erstellerName: 'Erika Musterfrau',
    teilnehmer: [{ id: 1, name: 'Max Mustermann' }, { id: 2, name: 'Erika Musterfrau' }], darfBearbeiten: true, ...teil,
});

const urlaub = (teil: Partial<AbwesenheitBlock> = {}): AbwesenheitBlock => ({
    key: 'u', art: 'URLAUB', mitarbeiterId: 3, mitarbeiterName: 'Max Mustermann', von: '2026-12-22', bis: '2027-01-02', tage: 7,
    urlaubsantragId: 5, antragStatus: 'GENEHMIGT', notiz: 'Skiurlaub', ...teil,
});

function zeige(eintrag: DetailEintrag, handler: Partial<{ onBearbeiten: (t: Termin) => void; onGeloescht: () => void; onSchliessen: () => void }> = {}) {
    const props = { onBearbeiten: vi.fn(), onGeloescht: vi.fn(), onSchliessen: vi.fn(), ...handler };
    render(<MemoryRouter><EintragDetail eintrag={eintrag} {...props} /></MemoryRouter>);
    return props;
}

describe('Termin im Seitenpanel', () => {
    it('zeigt Datum, Uhrzeit, Beschreibung, Teilnehmer, Ersteller und Links', () => {
        zeige({ art: 'TERMIN', termin: termin() });
        const panel = screen.getByRole('dialog', { name: 'Montage Treppe' });
        expect(panel).toHaveTextContent('Dienstag, 15. Dezember 2026');
        expect(panel).toHaveTextContent('09:00 – 11:30 Uhr');
        expect(panel).toHaveTextContent('Gerüst steht');
        expect(panel).toHaveTextContent('Erika Musterfrau');
        expect(within(panel).getByText('Max Mustermann', { selector: 'li' })).toBeInTheDocument();
        expect(within(panel).getByRole('link', { name: /Treppe Musterstraße/ })).toHaveAttribute('href', '/projekte?projektId=7');
        expect(within(panel).getByRole('link', { name: /Max Mustermann/ })).toHaveAttribute('href', '/kunden?kundeId=8');
        expect(within(panel).getByRole('link', { name: /Geländer Anfrage/ })).toHaveAttribute('href', '/anfragen?anfrageId=9');
        expect(within(panel).queryByRole('link', { name: /Lieferant/ })).not.toBeInTheDocument();
    });

    it('zeigt „Ganztägig“ ohne Uhrzeit', () => {
        zeige({ art: 'TERMIN', termin: termin({ ganztaegig: true, startZeit: null, endeZeit: null }) });
        expect(screen.getByRole('dialog')).toHaveTextContent('Ganztägig');
    });

    it('bietet mit Recht Bearbeiten und Löschen an; Löschen fragt nach und meldet sich', async () => {
        const props = zeige({ art: 'TERMIN', termin: termin() });
        fireEvent.click(screen.getByRole('button', { name: 'Bearbeiten' }));
        expect(props.onBearbeiten).toHaveBeenCalledWith(expect.objectContaining({ id: 11 }));

        fireEvent.click(screen.getByRole('button', { name: 'Löschen' }));
        await waitFor(() => expect(fetchMock).toHaveBeenCalledWith('/api/kalender/11', { method: 'DELETE' }));
        expect(bestaetigen).toHaveBeenCalledWith(expect.objectContaining({ variant: 'danger', confirmLabel: 'Termin löschen' }));
        await waitFor(() => expect(props.onGeloescht).toHaveBeenCalled());
        expect(toast.success).toHaveBeenCalledWith('Termin „Montage Treppe“ gelöscht.');
    });

    it('löscht nichts, wenn die Rückfrage abgebrochen wird, und meldet Serverfehler', async () => {
        bestaetigen.mockResolvedValueOnce(false);
        const props = zeige({ art: 'TERMIN', termin: termin() });
        fireEvent.click(screen.getByRole('button', { name: 'Löschen' }));
        await waitFor(() => expect(bestaetigen).toHaveBeenCalled());
        expect(fetchMock).not.toHaveBeenCalled();

        fetchMock.mockResolvedValueOnce({ ok: false, status: 403, json: async () => ({ message: 'Keine Berechtigung.' }) });
        fireEvent.click(screen.getByRole('button', { name: 'Löschen' }));
        await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Keine Berechtigung.'));
        expect(props.onGeloescht).not.toHaveBeenCalled();
    });

    it('ohne Recht nur lesen, mit Hinweis', () => {
        zeige({ art: 'TERMIN', termin: termin({ darfBearbeiten: false }) });
        const panel = screen.getByRole('dialog');
        expect(panel).toHaveTextContent('Diesen Termin können nur der Ersteller, die Teilnehmer und Admins ändern.');
        expect(screen.queryByRole('button', { name: 'Bearbeiten' })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Löschen' })).not.toBeInTheDocument();
    });
});

describe('Abwesenheit im Seitenpanel', () => {
    it('Urlaub: Person, Zeitraum, Tage, Antrag, Notiz und Link zu den Urlaubsanträgen', () => {
        zeige({ art: 'URLAUB', block: urlaub() });
        const panel = screen.getByRole('dialog', { name: 'Urlaub' });
        expect(panel).toHaveTextContent('Max Mustermann');
        expect(panel).toHaveTextContent('22.12.2026 – 02.01.2027');
        expect(panel).toHaveTextContent('7 Tage');
        expect(panel).toHaveTextContent('genehmigt');
        expect(panel).toHaveTextContent('Skiurlaub');
        expect(within(panel).getByRole('link', { name: 'Urlaubsanträge öffnen' })).toHaveAttribute('href', '/urlaubsantraege');
    });

    it('ohne Recht auf die Zeiterfassung kein Link', () => {
        sichtbarkeit.wert = false;
        zeige({ art: 'URLAUB', block: urlaub() });
        expect(screen.queryByRole('link', { name: 'Urlaubsanträge öffnen' })).not.toBeInTheDocument();
    });

    it('übersetzt den Antrags-Status', () => {
        zeige({ art: 'URLAUB', block: urlaub({ antragStatus: 'OFFEN' }) });
        expect(screen.getByRole('dialog')).toHaveTextContent('beantragt');
    });

    it('Krankheit ohne Antrag: kein Antrag, kein Link, aber Notiz', () => {
        zeige({ art: 'KRANKHEIT', block: urlaub({ art: 'KRANKHEIT', urlaubsantragId: null, antragStatus: null, notiz: 'Attest liegt vor', tage: 1, bis: '2026-12-22' }) });
        const panel = screen.getByRole('dialog', { name: 'Krankheit' });
        expect(panel).toHaveTextContent('1 Tag');
        expect(panel).toHaveTextContent('Attest liegt vor');
        expect(panel).not.toHaveTextContent('Antrag');
        expect(screen.queryByRole('link')).not.toBeInTheDocument();
    });

    it('Abwesend: nur Person und Zeitraum', () => {
        zeige({ art: 'ABWESEND', block: urlaub({ art: 'ABWESEND', notiz: 'darf nicht erscheinen', antragStatus: null, urlaubsantragId: null }) });
        const panel = screen.getByRole('dialog', { name: 'Abwesend' });
        expect(panel).toHaveTextContent('Max Mustermann');
        expect(panel).toHaveTextContent('22.12.2026 – 02.01.2027');
        expect(panel).not.toHaveTextContent('darf nicht erscheinen');
        expect(panel).not.toHaveTextContent('7 Tage');
        expect(screen.queryByRole('link')).not.toBeInTheDocument();
    });
});

describe('Feiertag im Seitenpanel', () => {
    it('zeigt Name, Datum und ganzen oder halben Tag', () => {
        zeige({ art: 'FEIERTAG', feiertag: { datum: '2026-12-24', bezeichnung: 'Heiligabend', halbTag: true } });
        const panel = screen.getByRole('dialog', { name: 'Heiligabend' });
        expect(panel).toHaveTextContent('Donnerstag, 24. Dezember 2026');
        expect(panel).toHaveTextContent('Halber Tag frei');
    });

    it('ganzer Tag, wenn nichts anderes gesagt ist', () => {
        zeige({ art: 'FEIERTAG', feiertag: { datum: '2026-12-25', bezeichnung: '1. Weihnachtstag' } });
        expect(screen.getByRole('dialog')).toHaveTextContent('Ganzer Tag frei');
    });

    it('Escape schließt', () => {
        const props = zeige({ art: 'FEIERTAG', feiertag: { datum: '2026-12-25', bezeichnung: '1. Weihnachtstag' } });
        fireEvent.keyDown(document, { key: 'Escape' });
        expect(props.onSchliessen).toHaveBeenCalled();
    });
});
