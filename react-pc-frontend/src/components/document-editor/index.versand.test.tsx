import type { ComponentProps } from 'react';
import { render, screen, waitFor, act, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ToastProvider } from '../ui/toast';
import { ConfirmProvider } from '../ui/confirm-dialog';
import DocumentEditor from './index';
import { DOKUMENT_MIT_STEUER } from './steuer/steuerTestHilfe';
import type { EmailComposeModal } from '../EmailComposeModal';
import { heuteIso } from '../../lib/datum';
import { kopfAktion } from './kopfleisteTestHilfe';

/**
 * Dialogfolge vor PDF-Export und E-Mail-Versand (Issue #261 + Online-Annahme):
 * - PDF einer offenen Rechnung: erst Warnung, Abbrechen ändert nichts.
 * - E-Mail einer Rechnung: gebucht wird erst beim Senden, Vorschau gesperrt.
 * - Angebot: Wahl „online annehmen?“ und Rückfrage, wenn ein alter Link abgelöst wird.
 *
 * Das Mailfenster ist hier ein Stub, der seine Props festhält; sein eigenes
 * Verhalten prüft EmailComposeForm.versand.test.tsx. Nur Dummy-Daten (DSGVO).
 */

vi.mock('../../lib/scrollInDenBlick', () => ({ scrolleMittigInDenBlick: vi.fn() }));

type MailfensterProps = ComponentProps<typeof EmailComposeModal>;
const mailfenster = vi.hoisted(() => ({ props: null as MailfensterProps | null }));
vi.mock('../EmailComposeModal', () => ({
    EmailComposeModal: (props: MailfensterProps) => {
        mailfenster.props = props;
        return props.isOpen ? <div data-testid="mailfenster" /> : null;
    },
}));

const HEUTE_ISO = heuteIso();

const basisDokument = {
    id: 1,
    typ: 'RECHNUNG',
    dokumentNummer: 'RE-2026-0001',
    datum: HEUTE_ISO,
    betreff: 'Dachsanierung',
    betragNetto: 1000,
    htmlInhalt: '',
    positionenJson: JSON.stringify({ blocks: [], globalRabatt: 0 }),
    kundenName: 'Max Mustermann',
    kundenEmails: ['max.mustermann@example.com'],
    ...DOKUMENT_MIT_STEUER,
    gebucht: false,
    storniert: false,
    zahlungszielTage: 14,
};

function jsonAntwort(body: unknown, ok = true, status = 200) {
    return Promise.resolve({
        ok,
        status,
        headers: new Headers({ 'content-type': 'application/json' }),
        json: () => Promise.resolve(body),
        text: () => Promise.resolve(JSON.stringify(body)),
    });
}

const pdfAntwort = () => Promise.resolve({
    ok: true,
    status: 200,
    blob: () => Promise.resolve(new Blob(['%PDF-1.4'], { type: 'application/pdf' })),
});

interface Einstellungen {
    dokument?: Record<string, unknown>;
    abzuloesende?: unknown[];
    buchenOk?: boolean;
    /** Nettobetrag, den der Server beim Buchen übernimmt (Schlussrechnung). Standard: unverändert. */
    nettoNachBuchung?: number;
    /** Weitere Felder, die der Server nach dem Buchen anders meldet. */
    nachBuchung?: Record<string, unknown>;
    /** Antworttext von /buchen, wenn es scheitert. */
    buchenFehler?: { text: string; danach?: Record<string, unknown> };
    pdfSpeichernOk?: boolean;
    /** Hält die Mailvorlage zurück, bis der Test sie freigibt. */
    vorlageWartet?: Promise<void>;
    /** Der Server lehnt die E-Rechnung mit diesem Satz ab. */
    eRechnungFehler?: string;
    /** Antwort von /api/kunden/7 (Dokument mit kundeId 7). */
    kunde?: Record<string, unknown>;
}

function mockFetch({
    dokument: abweichung = {}, abzuloesende = [], buchenOk = true, nettoNachBuchung, nachBuchung, buchenFehler, pdfSpeichernOk = true, vorlageWartet = Promise.resolve(), eRechnungFehler, kunde,
}: Einstellungen = {}) {
    const dokument = { ...basisDokument, ...abweichung };
    let stand: Record<string, unknown> = { ...dokument };
    let abgelehnt = false;
    return vi.fn((url: string, init?: RequestInit) => {
        if (url === '/api/ausgangs-dokumente/1' && init?.method === 'PUT') {
            stand = { ...stand, ...JSON.parse(init.body as string) };
            return jsonAntwort(stand);
        }
        if (url === '/api/ausgangs-dokumente/1') return jsonAntwort(abgelehnt ? { ...stand, ...buchenFehler?.danach } : stand);
        if (url === '/api/ausgangs-dokumente/1/buchen' && buchenFehler) {
            abgelehnt = true;
            return Promise.resolve(new Response(buchenFehler.text, { status: 400 }));
        }
        if (url === '/api/ausgangs-dokumente/1/buchen') {
            return buchenOk
                ? jsonAntwort({ ...stand, gebucht: true, ...nachBuchung, ...(nettoNachBuchung != null ? { betragNetto: nettoNachBuchung } : {}) })
                : jsonAntwort('Buchung abgelehnt', false, 400);
        }
        if (url === '/api/ausgangs-dokumente/1/pdf-speichern') {
            return pdfSpeichernOk ? jsonAntwort({ dateiname: 'abc.pdf' }) : jsonAntwort('Platte voll', false, 500);
        }
        if (url === '/api/ausgangs-dokumente/1/abzuloesende-freigaben') return jsonAntwort(abzuloesende);
        if (url === '/api/email/template') return vorlageWartet.then(() => jsonAntwort({ subject: 'Betreff', body: '<p>Hallo</p>' }));
        if (url === '/api/kunden/7' && kunde) return jsonAntwort(kunde);
        if (url === '/api/dokument-generator/zugferd-pdf' && eRechnungFehler) {
            return Promise.resolve(new Response(JSON.stringify({ message: eRechnungFehler }), { status: 400, headers: { 'content-type': 'application/json' } }));
        }
        if (url.startsWith('/api/dokument-generator/')) return pdfAntwort();
        if (url.startsWith('/api/formulare/templates/selection')) return jsonAntwort({ templateName: null });
        return jsonAntwort([]);
    });
}

let fetchMock: ReturnType<typeof mockFetch>;

function aufrufeAn(pfad: string): Array<RequestInit | undefined> {
    return fetchMock.mock.calls.filter(call => call[0] === pfad).map(call => call[1]);
}

function index(pfad: string): number {
    return fetchMock.mock.calls.findIndex(call => call[0] === pfad);
}

function starte(einstellungen: Einstellungen = {}) {
    fetchMock = mockFetch(einstellungen);
    global.fetch = fetchMock as unknown as typeof fetch;
    return render(
        <MemoryRouter initialEntries={['/dokumente/1']}>
            <ConfirmProvider>
                <ToastProvider>
                    <DocumentEditor dokumentId={1} onClose={() => { }} />
                </ToastProvider>
            </ConfirmProvider>
        </MemoryRouter>
    );
}

async function warteAufEditor() {
    await screen.findByRole('button', { name: 'Versenden' });
    await waitFor(() => expect(aufrufeAn('/api/ausgangs-dokumente/1').length).toBeGreaterThan(0));
}

/** `direkt`: Angebote überspringen das Formatfenster (keine E-Rechnung, nichts zu fragen). */
async function pdfExportStarten(user: ReturnType<typeof userEvent.setup>, direkt = false) {
    await warteAufEditor();
    await kopfAktion(user, 'Versenden', /PDF herunterladen/);
    if (!direkt) await user.click(await screen.findByText('Standard PDF-Datei herunterladen'));
}

async function emailStarten(user: ReturnType<typeof userEvent.setup>, direkt = false) {
    await warteAufEditor();
    await kopfAktion(user, 'Versenden', /Per E-Mail senden/);
    if (!direkt) await user.click(await screen.findByText('PDF-Datei als E-Mail-Anhang versenden'));
}

beforeEach(() => {
    mailfenster.props = null;
    global.URL.createObjectURL = vi.fn(() => 'blob:test');
    global.URL.revokeObjectURL = vi.fn();
});

describe('PDF-Export einer Rechnung', () => {
    it('warnt vor dem Buchen; Abbrechen bucht nichts und erzeugt kein PDF', async () => {
        const user = userEvent.setup();
        starte();
        await pdfExportStarten(user);

        const warnung = await screen.findByRole('dialog', { name: 'Dokument exportieren?' });
        expect(warnung).toHaveTextContent('gebucht und gesperrt');
        await user.click(within(warnung).getByRole('button', { name: 'Abbrechen' }));

        expect(screen.queryByRole('dialog', { name: 'Dokument exportieren?' })).not.toBeInTheDocument();
        expect(aufrufeAn('/api/ausgangs-dokumente/1/buchen')).toHaveLength(0);
        expect(aufrufeAn('/api/dokument-generator/pdf')).toHaveLength(0);
    });

    it('bucht und exportiert erst nach der Bestätigung', async () => {
        const user = userEvent.setup();
        starte();
        await pdfExportStarten(user);

        const warnung = await screen.findByRole('dialog', { name: 'Dokument exportieren?' });
        expect(aufrufeAn('/api/ausgangs-dokumente/1/buchen')).toHaveLength(0);
        await user.click(within(warnung).getByRole('button', { name: 'Exportieren & Buchen' }));

        await waitFor(() => expect(aufrufeAn('/api/dokument-generator/pdf')).toHaveLength(1));
        expect(aufrufeAn('/api/ausgangs-dokumente/1/buchen')).toHaveLength(1);
        expect(index('/api/ausgangs-dokumente/1/buchen')).toBeLessThan(index('/api/dokument-generator/pdf'));
    });

    it('zeigt den Hinweis des Servers, wenn das Buchen an der bezahlten Rechnung einen Nachlass hinterlässt', async () => {
        const hinweis = 'Die Rechnung RE-2026-014 ist mit 50,00 € Nachlass bezahlt. Prüf sie in den Offenen Posten.';
        const user = userEvent.setup();
        starte({ nachBuchung: { hinweis } });
        await pdfExportStarten(user);
        await user.click(within(await screen.findByRole('dialog', { name: 'Dokument exportieren?' })).getByRole('button', { name: 'Exportieren & Buchen' }));
        expect(await screen.findByText(hinweis)).toBeInTheDocument();
    });

    it('meldet ein abgelehntes Buchen genau einmal, mit dem Satz des Servers', async () => {
        const user = userEvent.setup();
        starte({ buchenFehler: { text: 'Stell die Umsatzsteuer erst um.' } });
        await pdfExportStarten(user);
        const warnung = await screen.findByRole('dialog', { name: 'Dokument exportieren?' });
        await user.click(within(warnung).getByRole('button', { name: 'Exportieren & Buchen' }));

        expect(await screen.findByText(/Dokument konnte nicht gebucht werden/)).toHaveTextContent('Stell die Umsatzsteuer erst um.');
        expect(screen.queryByText(/Export fehlgeschlagen/)).not.toBeInTheDocument();
        expect(aufrufeAn('/api/dokument-generator/pdf')).toHaveLength(0);
    });

    it('fragt bei einer schon gebuchten Rechnung nicht nach', async () => {
        const user = userEvent.setup();
        starte({ dokument: { gebucht: true } });
        await pdfExportStarten(user);

        await waitFor(() => expect(aufrufeAn('/api/dokument-generator/pdf')).toHaveLength(1));
        expect(screen.queryByRole('dialog', { name: 'Dokument exportieren?' })).not.toBeInTheDocument();
    });

    it('fragt bei einem Angebot nicht nach – es wird nicht gebucht', async () => {
        const user = userEvent.setup();
        starte({ dokument: { typ: 'ANGEBOT', dokumentNummer: 'AG-2026-0002' } });
        await pdfExportStarten(user, true);

        await waitFor(() => expect(aufrufeAn('/api/dokument-generator/pdf')).toHaveLength(1));
        expect(screen.queryByRole('dialog', { name: 'Dokument exportieren?' })).not.toBeInTheDocument();
        expect(aufrufeAn('/api/ausgangs-dokumente/1/buchen')).toHaveLength(0);
    });
});

describe('E-Mail-Versand einer Rechnung', () => {
    it('bucht beim Öffnen des Mailfensters noch nicht und sperrt Vorschau und Entwurf', async () => {
        const user = userEvent.setup();
        starte();
        await emailStarten(user);

        await screen.findByTestId('mailfenster');
        expect(aufrufeAn('/api/ausgangs-dokumente/1/buchen')).toHaveLength(0);
        // Ungebuchte Rechnung wird noch nicht für die Offenen Posten gespeichert.
        expect(aufrufeAn('/api/ausgangs-dokumente/1/pdf-speichern')).toHaveLength(0);
        expect(mailfenster.props?.vorDemSenden).toBeTypeOf('function');
        expect(mailfenster.props?.anhangVorschauGesperrt).toMatch(/erst nach dem Senden/);
        expect(mailfenster.props?.entwurfSpeichern).toBe(false);
    });

    it('bucht beim Senden und speichert danach das PDF', async () => {
        const user = userEvent.setup();
        starte();
        await emailStarten(user);
        await screen.findByTestId('mailfenster');

        let ergebnis: Awaited<ReturnType<NonNullable<MailfensterProps['vorDemSenden']>>> | undefined;
        await act(async () => { ergebnis = await mailfenster.props!.vorDemSenden!(); });

        expect(ergebnis?.weiter).toBe(true);
        expect(ergebnis?.hinweisBeiSendefehler).toMatch(/bereits gebucht/);
        expect(aufrufeAn('/api/ausgangs-dokumente/1/buchen')).toHaveLength(1);
        expect(index('/api/ausgangs-dokumente/1/buchen')).toBeLessThan(index('/api/ausgangs-dokumente/1/pdf-speichern'));
    });

    it('sendet nicht, wenn die Buchung scheitert', async () => {
        const user = userEvent.setup();
        starte({ buchenOk: false });
        await emailStarten(user);
        await screen.findByTestId('mailfenster');

        let ergebnis: Awaited<ReturnType<NonNullable<MailfensterProps['vorDemSenden']>>> | undefined;
        await act(async () => { ergebnis = await mailfenster.props!.vorDemSenden!(); });

        expect(ergebnis?.weiter).toBe(false);
        expect(await screen.findByText(/Dokument konnte nicht gebucht werden/)).toBeInTheDocument();
        expect(aufrufeAn('/api/ausgangs-dokumente/1/pdf-speichern')).toHaveLength(0);
    });

    it('sendet nicht, wenn sich der Betrag beim Buchen geändert hat, und sagt, dass gebucht ist', async () => {
        const user = userEvent.setup();
        starte({ dokument: { typ: 'SCHLUSSRECHNUNG' }, nettoNachBuchung: 812.5 });
        await emailStarten(user);
        await screen.findByTestId('mailfenster');

        let ergebnis: Awaited<ReturnType<NonNullable<MailfensterProps['vorDemSenden']>>> | undefined;
        await act(async () => { ergebnis = await mailfenster.props!.vorDemSenden!(); });

        expect(ergebnis?.weiter).toBe(false);
        expect(await screen.findByText(/Betrag der Rechnung hat sich inzwischen geändert/)).toHaveTextContent(/Die Rechnung ist jetzt gebucht/);
        expect(aufrufeAn('/api/ausgangs-dokumente/1/buchen')).toHaveLength(1);
        // Das alte PDF wird nicht als Rechnungs-PDF abgelegt.
        expect(aufrufeAn('/api/ausgangs-dokumente/1/pdf-speichern')).toHaveLength(0);
    });

    it.each([
        ['die Umsatzsteuer', { steuerart: 'KLEINUNTERNEHMER', mwstSatz: 0, betragBrutto: 1000 }, /Die Umsatzsteuer der Rechnung wurde inzwischen geändert/],
        ['der Bruttobetrag', { betragBrutto: 1160, mwstSatz: 0.16 }, /Die Umsatzsteuer der Rechnung wurde inzwischen geändert/],
    ])('verschickt das alte PDF nicht, wenn sich %s geändert hat', async (_was, nachBuchung, text) => {
        const user = userEvent.setup();
        starte({ dokument: { betragBrutto: 1190 }, nachBuchung });
        await emailStarten(user);
        await screen.findByTestId('mailfenster');

        let ergebnis: Awaited<ReturnType<NonNullable<MailfensterProps['vorDemSenden']>>> | undefined;
        await act(async () => { ergebnis = await mailfenster.props!.vorDemSenden!(); });

        expect(ergebnis?.weiter).toBe(false);
        expect(await screen.findByText(text)).toHaveTextContent(/Die Rechnung ist jetzt gebucht/);
        expect(aufrufeAn('/api/ausgangs-dokumente/1/pdf-speichern')).toHaveLength(0);
    });

    it('lehnt der Server das Buchen ab, kommt sein Satz an, das Mailfenster bleibt offen und das Umstellen wird angeboten', async () => {
        const user = userEvent.setup();
        const grund = 'In diesem Auftrag gibt es schon eine Rechnung mit anderer Umsatzsteuer. Stell die Umsatzsteuer erst um.';
        starte({
            buchenFehler: {
                text: JSON.stringify({ status: 400, message: grund }),
                danach: { steuerartVorschlag: 'KLEINUNTERNEHMER', steuerartVorschlagGrund: 'VORGANG' },
            },
        });
        await emailStarten(user);
        await screen.findByTestId('mailfenster');

        let ergebnis: Awaited<ReturnType<NonNullable<MailfensterProps['vorDemSenden']>>> | undefined;
        await act(async () => { ergebnis = await mailfenster.props!.vorDemSenden!(); });

        expect(ergebnis?.weiter).toBe(false);
        const meldung = await screen.findByText(/Dokument konnte nicht gebucht werden/);
        expect(meldung).toHaveTextContent(grund);
        expect(meldung).not.toHaveTextContent(/[{}]/);
        expect(screen.getByTestId('mailfenster')).toBeInTheDocument();
        expect(await screen.findByRole('button', { name: 'Umsatzsteuer umstellen' })).toBeEnabled();
    });

    it('sperrt „Umsatzsteuer umstellen“, solange die E-Mail vorbereitet wird', async () => {
        const user = userEvent.setup();
        let freigeben = () => { };
        starte({
            dokument: { steuerartVorschlag: 'KLEINUNTERNEHMER', steuerartVorschlagGrund: 'FIRMENEINSTELLUNG' },
            vorlageWartet: new Promise<void>(fertig => { freigeben = fertig; }),
        });
        const umstellen = await screen.findByRole('button', { name: 'Umsatzsteuer umstellen' });
        expect(umstellen).toBeEnabled();
        await emailStarten(user);

        // Gespeichert und PDF erzeugt, nur die Vorlage fehlt noch.
        await waitFor(() => expect(aufrufeAn('/api/email/template')).toHaveLength(1));
        expect(screen.getByRole('button', { name: 'Umsatzsteuer umstellen', hidden: true })).toBeDisabled();

        freigeben();
        await screen.findByTestId('mailfenster');
        await waitFor(() => expect(screen.getByRole('button', { name: 'Umsatzsteuer umstellen', hidden: true })).toBeEnabled());
    });

    it('sendet trotzdem, wenn nur das Ablegen des PDFs scheitert, und warnt', async () => {
        const user = userEvent.setup();
        starte({ pdfSpeichernOk: false });
        await emailStarten(user);
        await screen.findByTestId('mailfenster');

        let ergebnis: Awaited<ReturnType<NonNullable<MailfensterProps['vorDemSenden']>>> | undefined;
        await act(async () => { ergebnis = await mailfenster.props!.vorDemSenden!(); });

        expect(ergebnis?.weiter).toBe(true);
        expect(await screen.findByText(/PDF konnte aber nicht bei den Offenen Posten abgelegt werden/)).toBeInTheDocument();
    });

    it('verlangt, dass das Rechnungs-PDF angehängt bleibt', async () => {
        const user = userEvent.setup();
        starte();
        await emailStarten(user);
        await screen.findByTestId('mailfenster');

        expect(mailfenster.props?.pflichtanhangHinweis).toMatch(/muss angehängt bleiben/);
    });

    it('bucht beim Schließen ohne Senden nichts', async () => {
        const user = userEvent.setup();
        starte();
        await emailStarten(user);
        await screen.findByTestId('mailfenster');

        act(() => mailfenster.props!.onClose());

        await waitFor(() => expect(screen.queryByTestId('mailfenster')).not.toBeInTheDocument());
        expect(aufrufeAn('/api/ausgangs-dokumente/1/buchen')).toHaveLength(0);
    });
});

describe('E-Mail-Versand eines Angebots', () => {
    const angebot = { typ: 'ANGEBOT', dokumentNummer: 'AG-2026-0002' };

    function templateAnfrage(): Record<string, unknown> {
        const init = aufrufeAn('/api/email/template')[0];
        return JSON.parse(init!.body as string);
    }

    it('„Nein“ verschickt ohne Link: keine Gültigkeitsfrage, mitFreigabe=false', async () => {
        const user = userEvent.setup();
        starte({ dokument: angebot });
        await emailStarten(user, true);

        const wahl = await screen.findByRole('dialog', { name: /online annehmen können/ });
        await user.click(within(wahl).getByRole('button', { name: /Nein, nur das PDF schicken/ }));

        await screen.findByTestId('mailfenster');
        expect(screen.queryByText('Wie lange soll der Annahme-Link gültig sein?')).not.toBeInTheDocument();
        expect(templateAnfrage().mitFreigabe).toBe(false);
        expect(await mailfenster.props!.vorDemSenden!()).toEqual({ weiter: true });
        expect(aufrufeAn('/api/ausgangs-dokumente/1/buchen')).toHaveLength(0);
        expect(mailfenster.props?.freigabenAbloesenFuerDokumentId).toBeUndefined();
        expect(mailfenster.props?.entwurfSpeichern).toBe(true);
    });

    it('schickt die Anrede als Rohwert, die Briefanrede baut das Backend', async () => {
        const user = userEvent.setup();
        starte({
            dokument: { ...angebot, kundeId: 7 },
            kunde: { name: 'Landkreis Musterstadt', anrede: 'DAMEN_HERREN', ansprechpartner: '' },
        });
        await emailStarten(user, true);
        const wahl = await screen.findByRole('dialog', { name: /online annehmen können/ });
        await user.click(within(wahl).getByRole('button', { name: /Nein, nur das PDF schicken/ }));
        await screen.findByTestId('mailfenster');

        expect(templateAnfrage().anrede).toBe('DAMEN_HERREN');
        expect(templateAnfrage().kundenName).toBe('Landkreis Musterstadt');
        expect(templateAnfrage().ansprechpartner).toBe('');
    });

    it('schickt ohne hinterlegte Anrede null statt eines fertigen Texts', async () => {
        const user = userEvent.setup();
        starte({ dokument: angebot });
        await emailStarten(user, true);
        const wahl = await screen.findByRole('dialog', { name: /online annehmen können/ });
        await user.click(within(wahl).getByRole('button', { name: /Nein, nur das PDF schicken/ }));
        await screen.findByTestId('mailfenster');

        expect(templateAnfrage().anrede).toBeNull();
    });

    it('„Ja“ fragt nach der Gültigkeit und verschickt mit Link', async () => {
        const user = userEvent.setup();
        starte({ dokument: angebot });
        await emailStarten(user, true);

        const wahl = await screen.findByRole('dialog', { name: /online annehmen können/ });
        await user.click(within(wahl).getByRole('button', { name: /Ja, mit Link zum Annehmen/ }));
        await screen.findByText('Wie lange soll der Annahme-Link gültig sein?');
        await user.click(screen.getByRole('button', { name: 'Weiter zum E-Mail-Versand' }));

        await screen.findByTestId('mailfenster');
        expect(templateAnfrage().mitFreigabe).toBe(true);
        expect(templateAnfrage().gueltigkeitTage).toBe(14);
    });

    it('fragt nach, wenn ein alter Online-Link ungültig wird, und gibt die Ablösung an den Versand', async () => {
        const user = userEvent.setup();
        starte({
            dokument: angebot,
            abzuloesende: [{ dokumentId: 2, dokumentNummer: 'AG-2026-0001', dokumentArt: 'Angebot' }],
        });
        await emailStarten(user, true);

        expect(await screen.findByText(/Der Online-Link zu Angebot AG-2026-0001 wird damit ungültig/)).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Trotzdem fortfahren' }));
        // Gilt auch ohne neuen Link.
        const wahl = await screen.findByRole('dialog', { name: /online annehmen können/ });
        await user.click(within(wahl).getByRole('button', { name: /Nein, nur das PDF schicken/ }));

        await screen.findByTestId('mailfenster');
        expect(mailfenster.props?.freigabenAbloesenFuerDokumentId).toBe(1);
        // Ein später aus der Entwurfsliste verschickter Entwurf würde die Ablösung überspringen.
        expect(mailfenster.props?.entwurfSpeichern).toBe(false);
    });

    it('fragt auch beim eigenen älteren Link nach (erneuter Versand)', async () => {
        const user = userEvent.setup();
        starte({
            dokument: angebot,
            abzuloesende: [{ dokumentId: 1, dokumentNummer: 'AG-2026-0002', dokumentArt: 'Angebot', diesesDokument: true }],
        });
        await emailStarten(user, true);

        expect(await screen.findByText(/Der bisherige Online-Link zu diesem Angebot wird damit ungültig/)).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Trotzdem fortfahren' }));
        const wahl = await screen.findByRole('dialog', { name: /online annehmen können/ });
        await user.click(within(wahl).getByRole('button', { name: /Nein, nur das PDF schicken/ }));

        await screen.findByTestId('mailfenster');
        expect(mailfenster.props?.freigabenAbloesenFuerDokumentId).toBe(1);
    });

    it('bricht ab, wenn der Anwender die Ablösung nicht will', async () => {
        const user = userEvent.setup();
        starte({
            dokument: angebot,
            abzuloesende: [{ dokumentId: 2, dokumentNummer: 'AG-2026-0001', dokumentArt: 'Angebot' }],
        });
        await emailStarten(user, true);

        const rueckfrage = await screen.findByRole('dialog', { name: 'Alter Online-Link wird ungültig' });
        await user.click(within(rueckfrage).getByRole('button', { name: 'Abbrechen' }));

        await waitFor(() => expect(screen.queryByText(/wird damit ungültig/)).not.toBeInTheDocument());
        expect(screen.queryByRole('dialog', { name: /online annehmen können/ })).not.toBeInTheDocument();
        expect(screen.queryByTestId('mailfenster')).not.toBeInTheDocument();
        expect(aufrufeAn('/api/email/template')).toHaveLength(0);
    });
});

describe('Buchen einer einfachen Rechnung, die den Auftrag abschliesst', () => {
    // Abrechnungsverlauf am Angebot 10: nur die Rechnung selbst, keine Vorrechnungen.
    const VERLAUF = {
        basisdokumentId: 10, basisdokumentNummer: 'AN-2026-0010', basisdokumentTyp: 'ANGEBOT',
        basisdokumentBetragNetto: 1000, bereitsAbgerechnet: 1000, restbetrag: 0,
        positionen: [{ id: 1, dokumentNummer: 'RE-2026-0001', typ: 'RECHNUNG', datum: HEUTE_ISO, betragNetto: 1000, storniert: false }],
        basisdokumentPositionenJson: JSON.stringify({ blocks: [], globalRabatt: 0 }),
    };

    function starteMitVerlauf(positionenJson: string) {
        const basis = mockFetch({ dokument: { vorgaengerId: 10, positionenJson } });
        fetchMock = vi.fn((url: string, init?: RequestInit) => (
            url === '/api/ausgangs-dokumente/10/abrechnungsverlauf' ? jsonAntwort(VERLAUF) : basis(url, init)
        )) as unknown as ReturnType<typeof mockFetch>;
        global.fetch = fetchMock as unknown as typeof fetch;
        return render(
            <MemoryRouter initialEntries={['/dokumente/1']}>
                <ConfirmProvider>
                    <ToastProvider>
                        <DocumentEditor dokumentId={1} onClose={() => { }} />
                    </ToastProvider>
                </ConfirmProvider>
            </MemoryRouter>
        );
    }

    async function exportierenUndBuchen(user: ReturnType<typeof userEvent.setup>) {
        await waitFor(() => expect(aufrufeAn('/api/ausgangs-dokumente/10/abrechnungsverlauf').length).toBeGreaterThan(0));
        await pdfExportStarten(user);
        const warnung = await screen.findByRole('dialog', { name: 'Dokument exportieren?' });
        await user.click(within(warnung).getByRole('button', { name: 'Exportieren & Buchen' }));
        await waitFor(() => expect(aufrufeAn('/api/ausgangs-dokumente/1/buchen')).toHaveLength(1));
    }

    function puts(): Array<Record<string, unknown>> {
        return aufrufeAn('/api/ausgangs-dokumente/1')
            .filter(init => init?.method === 'PUT')
            .map(init => JSON.parse(init!.body as string));
    }

    it('traegt das fehlende Kennzeichen vor dem Buchen nach, auch ohne Aenderung', async () => {
        const user = userEvent.setup();
        starteMitVerlauf(JSON.stringify({ blocks: [], globalRabatt: 0 }));
        await exportierenUndBuchen(user);

        expect(puts().length).toBeGreaterThan(0);
        expect(JSON.parse(puts().at(-1)!.positionenJson as string).schliesstAuftragAb).toBe(true);
        const letzterPut = fetchMock.mock.calls.map((c, i) => [c, i] as const)
            .filter(([c]) => c[0] === '/api/ausgangs-dokumente/1' && (c[1] as RequestInit | undefined)?.method === 'PUT')
            .at(-1)![1];
        expect(letzterPut).toBeLessThan(index('/api/ausgangs-dokumente/1/buchen'));
        // Export speichert schon selbst vor dem Buchen; das Nachtragen darf
        // kein zweites Speichern ausloesen.
        expect(puts()).toHaveLength(1);
    });
});

describe('E-Rechnung, die der Server ablehnt', () => {
    const GRUND = 'Beim Kunden fehlt die USt-IdNr. Trag sie beim Kunden ein.';

    it('Mailfenster: sagt den Grund und geht nicht mit dem alten PDF auf', async () => {
        const user = userEvent.setup();
        starte({ eRechnungFehler: GRUND });
        // Vorher war das Mailfenster schon einmal mit dem normalen PDF offen.
        await emailStarten(user);
        await screen.findByTestId('mailfenster');
        await act(async () => { mailfenster.props!.onClose(); });
        await kopfAktion(user, 'Versenden', /Per E-Mail senden/);
        await user.click(await screen.findByText('ZUGFeRD PDF'));

        expect(await screen.findByText(new RegExp(GRUND))).toBeInTheDocument();
        expect(aufrufeAn('/api/dokument-generator/zugferd-pdf')).toHaveLength(1);
        expect(screen.queryByTestId('mailfenster')).not.toBeInTheDocument();
        expect(aufrufeAn('/api/ausgangs-dokumente/1/buchen')).toHaveLength(0);
    });

    it('Herunterladen: sagt den Grund und lädt nichts herunter', async () => {
        const user = userEvent.setup();
        starte({ dokument: { gebucht: true }, eRechnungFehler: GRUND });
        await warteAufEditor();
        await kopfAktion(user, 'Versenden', /PDF herunterladen/);
        const herunterladen = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => { });
        await user.click(await screen.findByText('ZUGFeRD PDF'));
        expect(await screen.findByText(new RegExp(GRUND))).toBeInTheDocument();
        expect(aufrufeAn('/api/dokument-generator/zugferd-pdf')).toHaveLength(1);
        expect(herunterladen).not.toHaveBeenCalled();
        herunterladen.mockRestore();
    });
});
