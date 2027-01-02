import type { ComponentProps } from 'react';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent, { type UserEvent } from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ToastProvider } from '../ui/toast';
import { ConfirmProvider } from '../ui/confirm-dialog';
import DocumentEditor from './index';
import { DOKUMENT_MIT_STEUER } from './steuer/steuerTestHilfe';
import type { EmailComposeModal } from '../EmailComposeModal';
import { heuteIso } from '../../lib/datum';
import type { AusgangsGeschaeftsDokumentTyp } from '../../types';
import { kopfAktion } from './kopfleisteTestHilfe';

/**
 * E-Rechnung nur bei Rechnungen: Angebot, Auftragsbestätigung und Entwurf gehen
 * ohne Formatfenster raus, wenn es nichts zu fragen gibt. Nur Dummy-Daten (DSGVO).
 */

vi.mock('../../lib/scrollInDenBlick', () => ({ scrolleMittigInDenBlick: vi.fn() }));
vi.mock('../EmailComposeModal', () => ({
    EmailComposeModal: ({ isOpen, initialAttachments, anhangHinweis }: ComponentProps<typeof EmailComposeModal>) =>
        (isOpen ? <div data-testid="mailfenster">{initialAttachments?.map(a => a.name).join()}<p>{anhangHinweis}</p></div> : null),
}));

interface Lage {
    speichernFehler?: boolean;
    /** Status, mit dem das Speichern eines bestehenden Dokuments abgelehnt wird. */
    putFehler?: number;
    /** Der Server lehnt das PDF mit diesem Satz ab. */
    pdfFehler?: string;
    /** Hält das endgültige PDF zurück, bis der Test es freigibt. */
    pdfWartet?: Promise<void>;
}

function mockFetch(abweichung: Record<string, unknown>, { speichernFehler, putFehler, pdfFehler, pdfWartet }: Lage) {
    let stand: Record<string, unknown> = {
        id: 1, typ: 'ANGEBOT', dokumentNummer: 'AG-2026-0001', datum: heuteIso(), betreff: 'Geländer', betragNetto: 1000,
        htmlInhalt: '', positionenJson: JSON.stringify({ blocks: [], globalRabatt: 0 }),
        kundenName: 'Max Mustermann', kundenEmails: ['max.mustermann@example.com'],
        ...DOKUMENT_MIT_STEUER, gebucht: false, storniert: false, zahlungszielTage: 14, ...abweichung,
    };
    const json = (body: unknown, status = 200) => Promise.resolve(new Response(JSON.stringify(body), { status, headers: { 'content-type': 'application/json' } }));
    return vi.fn((url: string, init?: RequestInit) => {
        if (url === '/api/ausgangs-dokumente' && init?.method === 'POST' && speichernFehler) return json('Speichern geht nicht.', 500);
        if (url === '/api/ausgangs-dokumente/1' && init?.method === 'PUT' && putFehler) return json({ message: 'Das geht gerade nicht.' }, putFehler);
        if ((url === '/api/ausgangs-dokumente' && init?.method === 'POST') || (url === '/api/ausgangs-dokumente/1' && init?.method === 'PUT')) {
            stand = { ...stand, ...JSON.parse(init.body as string) };
            return json(stand);
        }
        if (url === '/api/ausgangs-dokumente/1') return json(stand);
        if (url === '/api/ausgangs-dokumente/1/pdf-speichern') return json({ dateiname: 'abc.pdf' });
        if (url === '/api/firma/umsatzsteuer') return json({ steuerart: 'REGEL', satz: 0.19, hinweis: null });
        if (url === '/api/email/template') return json({ subject: 'Betreff', body: '<p>Hallo</p>' });
        if (url === '/api/dokument-generator/pdf') {
            if (pdfFehler) return json({ message: pdfFehler }, 400);
            return (pdfWartet ?? Promise.resolve()).then(() => new Response('%PDF-1.4'));
        }
        if (url.startsWith('/api/dokument-generator/')) return Promise.resolve(new Response('%PDF-1.4'));
        if (url.startsWith('/api/formulare/templates/selection')) return json({ templateName: null });
        return json([]);
    });
}

let fetchMock: ReturnType<typeof mockFetch>;
let geladen: string[];

const anfragen = (methode: string, pfad: string) => fetchMock.mock.calls
    .filter(([url, init]) => url === pfad && (init?.method ?? 'GET') === methode);
const pdfAnfrage = () => JSON.parse(anfragen('POST', '/api/dokument-generator/pdf')[0][1]!.body as string) as {
    kopfdaten: { dokumentnummer: string }; layoutBlocks: Array<{ type: string }>;
};
const formatfenster = () => screen.queryByRole('dialog', { name: /PDF exportieren|per E-Mail senden/ });

async function starte(abweichung: Record<string, unknown> = {}, lage: Lage = {}, neuerTyp?: AusgangsGeschaeftsDokumentTyp): Promise<UserEvent> {
    fetchMock = mockFetch(abweichung, lage);
    vi.stubGlobal('fetch', fetchMock);
    render(
        <MemoryRouter>
            <ConfirmProvider><ToastProvider>
                <DocumentEditor {...(neuerTyp ? { initialDokumentTyp: neuerTyp } : { dokumentId: 1 })} onClose={() => { }} />
            </ToastProvider></ConfirmProvider>
        </MemoryRouter>,
    );
    await screen.findByRole('button', { name: 'Versenden' });
    await waitFor(() => expect(screen.getByTestId('summenzeile')).toHaveTextContent('Brutto:'));
    return userEvent.setup();
}

beforeEach(() => {
    global.URL.createObjectURL = vi.fn(() => 'blob:test');
    global.URL.revokeObjectURL = vi.fn();
    geladen = [];
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function (this: HTMLAnchorElement) { geladen.push(this.download); });
});

describe('PDF herunterladen ohne Formatfenster', () => {
    it.each(['ANGEBOT', 'NACHTRAGSANGEBOT', 'AUFTRAGSBESTAETIGUNG'])('%s von heute lädt direkt und sagt Bescheid', async typ => {
        const user = await starte({ typ });
        await kopfAktion(user, 'Versenden', /PDF herunterladen/);

        await waitFor(() => expect(geladen).toEqual([`${typ.toLowerCase()}_AG-2026-0001.pdf`]));
        expect(formatfenster()).not.toBeInTheDocument();
        expect(await screen.findByText('PDF heruntergeladen.')).toBeInTheDocument();
        expect(anfragen('POST', '/api/dokument-generator/zugferd-pdf')).toHaveLength(0);
    });

    it('neues, nie gespeichertes Angebot: legt es einmal an und druckt die frische Nummer ins PDF', async () => {
        const user = await starte({}, {}, 'ANGEBOT');
        await kopfAktion(user, 'Versenden', /PDF herunterladen/);

        await waitFor(() => expect(geladen).toEqual(['angebot_AG-2026-0001.pdf']));
        expect(anfragen('POST', '/api/ausgangs-dokumente')).toHaveLength(1);
        expect(pdfAnfrage().kopfdaten.dokumentnummer).toBe('AG-2026-0001');
        expect(anfragen('POST', '/api/ausgangs-dokumente/1/staende/festhalten')).toHaveLength(1);
    });

    it('neues Angebot, Speichern scheitert: kein PDF, danach geht der Knopf wieder', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => { });
        const user = await starte({}, { speichernFehler: true }, 'ANGEBOT');
        await kopfAktion(user, 'Versenden', /PDF herunterladen/);

        expect(await screen.findByText(/Speichern fehlgeschlagen/)).toBeInTheDocument();
        expect(anfragen('POST', '/api/dokument-generator/pdf')).toHaveLength(0);
        expect(await screen.findByRole('button', { name: 'Versenden' })).toBeEnabled();
    });

    it('zeigt, dass das PDF entsteht, und nimmt so lange keinen zweiten Klick an', async () => {
        let freigeben = () => { };
        const user = await starte({}, { pdfWartet: new Promise<void>(fertig => { freigeben = fertig; }) });
        await kopfAktion(user, 'Versenden', /PDF herunterladen/);

        await user.click(await screen.findByRole('button', { name: 'Wird vorbereitet…' }));
        const eintrag = within(await screen.findByRole('menu')).getByRole('menuitem', { name: /PDF herunterladen/ });
        expect(eintrag).toHaveAttribute('aria-disabled', 'true');
        await user.keyboard('{Escape}');

        freigeben();
        await waitFor(() => expect(geladen).toHaveLength(1));
        expect(await screen.findByRole('button', { name: 'Versenden' })).toBeEnabled();
        expect(anfragen('POST', '/api/dokument-generator/pdf')).toHaveLength(1);
    });

    it('lehnt der Server ab, kommt sein Satz an', async () => {
        vi.spyOn(console, 'error').mockImplementation(() => { });
        const user = await starte({}, { pdfFehler: 'Beim Kunden fehlt die Anschrift.' });
        await kopfAktion(user, 'Versenden', /PDF herunterladen/);

        expect(await screen.findByText(/Beim Kunden fehlt die Anschrift\./)).toBeInTheDocument();
        expect(geladen).toEqual([]);
        expect(screen.queryByText('PDF heruntergeladen.')).not.toBeInTheDocument();
    });
});

describe('Solange das PDF entsteht', () => {
    const adresse = () => screen.getByTitle('Rechnungsadresse für dieses Dokument bearbeiten');
    const speicherungen = () => anfragen('PUT', '/api/ausgangs-dokumente/1').length;

    /** Startet ein Angebot mit angehaltenem PDF; der Rückgabewert lässt es fertig werden. */
    async function starteMitAngehaltenemPdf(eintrag: RegExp): Promise<{ user: UserEvent; freigeben: () => void }> {
        let freigeben = () => { };
        const user = await starte({}, { pdfWartet: new Promise<void>(fertig => { freigeben = fertig; }) });
        expect(adresse().closest('[inert]')).toBeNull();
        await kopfAktion(user, 'Versenden', eintrag);
        return { user, freigeben: () => freigeben() };
    }

    it('sind Inhalt, Summenzeile, Kopfknöpfe und das X gesperrt und danach wieder frei', async () => {
        const { freigeben } = await starteMitAngehaltenemPdf(/PDF herunterladen/);
        await waitFor(() => expect(anfragen('POST', '/api/dokument-generator/pdf')).toHaveLength(1));

        const gesperrt = () => [adresse(), screen.getByTestId('summenzeile'), screen.getByRole('button', { name: 'Einfügen', hidden: true })]
            .map(element => element.closest('[inert]') !== null);
        const schliessen = screen.getByRole('button', { name: 'Editor schließen' });
        expect(gesperrt()).toEqual([true, true, true]);
        expect(schliessen).toBeDisabled();
        expect(schliessen).toHaveAttribute('title', 'Geht gleich wieder. Gerade entsteht ein PDF.');

        freigeben();
        await waitFor(() => expect(gesperrt()).toEqual([false, false, false]));
        expect(schliessen).toBeEnabled();
        expect(screen.getByRole('button', { name: 'Versenden' })).toHaveFocus();
    });

    it('speichern weder Strg+S noch das automatische Speichern', async () => {
        const { freigeben } = await starteMitAngehaltenemPdf(/PDF herunterladen/);
        await waitFor(() => expect(anfragen('POST', '/api/dokument-generator/pdf')).toHaveLength(1));
        const vorher = speicherungen();

        vi.useFakeTimers();
        try {
            // jsdom kennt `inert` nicht: So entsteht hier trotzdem eine Änderung.
            fireEvent.click(adresse());
            fireEvent.change(screen.getByRole('textbox', { name: /Rechnungsadresse bearbeiten/, hidden: true }), { target: { value: 'Neue Gasse 7' } });
            fireEvent.click(screen.getByRole('button', { name: /Übernehmen/, hidden: true }));
            fireEvent.keyDown(window, { key: 's', ctrlKey: true });
            await act(async () => { await vi.advanceTimersByTimeAsync(25_000); });
            expect(speicherungen()).toBe(vorher);

            freigeben();
            await vi.waitFor(() => expect(adresse().closest('[inert]')).toBeNull());
            await act(async () => { await vi.advanceTimersByTimeAsync(11_000); });
            expect(speicherungen()).toBeGreaterThan(vorher);
        } finally {
            vi.useRealTimers();
        }
    });

    it('E-Mail nach „Nein, nur das PDF schicken“: gesperrt, bis das Mailfenster offen ist', async () => {
        const { user, freigeben } = await starteMitAngehaltenemPdf(/Per E-Mail senden/);
        const wahl = await screen.findByRole('dialog', { name: /online annehmen können/ });
        expect(wahl.closest('[inert]')).toBeNull();
        await user.click(within(wahl).getByRole('button', { name: /Nein, nur das PDF schicken/ }));

        await waitFor(() => expect(adresse().closest('[inert]')).not.toBeNull());
        freigeben();
        expect((await screen.findByTestId('mailfenster')).closest('[inert]')).toBeNull();
        await waitFor(() => expect(adresse().closest('[inert]')).toBeNull());
    });
});

describe('E-Mail ohne Formatfenster', () => {
    it('Auftragsbestätigung, nie gespeichert: einmal angelegt, Anhang trägt die frische Nummer', async () => {
        const user = await starte({ dokumentNummer: 'AB-2026-0001' }, {}, 'AUFTRAGSBESTAETIGUNG');
        await kopfAktion(user, 'Versenden', /Per E-Mail senden/);

        expect(await screen.findByTestId('mailfenster')).toHaveTextContent('Auftragsbestätigung_AB-2026-0001.pdf');
        expect(anfragen('POST', '/api/ausgangs-dokumente')).toHaveLength(1);
        expect(pdfAnfrage().kopfdaten.dokumentnummer).toBe('AB-2026-0001');
    });

    it('Angebot: fragt gleich „online annehmen?“', async () => {
        const user = await starte();
        await kopfAktion(user, 'Versenden', /Per E-Mail senden/);

        expect(await screen.findByRole('dialog', { name: /online annehmen können/ })).toBeInTheDocument();
        expect(formatfenster()).not.toBeInTheDocument();
        expect(anfragen('POST', '/api/dokument-generator/pdf')).toHaveLength(0);
    });

    it.each(['RECHNUNG', 'ANGEBOT'])('Entwurf (%s): normales PDF mit Wasserzeichen, das Dokument bleibt offen, und das steht da', async typ => {
        const user = await starte({ typ, datum: '2026-01-05' });
        await kopfAktion(user, 'Weitere Aktionen', /Entwurf senden/);

        expect(await screen.findByTestId('mailfenster')).toHaveTextContent('ENTWURF_');
        expect(formatfenster()).not.toBeInTheDocument();
        expect(screen.getByText('Das PDF trägt das Wasserzeichen „ENTWURF“. Das Dokument bleibt offen und änderbar.')).toBeInTheDocument();
        expect(pdfAnfrage().layoutBlocks.some(b => b.type === 'watermark')).toBe(true);
        expect(anfragen('POST', '/api/dokument-generator/zugferd-pdf')).toHaveLength(0);
        expect(anfragen('POST', '/api/ausgangs-dokumente/1/buchen')).toHaveLength(0);
    });
});

describe('Fenster mit Fragen, aber ohne Formatwahl', () => {
    it.each([
        [/PDF herunterladen/, 'PDF exportieren', 'PDF herunterladen'],
        [/Per E-Mail senden/, 'Dokument per E-Mail senden', 'Weiter'],
    ])('Angebot mit altem Datum, %s: fragt nur nach dem Datum', async (eintrag, titel, weiter) => {
        const user = await starte({ datum: '2026-01-05' });
        await kopfAktion(user, 'Versenden', eintrag);

        const fenster = await screen.findByRole('dialog', { name: titel });
        expect(within(fenster).getByRole('radiogroup', { name: 'Datum oben auf dem Dokument' })).toBeInTheDocument();
        expect(within(fenster).queryByText(/ZUGFeRD|Format|Standard PDF/)).not.toBeInTheDocument();
        expect(within(fenster).getByRole('button', { name: weiter })).toBeEnabled();

        await user.click(within(fenster).getByRole('radio', { name: 'Anderes Datum …' }));
        expect(within(fenster).getByRole('button', { name: weiter })).toBeDisabled();
    });
});

it.each(['RECHNUNG', 'GUTSCHRIFT', 'STORNO'])('%s: beide Formate zur Wahl', async typ => {
    const user = await starte({ typ, leistungsdatum: heuteIso() });
    await kopfAktion(user, 'Versenden', /PDF herunterladen/);

    const fenster = await screen.findByRole('dialog', { name: 'PDF exportieren' });
    expect(within(fenster).getByRole('button', { name: /Standard PDF/ })).toBeEnabled();
    expect(within(fenster).getByRole('button', { name: /ZUGFeRD PDF/ })).toBeEnabled();
});

describe('Der Server lehnt das Speichern ab', () => {
    const RAUS = [
        '/api/dokument-generator/pdf', '/api/dokument-generator/zugferd-pdf',
        '/api/ausgangs-dokumente/1/buchen', '/api/ausgangs-dokumente/1/pdf-speichern', '/api/ausgangs-dokumente/1/staende/festhalten',
    ];

    it.each([
        [403, /PDF herunterladen/], [409, /PDF herunterladen/], [403, /Per E-Mail senden/], [409, /Per E-Mail senden/],
    ])('%i bei %s: kein PDF, nichts gebucht, kein Mailfenster', async (putFehler, eintrag) => {
        vi.spyOn(console, 'error').mockImplementation(() => { });
        const user = await starte({ typ: 'AUFTRAGSBESTAETIGUNG' }, { putFehler });
        await kopfAktion(user, 'Versenden', eintrag);
        await waitFor(() => expect(anfragen('PUT', '/api/ausgangs-dokumente/1').length).toBeGreaterThan(0));
        expect((await screen.findAllByText(/Das geht gerade nicht\./)).length).toBeGreaterThan(0);
        await act(async () => { await new Promise(fertig => { setTimeout(fertig, 50); }); });
        for (const pfad of RAUS) expect(anfragen('POST', pfad)).toHaveLength(0);
        expect(screen.queryByTestId('mailfenster')).not.toBeInTheDocument();
        expect(geladen).toEqual([]);
    });
});
