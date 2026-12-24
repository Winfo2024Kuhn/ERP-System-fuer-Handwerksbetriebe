import type { ComponentProps } from 'react';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import userEvent, { type UserEvent } from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ToastProvider } from '../ui/toast';
import { ConfirmProvider } from '../ui/confirm-dialog';
import DocumentEditor from './index';
import { DOKUMENT_MIT_STEUER } from './steuer/steuerTestHilfe';
import type { EmailComposeModal } from '../EmailComposeModal';
import { formatDatum, heuteIso, isoDatum } from '../../lib/datum';
import { kopfAktion } from './kopfleisteTestHilfe';

/**
 * Leistungsdatum im Editor: Chip, Summenzeile, Speichern, Rückgängig und die
 * Rückfrage vor dem Buchen. Regeln und Popover prüfen die Tests in `leistung/`.
 * Nur Dummy-Daten (DSGVO).
 */

vi.mock('../../lib/scrollInDenBlick', () => ({ scrolleMittigInDenBlick: vi.fn() }));

type MailfensterProps = ComponentProps<typeof EmailComposeModal>;
vi.mock('../EmailComposeModal', () => ({
    EmailComposeModal: (props: MailfensterProps) => (props.isOpen ? <div data-testid="mailfenster"><button type="button" onClick={props.onClose}>Mailfenster schließen</button></div> : null),
}));

const HEUTE = heuteIso();
const VOR_ZWEI_WOCHEN = (() => {
    const d = new Date();
    d.setDate(d.getDate() - 14);
    return isoDatum(d);
})();

const bloecke = (content: string) => JSON.stringify({ blocks: [{ id: 't1', type: 'TEXT', content }], globalRabatt: 0 });
const MIT_PLATZHALTER = bloecke('<p>Leistungsdatum: {{LEISTUNGSDATUM}}</p>');
const OHNE_PLATZHALTER = bloecke('<p>Vielen Dank für den Auftrag.</p>');

const basisDokument = {
    id: 1,
    typ: 'RECHNUNG',
    dokumentNummer: 'RE-2026-0001',
    datum: HEUTE,
    betreff: 'Dachsanierung',
    betragNetto: 1000,
    htmlInhalt: '',
    positionenJson: MIT_PLATZHALTER,
    kundenName: 'Max Mustermann',
    kundenEmails: ['max.mustermann@example.com'],
    ...DOKUMENT_MIT_STEUER,
    gebucht: false,
    storniert: false,
    zahlungszielTage: 14,
    leistungsdatum: null,
    leistungsdatumBis: null,
};

function antwort(body: unknown, status = 200) {
    return Promise.resolve({
        ok: status < 400,
        status,
        statusText: '',
        headers: new Headers({ 'content-type': 'application/json' }),
        json: () => Promise.resolve(body),
        text: () => Promise.resolve(typeof body === 'string' ? body : JSON.stringify(body)),
        blob: () => Promise.resolve(new Blob(['%PDF-1.4'], { type: 'application/pdf' })),
    });
}

interface Lage {
    speichernFehler?: boolean;
    buchenFehler?: boolean;
    /** Nur das erste endgültige PDF scheitert. */
    erstesPdfFehlt?: boolean;
    /** Text der Briefvorlage; ohne Angabe gibt es keine eigene Vorlage. */
    vorlagentext?: string;
}

function mockFetch(abweichung: Record<string, unknown>, { speichernFehler, buchenFehler, erstesPdfFehlt, vorlagentext }: Lage) {
    let pdfFehlt = !!erstesPdfFehlt;
    let stand: Record<string, unknown> = { ...basisDokument, ...abweichung };
    return vi.fn((url: string, init?: RequestInit) => {
        if (url === '/api/ausgangs-dokumente/1' && init?.method === 'PUT') {
            if (speichernFehler) return antwort('Serverfehler beim Speichern.', 500);
            stand = { ...stand, ...JSON.parse(init.body as string) };
            return antwort(stand);
        }
        if (url === '/api/ausgangs-dokumente/1') return antwort(stand);
        if (url === '/api/ausgangs-dokumente' && init?.method === 'POST') return antwort({ ...stand, ...JSON.parse(init.body as string), id: 7 });
        if (url === '/api/ausgangs-dokumente/1/buchen' && buchenFehler) return antwort('Buchen geht gerade nicht.', 500);
        if (url === '/api/dokument-generator/pdf' && pdfFehlt) {
            pdfFehlt = false;
            return antwort('PDF geht gerade nicht.', 500);
        }
        if (url === '/api/ausgangs-dokumente/1/buchen') return antwort({ ...stand, gebucht: true });
        if (url === '/api/ausgangs-dokumente/1/pdf-speichern') return antwort({ dateiname: 'abc.pdf' });
        if (url === '/api/email/template') return antwort({ subject: 'Betreff', body: '<p>Hallo</p>' });
        if (url.startsWith('/api/dokument-generator/')) return antwort('');
        if (url.startsWith('/api/formulare/templates/selection')) return antwort(vorlagentext === undefined ? '' : 'Rechnung');
        if (url === '/api/formulare/templates/Rechnung') {
            return antwort({ html: `<div data-block-type="text" data-content="${encodeURIComponent(vorlagentext ?? '')}"></div>` });
        }
        return antwort([]);
    });
}

let fetchMock: ReturnType<typeof mockFetch>;

/** Alle Anfragen in Reihenfolge, z. B. „PUT /api/…“; ohne Vorschau. */
const ablauf = () => fetchMock.mock.calls
    .filter(([, init]) => !(typeof init?.body === 'string' && init.body.includes('"templateName":"preview"')))
    .map(([url, init]) => `${init?.method ?? 'GET'} ${url}`);
const koerper = (methode: string, pfad: string) => fetchMock.mock.calls
    .filter(([url, init]) => url === pfad && init?.method === methode && typeof init.body === 'string')
    .map(([, init]) => JSON.parse(init!.body as string) as Record<string, unknown>);
const gespeichert = () => koerper('PUT', '/api/ausgangs-dokumente/1');
const pdfAnfragen = (pfad: string) => koerper('POST', pfad).filter(b => b.templateName !== 'preview');
const gebucht = () => ablauf().includes('POST /api/ausgangs-dokumente/1/buchen');

async function starte(abweichung: Record<string, unknown> = {}, lage: Lage = {}) {
    fetchMock = mockFetch(abweichung, lage);
    global.fetch = fetchMock as unknown as typeof fetch;
    render(
        <MemoryRouter initialEntries={['/dokumente/1']}>
            <ConfirmProvider>
                <ToastProvider>
                    <DocumentEditor dokumentId={1} onClose={() => { }} />
                </ToastProvider>
            </ConfirmProvider>
        </MemoryRouter>,
    );
    await screen.findByRole('button', { name: 'Versenden' });
    // Die Vorschau hat die Vorlage geladen, der Hinweis weiß also Bescheid.
    await waitFor(() => expect(koerper('POST', '/api/dokument-generator/preview').length).toBeGreaterThan(0), { timeout: 5000 });
}

const chip = () => document.querySelector<HTMLElement>('[data-leistungsdatum-chip]');
const frage = () => screen.queryByRole('radiogroup', { name: 'Wann wurde die Arbeit ausgeführt?' });
const hinweis = () => screen.queryByText(/Das Leistungsdatum steht nur in der E-Rechnung/);

async function trageEin(user: UserEvent, feld: string, datum: string) {
    await user.click(screen.getByRole('button', { name: feld }));
    await user.type(await screen.findByLabelText('Datum eingeben'), `${datum}{Enter}`);
}

beforeEach(() => {
    global.URL.createObjectURL = vi.fn(() => 'blob:test');
    global.URL.revokeObjectURL = vi.fn();
});

describe('Chip und Summenzeile', () => {
    it('zeigen den gespeicherten Zeitraum, ohne dass das Dokument als geändert gilt', async () => {
        await starte({ leistungsdatum: '2026-12-01', leistungsdatumBis: '2026-12-15' });
        await waitFor(() => expect(chip()).toHaveTextContent('01.12.2026 bis 15.12.2026'));
        expect(screen.getByRole('button', { name: 'Leistungsdatum: 01.12.2026 bis 15.12.2026' })).toBeInTheDocument();
        expect(screen.queryByText(/Ungespeichert/)).not.toBeInTheDocument();
    });

    it('Klick auf den Chip: Datum eintragen, speichern (Platzhalter bleibt), rückgängig', async () => {
        const user = userEvent.setup();
        await starte();
        await waitFor(() => expect(chip()).toHaveTextContent('Datum wählen'));
        fireEvent.mouseDown(chip()!, { button: 0 });
        await screen.findByRole('dialog', { name: 'Leistungsdatum' });
        await trageEin(user, 'Tag der Arbeit', '15.12.2026');

        await waitFor(() => expect(chip()).toHaveTextContent('15.12.2026'));
        expect(screen.getAllByText(/Ungespeichert/).length).toBeGreaterThan(0);
        await user.click(screen.getByRole('button', { name: /^Speichern/ }));
        await waitFor(() => expect(gespeichert()).toHaveLength(1));
        expect(gespeichert()[0]).toMatchObject({ leistungsdatum: '2026-12-15', leistungsdatumBis: null });
        expect(gespeichert()[0].positionenJson).toContain('{{LEISTUNGSDATUM}}');
        expect(gespeichert()[0].positionenJson).not.toContain('15.12.2026');

        const rueckgaengig = screen.getByRole('button', { name: 'Rückgängig' });
        expect(rueckgaengig.title).toContain('Leistungsdatum geändert');
        await user.click(rueckgaengig);
        await waitFor(() => expect(chip()).toHaveTextContent('Datum wählen'));
        await user.click(screen.getByRole('button', { name: /^Speichern/ }));
        await waitFor(() => expect(gespeichert()).toHaveLength(2));
        expect(gespeichert()[1]).toMatchObject({ leistungsdatum: null, leistungsdatumBis: null });
    });

    it('gebuchte Rechnung: Chip und Summenzeile sind nur Text', async () => {
        await starte({ gebucht: true, leistungsdatum: '2026-12-15' });
        await waitFor(() => expect(chip()).toHaveTextContent('15.12.2026'));
        fireEvent.mouseDown(chip()!, { button: 0 });
        expect(screen.queryByRole('dialog', { name: 'Leistungsdatum' })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /^Leistungsdatum:/ })).not.toBeInTheDocument();
    });

    it('Angebot: Chip im Text ja, Summenzeile nein', async () => {
        await starte({ typ: 'ANGEBOT' });
        await waitFor(() => expect(chip()).toHaveTextContent('Datum wählen'));
        expect(within(screen.getByTestId('summenzeile')).queryByText('Leistungsdatum:')).not.toBeInTheDocument();
    });

    it('Vorschau und PDF bekommen das echte Leistungsdatum, ohne Eintrag null statt des Rechnungsdatums', async () => {
        await starte({ leistungsdatum: '2026-12-01', leistungsdatumBis: '2026-12-15' });
        await waitFor(() => {
            const vorschau = koerper('POST', '/api/dokument-generator/preview').at(-1)!;
            expect(vorschau.kopfdaten).toMatchObject({ leistungsDatum: '2026-12-01', leistungsDatumBis: '2026-12-15' });
            expect(JSON.stringify(vorschau.contentBlocks)).toContain('Leistungsdatum: 01.12.2026 bis 15.12.2026');
        });
    });
});

describe('Rückfrage vor dem Buchen', () => {
    it.each(['RECHNUNG', 'TEILRECHNUNG', 'SCHLUSSRECHNUNG'])('%s ohne Leistungsdatum: fragt, auch wenn oben schon heute steht', async typ => {
        const user = userEvent.setup();
        await starte({ typ, positionenJson: OHNE_PLATZHALTER });
        await kopfAktion(user, 'Versenden', /PDF herunterladen/);
        expect(within(frage()!).getByRole('radio', { name: `Rechnungsdatum nehmen (${formatDatum(HEUTE)})` })).toHaveAttribute('aria-checked', 'true');
        expect(screen.queryByRole('radiogroup', { name: 'Datum oben auf dem Dokument' })).not.toBeInTheDocument();
    });

    it.each([
        ['Abschlagsrechnung ohne Platzhalter', { typ: 'ABSCHLAGSRECHNUNG', positionenJson: OHNE_PLATZHALTER }, false],
        ['Abschlagsrechnung mit Platzhalter nur in der Vorlage', { typ: 'ABSCHLAGSRECHNUNG', positionenJson: OHNE_PLATZHALTER }, true, 'Leistungsdatum: {{LEISTUNGSDATUM}}'],
        ['Abschlagsrechnung mit Platzhalter', { typ: 'ABSCHLAGSRECHNUNG' }, true],
        ['Rechnung mit Leistungsdatum', { leistungsdatum: '2026-12-15' }, false],
        ['gebuchte Rechnung', { gebucht: true }, false],
    ])('%s', async (_name, abweichung, fragt, vorlagentext?: string) => {
        const user = userEvent.setup();
        await starte(abweichung, { vorlagentext });
        await kopfAktion(user, 'Versenden', /PDF herunterladen/);
        await screen.findByText('Standard PDF-Datei herunterladen');
        expect(!!frage()).toBe(fragt);
    });

    it('Angebot fragt nie und lädt gleich herunter', async () => {
        const user = userEvent.setup();
        await starte({ typ: 'ANGEBOT' });
        await kopfAktion(user, 'Versenden', /PDF herunterladen/);
        await waitFor(() => expect(pdfAnfragen('/api/dokument-generator/pdf')).toHaveLength(1));
        expect(frage()).not.toBeInTheDocument();
    });

    it('Entwurf mit Wasserzeichen fragt nie und lässt das Feld leer', async () => {
        const user = userEvent.setup();
        await starte();
        await kopfAktion(user, 'Weitere Aktionen', /Entwurf senden/);
        await screen.findByTestId('mailfenster');
        expect(frage()).not.toBeInTheDocument();
        expect((pdfAnfragen('/api/dokument-generator/pdf')[0].kopfdaten as Record<string, unknown>).leistungsDatum).toBeNull();
        expect(gespeichert().filter(b => b.leistungsdatum)).toEqual([]);
    });

    it('Herunterladen: „Rechnungsdatum nehmen“ folgt dem gewählten Datum und wird vor dem Buchen gespeichert', async () => {
        const user = userEvent.setup();
        await starte({ datum: VOR_ZWEI_WOCHEN });
        await kopfAktion(user, 'Versenden', /PDF herunterladen/);
        expect(screen.getByRole('radio', { name: `Rechnungsdatum nehmen (${formatDatum(HEUTE)})` })).toBeInTheDocument();
        await user.click(screen.getByRole('radio', { name: /Bisheriges Datum behalten/ }));
        expect(screen.getByRole('radio', { name: `Rechnungsdatum nehmen (${formatDatum(VOR_ZWEI_WOCHEN)})` })).toBeInTheDocument();
        await user.click(screen.getByText('Standard PDF-Datei herunterladen'));
        await user.click(within(await screen.findByRole('dialog', { name: 'Dokument exportieren?' })).getByRole('button', { name: /buchen|export/i }));

        await waitFor(() => expect(pdfAnfragen('/api/dokument-generator/pdf')).toHaveLength(1));
        expect(gespeichert()[0]).toMatchObject({ leistungsdatum: VOR_ZWEI_WOCHEN, leistungsdatumBis: null });
        const schritte = ablauf();
        expect(schritte.indexOf('PUT /api/ausgangs-dokumente/1')).toBeLessThan(schritte.indexOf('POST /api/ausgangs-dokumente/1/buchen'));
        const [pdf] = pdfAnfragen('/api/dokument-generator/pdf');
        expect(pdf.kopfdaten).toMatchObject({ leistungsDatum: VOR_ZWEI_WOCHEN, leistungsDatumBis: null });
        expect(JSON.stringify(pdf.contentBlocks)).toContain(`Leistungsdatum: ${formatDatum(VOR_ZWEI_WOCHEN)}`);
    });

    it('Drucken: eingetragener Zeitraum steht in Speichern und PDF; unvollständig bleibt der Knopf gesperrt', async () => {
        const user = userEvent.setup();
        await starte();
        await kopfAktion(user, 'Weitere Aktionen', /Drucken/);
        await user.click(await screen.findByRole('radio', { name: 'Datum eintragen' }));
        expect(screen.getByRole('button', { name: /Drucken & Buchen/ })).toBeDisabled();
        await user.click(screen.getByRole('radio', { name: 'Von – bis' }));
        await trageEin(user, 'Beginn der Arbeiten', '15.12.2026');
        await trageEin(user, 'Ende der Arbeiten', '01.12.2026');
        expect(screen.getByRole('button', { name: /Drucken & Buchen/ })).toBeDisabled();
        await trageEin(user, 'Beginn der Arbeiten', '20.11.2026');
        await user.click(screen.getByRole('button', { name: /Drucken & Buchen/ }));

        await waitFor(() => expect(pdfAnfragen('/api/dokument-generator/preview')).toHaveLength(1));
        expect(gespeichert()[0]).toMatchObject({ leistungsdatum: '2026-11-20', leistungsdatumBis: '2026-12-01' });
        expect(pdfAnfragen('/api/dokument-generator/preview')[0].kopfdaten)
            .toMatchObject({ leistungsDatum: '2026-11-20', leistungsDatumBis: '2026-12-01' });
        expect(gebucht()).toBe(true);
    });

    it('E-Mail: der Wert ist gespeichert, bevor das PDF entsteht; gebucht wird erst beim Senden', async () => {
        const user = userEvent.setup();
        await starte();
        await kopfAktion(user, 'Versenden', /Per E-Mail senden/);
        expect(frage()).toBeInTheDocument();
        await user.click(screen.getByText('PDF-Datei als E-Mail-Anhang versenden'));
        await screen.findByTestId('mailfenster');
        const schritte = ablauf();
        expect(gespeichert()[0]).toMatchObject({ leistungsdatum: HEUTE });
        expect(schritte.indexOf('PUT /api/ausgangs-dokumente/1')).toBeLessThan(schritte.indexOf('POST /api/dokument-generator/pdf'));
        expect(gebucht()).toBe(false);
    });

    it('schlägt das Speichern fehl, wird weder gebucht noch gedruckt', async () => {
        const user = userEvent.setup();
        vi.spyOn(console, 'error').mockImplementation(() => { });
        await starte({}, { speichernFehler: true });
        await kopfAktion(user, 'Weitere Aktionen', /Drucken/);
        await user.click(await screen.findByRole('button', { name: /Drucken & Buchen/ }));
        expect(await screen.findByText(/Speichern fehlgeschlagen/)).toBeInTheDocument();
        expect(gebucht()).toBe(false);
        expect(pdfAnfragen('/api/dokument-generator/preview')).toEqual([]);
    });
});

describe('Zweiter Anlauf, solange nicht gebucht ist', () => {
    const VIER_TAGE_SPAETER = (() => {
        const d = new Date();
        d.setDate(d.getDate() + 4);
        return d;
    })();
    const SPAETER = isoDatum(VIER_TAGE_SPAETER);
    const gewaehlt = (name: string | RegExp) => expect(within(frage()!).getByRole('radio', { name })).toHaveAttribute('aria-checked', 'true');

    /** Mailfenster öffnen und ohne Senden wieder schließen. */
    async function mailAbbrechen(user: UserEvent) {
        await user.click(await screen.findByText('PDF-Datei als E-Mail-Anhang versenden'));
        await user.click(await screen.findByRole('button', { name: 'Mailfenster schließen' }));
        await waitFor(() => expect(screen.queryByTestId('mailfenster')).not.toBeInTheDocument());
    }

    afterEach(() => { vi.useRealTimers(); });

    it('Mailfenster abgebrochen, Tage später neu gesendet: „Rechnungsdatum nehmen“ folgt dem neuen Datum', async () => {
        const user = userEvent.setup();
        await starte();
        await kopfAktion(user, 'Versenden', /Per E-Mail senden/);
        await mailAbbrechen(user);
        expect(gespeichert().at(-1)).toMatchObject({ leistungsdatum: HEUTE });

        vi.useFakeTimers({ toFake: ['Date'] });
        vi.setSystemTime(VIER_TAGE_SPAETER);
        await kopfAktion(user, 'Versenden', /Per E-Mail senden/);
        gewaehlt(`Rechnungsdatum nehmen (${formatDatum(SPAETER)})`);
        await user.click(screen.getByText('PDF-Datei als E-Mail-Anhang versenden'));
        await screen.findByTestId('mailfenster');
        expect(gespeichert().at(-1)).toMatchObject({ datum: SPAETER, leistungsdatum: SPAETER, leistungsdatumBis: null });
        expect(pdfAnfragen('/api/dokument-generator/pdf').at(-1)!.kopfdaten).toMatchObject({ leistungsDatum: SPAETER });
    });

    it('Buchen beim Drucken gescheitert: fragt wieder, mit dem eingetragenen Zeitraum vorbelegt', async () => {
        const user = userEvent.setup();
        vi.spyOn(console, 'error').mockImplementation(() => { });
        await starte({}, { buchenFehler: true });
        await kopfAktion(user, 'Weitere Aktionen', /Drucken/);
        await user.click(await screen.findByRole('radio', { name: 'Datum eintragen' }));
        await user.click(screen.getByRole('radio', { name: 'Von – bis' }));
        await trageEin(user, 'Beginn der Arbeiten', '20.11.2026');
        await trageEin(user, 'Ende der Arbeiten', '01.12.2026');
        await user.click(screen.getByRole('button', { name: /Drucken & Buchen/ }));
        await waitFor(() => expect(gebucht()).toBe(true));

        await kopfAktion(user, 'Versenden', /PDF herunterladen/);
        gewaehlt('Datum eintragen');
        expect(screen.getByRole('button', { name: 'Beginn der Arbeiten' })).toHaveTextContent('20.11.2026');
        expect(screen.getByRole('button', { name: 'Ende der Arbeiten' })).toHaveTextContent('01.12.2026');
    });

    it('dazwischen in der Summenzeile selbst geändert: gilt und wird nicht mehr gefragt', async () => {
        const user = userEvent.setup();
        await starte();
        await kopfAktion(user, 'Versenden', /Per E-Mail senden/);
        await mailAbbrechen(user);
        await user.click(screen.getByRole('button', { name: /^Leistungsdatum: / }));
        await trageEin(user, 'Tag der Arbeit', '20.11.2026');
        await user.click(screen.getByRole('button', { name: 'Schließen' }));

        await kopfAktion(user, 'Versenden', /Per E-Mail senden/);
        expect(frage()).not.toBeInTheDocument();
        await user.click(screen.getByText('PDF-Datei als E-Mail-Anhang versenden'));
        await screen.findByTestId('mailfenster');
        expect(gespeichert().at(-1)).toMatchObject({ leistungsdatum: '2026-11-20' });
    });

    it('nach dem Neuladen gleich dem alten Rechnungsdatum: fragt nach und behält den Tag, wenn man nichts ändert', async () => {
        const user = userEvent.setup();
        await starte({ datum: VOR_ZWEI_WOCHEN, leistungsdatum: VOR_ZWEI_WOCHEN });
        await kopfAktion(user, 'Versenden', /Per E-Mail senden/);
        gewaehlt('Datum eintragen');
        expect(screen.getByRole('button', { name: 'Tag der Arbeit' })).toHaveTextContent(formatDatum(VOR_ZWEI_WOCHEN));
        await user.click(screen.getByText('PDF-Datei als E-Mail-Anhang versenden'));
        await screen.findByTestId('mailfenster');
        expect(gespeichert().at(-1)).toMatchObject({ datum: HEUTE, leistungsdatum: VOR_ZWEI_WOCHEN, leistungsdatumBis: null });
    });

    it.each([
        ['anderer Tag als das Rechnungsdatum', { datum: VOR_ZWEI_WOCHEN, leistungsdatum: '2026-01-02' }],
        ['Zeitraum ab dem Rechnungsdatum', { datum: VOR_ZWEI_WOCHEN, leistungsdatum: VOR_ZWEI_WOCHEN, leistungsdatumBis: HEUTE }],
        ['Rechnungsdatum ist heute', { datum: HEUTE, leistungsdatum: HEUTE }],
    ])('nach dem Neuladen, %s: fragt nicht', async (_name, abweichung) => {
        const user = userEvent.setup();
        await starte(abweichung);
        await kopfAktion(user, 'Versenden', /PDF herunterladen/);
        await screen.findByText('Standard PDF-Datei herunterladen');
        expect(frage()).not.toBeInTheDocument();
    });

    it('in dieser Sitzung selbst auf das alte Rechnungsdatum gesetzt: fragt nicht', async () => {
        const user = userEvent.setup();
        await starte({ datum: VOR_ZWEI_WOCHEN });
        await user.click(screen.getByRole('button', { name: /^Leistungsdatum: / }));
        await trageEin(user, 'Tag der Arbeit', formatDatum(VOR_ZWEI_WOCHEN));
        await user.click(screen.getByRole('button', { name: 'Schließen' }));
        await kopfAktion(user, 'Versenden', /PDF herunterladen/);
        expect(await screen.findByRole('radiogroup', { name: 'Datum oben auf dem Dokument' })).toBeInTheDocument();
        expect(frage()).not.toBeInTheDocument();
    });

    it('PDF gescheitert, Datum oben im offenen Dialog geändert: gespeichert wird, was angezeigt ist', async () => {
        const user = userEvent.setup();
        vi.spyOn(console, 'error').mockImplementation(() => { });
        await starte({ datum: VOR_ZWEI_WOCHEN }, { erstesPdfFehlt: true });
        await kopfAktion(user, 'Versenden', /Per E-Mail senden/);
        await user.click(screen.getByText('PDF-Datei als E-Mail-Anhang versenden'));
        await screen.findByText(/E-Mail konnte nicht vorbereitet werden/);
        expect(gespeichert().at(-1)).toMatchObject({ leistungsdatum: HEUTE });

        await user.click(screen.getByRole('radio', { name: /Bisheriges Datum behalten/ }));
        gewaehlt(`Rechnungsdatum nehmen (${formatDatum(VOR_ZWEI_WOCHEN)})`);
        await user.click(screen.getByText('PDF-Datei als E-Mail-Anhang versenden'));
        await screen.findByTestId('mailfenster');
        expect(gespeichert().at(-1)).toMatchObject({ datum: VOR_ZWEI_WOCHEN, leistungsdatum: VOR_ZWEI_WOCHEN });
        expect(pdfAnfragen('/api/dokument-generator/pdf').at(-1)!.kopfdaten).toMatchObject({ leistungsDatum: VOR_ZWEI_WOCHEN });
    });
});

describe('Hinweis „nur in der E-Rechnung“', () => {
    it.each([
        ['kein Platzhalter in Text und Vorlage', OHNE_PLATZHALTER, 'Rechnung {{DATUM}}', true],
        ['Platzhalter in der Vorlage', OHNE_PLATZHALTER, 'Leistungsdatum: {{LEISTUNGSDATUM}}', false],
        ['Platzhalter im Text', MIT_PLATZHALTER, 'Rechnung {{DATUM}}', false],
    ])('%s', async (_name, positionenJson, vorlagentext, zeigt) => {
        const user = userEvent.setup();
        await starte({ positionenJson }, { vorlagentext });
        await kopfAktion(user, 'Versenden', /PDF herunterladen/);
        await screen.findByText('Standard PDF-Datei herunterladen');
        expect(!!hinweis()).toBe(zeigt);
    });
});

it('gebucht ohne Leistungsdatum: Chip lädt nicht mehr zum Wählen ein', async () => {
    await starte({ gebucht: true });
    expect(await screen.findAllByText('nicht eingetragen')).toHaveLength(2);
    expect(screen.queryByText('Datum wählen')).not.toBeInTheDocument();
});

it('neues Dokument schickt beide Felder beim Anlegen mit', async () => {
    const user = userEvent.setup();
    fetchMock = mockFetch({}, {});
    global.fetch = fetchMock as unknown as typeof fetch;
    render(
        <MemoryRouter>
            <ConfirmProvider><ToastProvider><DocumentEditor initialDokumentTyp="RECHNUNG" onClose={() => { }} /></ToastProvider></ConfirmProvider>
        </MemoryRouter>,
    );
    await user.click(await screen.findByRole('button', { name: 'Leistungsdatum: Datum wählen' }));
    await trageEin(user, 'Tag der Arbeit', '15.12.2026');
    await user.click(screen.getByRole('button', { name: /^Speichern/ }));
    await waitFor(() => expect(koerper('POST', '/api/ausgangs-dokumente')).toHaveLength(1));
    expect(koerper('POST', '/api/ausgangs-dokumente')[0]).toMatchObject({ leistungsdatum: '2026-12-15', leistungsdatumBis: null });
});
