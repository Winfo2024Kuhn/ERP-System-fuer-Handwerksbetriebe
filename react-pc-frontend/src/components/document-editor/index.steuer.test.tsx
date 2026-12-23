import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { MemoryRouter } from 'react-router-dom';
import { ToastProvider } from '../ui/toast';
import { ConfirmProvider } from '../ui/confirm-dialog';
import DocumentEditor from './index';
import { kopfAktion } from './kopfleisteTestHilfe';

/**
 * Umsatzsteuer im Dokumenteditor (§ 19 UStG): Die Steuerart kommt vom Dokument, bei
 * neuen Dokumenten aus der Firma. Fehlt sie, gibt es keine Summe und kein PDF.
 * Nur Dummy-Daten (DSGVO).
 */

vi.mock('../../lib/scrollInDenBlick', () => ({ scrolleMittigInDenBlick: vi.fn() }));

const HINWEIS = 'Steuerfrei als Kleinunternehmer nach § 19 UStG.';
const OHNE_STEUER = { steuerart: 'KLEINUNTERNEHMER', mwstSatz: 0, steuerHinweis: HINWEIS };
const MIT_STEUER = { steuerart: 'REGEL', mwstSatz: 0.19, steuerHinweis: null };

const dokument = {
    id: 1, typ: 'ANGEBOT', dokumentNummer: 'AG-2026-0001', datum: '2026-12-01', betreff: 'Geländer', betragNetto: 3200,
    positionenJson: JSON.stringify({ blocks: [{ id: 's1', type: 'SERVICE', title: 'Geländer', quantity: 1, unit: 'psch', price: 3200, fontSize: 10 }], globalRabatt: 0 }),
    kundenName: 'Max Mustermann', gebucht: false, storniert: false, bearbeitbar: true, zahlungszielTage: 14,
    steuerartVorschlag: null, steuerartSperrgrund: null,
};

function antwort(body: unknown, status = 200) {
    return Promise.resolve({
        ok: status < 400, status, headers: new Headers({ 'content-type': 'application/json' }),
        json: () => Promise.resolve(body), text: () => Promise.resolve(JSON.stringify(body)),
        blob: () => Promise.resolve(new Blob(['%PDF-1.4'], { type: 'application/pdf' })),
    });
}

interface Einstellungen {
    abweichung?: Record<string, unknown>;
    /** Antworten auf GET /api/firma/umsatzsteuer, der Reihe nach; die letzte gilt weiter. */
    firma?: Array<{ body: unknown; status?: number }>;
    umstellen?: { body: unknown; status?: number };
    /** Hält die Antwort auf das Umstellen zurück, bis der Test sie freigibt. */
    umstellenWartet?: Promise<void>;
}

function starte({ abweichung = {}, firma = [{ body: { steuerart: 'REGEL', satz: 0.19, hinweis: null } }], umstellen, umstellenWartet }: Einstellungen, neu = false) {
    let stand: Record<string, unknown> = { ...dokument, ...MIT_STEUER, ...abweichung };
    let firmaAbruf = 0;
    const fetchMock = vi.fn((url: string, init?: RequestInit) => {
        if (url === '/api/firma/umsatzsteuer') {
            const a = firma[Math.min(firmaAbruf++, firma.length - 1)];
            return antwort(a.body, a.status);
        }
        if (url === '/api/ausgangs-dokumente/1/steuerart') {
            const a = umstellen ?? { body: { ...stand, ...OHNE_STEUER, steuerartVorschlag: null } };
            return umstellenWartet ? umstellenWartet.then(() => antwort(a.body, a.status)) : antwort(a.body, a.status);
        }
        if (url === '/api/ausgangs-dokumente/1' && init?.method === 'PUT') {
            stand = { ...stand, ...JSON.parse(init.body as string) };
            return antwort(stand);
        }
        if (url === '/api/ausgangs-dokumente/1') return antwort(stand);
        if (url.startsWith('/api/formulare/templates/selection')) return antwort({ templateName: null });
        return antwort([]);
    });
    global.fetch = fetchMock as unknown as typeof fetch;
    render(
        <MemoryRouter initialEntries={['/dokument-editor']}>
            <ConfirmProvider><ToastProvider>
                <DocumentEditor dokumentId={neu ? undefined : 1} initialDokumentTyp="ANGEBOT" onClose={() => { }} />
            </ToastProvider></ConfirmProvider>
        </MemoryRouter>,
    );
    return (pfad: string) => fetchMock.mock.calls.filter(([url]) => url === pfad).map(([, init]) => init as RequestInit | undefined);
}

const zeile = () => screen.getByTestId('summenzeile');

beforeEach(() => {
    global.URL.createObjectURL = vi.fn(() => 'blob:test');
    global.URL.revokeObjectURL = vi.fn();
});

describe('DocumentEditor – Umsatzsteuer des Dokuments', () => {
    it('Kleinunternehmer: 3.200 € bleiben 3.200 €, die Steuerart geht ins PDF', async () => {
        const aufrufe = starte({ abweichung: OHNE_STEUER });

        await waitFor(() => expect(zeile()).toHaveTextContent(/Gesamt:3\.200,00 €/));
        expect(await screen.findByText(HINWEIS)).toBeInTheDocument();
        expect(zeile()).not.toHaveTextContent('MwSt');
        await waitFor(() => expect(aufrufe('/api/dokument-generator/preview').length).toBeGreaterThan(0));
        const anfrage = JSON.parse(aufrufe('/api/dokument-generator/preview').at(-1)!.body as string);
        expect(anfrage.steuerart).toBe('KLEINUNTERNEHMER');
        expect(anfrage.standId).toBeNull();
        expect(aufrufe('/api/firma/umsatzsteuer')).toHaveLength(0);
    });

    it('mit Umsatzsteuer bleibt alles wie bisher', async () => {
        starte({});
        await waitFor(() => expect(zeile()).toHaveTextContent(/Netto:3\.200,00 €MwSt 19\s%:608,00 €Brutto:3\.808,00 €/));
        expect(screen.queryByRole('button', { name: 'Umsatzsteuer umstellen' })).not.toBeInTheDocument();
    });
});

describe('DocumentEditor – neues Dokument', () => {
    it('nimmt die Einstellung der Firma', async () => {
        starte({ firma: [{ body: { steuerart: 'KLEINUNTERNEHMER', satz: 0, hinweis: HINWEIS } }] }, true);
        await waitFor(() => expect(zeile()).toHaveTextContent('Gesamt:'));
        expect(zeile()).not.toHaveTextContent('MwSt');
    });

    it('rechnet nie still mit 19 %, wenn das Laden scheitert: keine Summe, Versand gesperrt, „Neu laden“ hilft', async () => {
        const user = userEvent.setup();
        const aufrufe = starte({
            firma: [{ body: { message: 'Die Umsatzsteuer konnte nicht geladen werden.' }, status: 500 }, { body: { steuerart: 'REGEL', satz: 0.19, hinweis: null } }],
        }, true);

        expect(await screen.findByText('Die Umsatzsteuer konnte nicht geladen werden. Bis dahin gibt es keine Summe, kein PDF und keinen Versand.')).toBeInTheDocument();
        expect(zeile()).toHaveTextContent('Summe fehlt: Umsatzsteuer nicht geladen');
        expect(aufrufe('/api/dokument-generator/preview')).toHaveLength(0);

        await user.click(screen.getByRole('button', { name: 'Versenden' }));
        for (const name of [/PDF herunterladen/, /Per E-Mail senden/]) {
            const eintrag = await screen.findByRole('menuitem', { name });
            expect(eintrag).toHaveAttribute('aria-disabled', 'true');
            expect(eintrag).toHaveTextContent('Geht erst, wenn die Umsatzsteuer geladen ist.');
        }
        await user.keyboard('{Escape}');

        await user.click(screen.getByRole('button', { name: 'Neu laden' }));
        await waitFor(() => expect(zeile()).toHaveTextContent('Brutto:'));
        await waitFor(() => expect(aufrufe('/api/dokument-generator/preview').length).toBeGreaterThan(0));
    });
});

describe('DocumentEditor – Umsatzsteuer umstellen', () => {
    const VORSCHLAG = { steuerartVorschlag: 'KLEINUNTERNEHMER' };

    it('stellt um, meldet es und zeigt die neue Summe', async () => {
        const user = userEvent.setup();
        const aufrufe = starte({ abweichung: VORSCHLAG });

        await user.click(await screen.findByRole('button', { name: 'Umsatzsteuer umstellen' }));

        expect(await screen.findByText('Umsatzsteuer umgestellt. Das Dokument rechnet jetzt ohne Umsatzsteuer.')).toBeInTheDocument();
        const anfrage = aufrufe('/api/ausgangs-dokumente/1/steuerart')[0];
        expect(anfrage?.method).toBe('PUT');
        expect(JSON.parse(anfrage?.body as string)).toEqual({ steuerart: 'KLEINUNTERNEHMER' });
        expect(zeile()).toHaveTextContent(/Gesamt:3\.200,00 €/);
        expect(screen.queryByRole('button', { name: 'Umsatzsteuer umstellen' })).not.toBeInTheDocument();
    });

    it('speichert ungespeicherte Änderungen vorher, damit nichts verloren geht', async () => {
        const user = userEvent.setup();
        const aufrufe = starte({ abweichung: VORSCHLAG });
        await screen.findByRole('button', { name: 'Umsatzsteuer umstellen' });

        await kopfAktion(user, 'Einfügen', /Trennlinie/);
        await user.click(screen.getByRole('button', { name: 'Umsatzsteuer umstellen' }));

        await waitFor(() => expect(aufrufe('/api/ausgangs-dokumente/1/steuerart')).toHaveLength(1));
        const gespeichert = aufrufe('/api/ausgangs-dokumente/1').find(init => init?.method === 'PUT');
        expect(JSON.parse(gespeichert!.body as string).positionenJson).toContain('SEPARATOR');
    });

    it('zeigt die Meldung des Servers und lässt das Dokument, wie es ist', async () => {
        const user = userEvent.setup();
        starte({ abweichung: VORSCHLAG, umstellen: { body: { message: 'Diese Art der Umsatzsteuer passt nicht zur Einstellung unter Firma.' }, status: 400 } });

        await user.click(await screen.findByRole('button', { name: 'Umsatzsteuer umstellen' }));

        expect(await screen.findByText('Diese Art der Umsatzsteuer passt nicht zur Einstellung unter Firma.')).toBeInTheDocument();
        expect(zeile()).toHaveTextContent('MwSt');
        expect(screen.getByRole('button', { name: 'Umsatzsteuer umstellen' })).toBeEnabled();
    });

    it('ist mit Sperrgrund gesperrt', async () => {
        starte({ abweichung: { ...VORSCHLAG, steuerartSperrgrund: 'In diesem Auftrag gibt es schon eine Rechnung mit anderer Umsatzsteuer.' } });
        expect(await screen.findByRole('button', { name: 'Umsatzsteuer umstellen' })).toBeDisabled();
        expect(screen.getByText('In diesem Auftrag gibt es schon eine Rechnung mit anderer Umsatzsteuer.')).toBeInTheDocument();
    });

    it('sperrt PDF und Versand mit Grund, solange umgestellt wird', async () => {
        const user = userEvent.setup();
        let freigeben = () => { };
        starte({ abweichung: VORSCHLAG, umstellenWartet: new Promise<void>(fertig => { freigeben = fertig; }) });
        await user.click(await screen.findByRole('button', { name: 'Umsatzsteuer umstellen' }));

        await user.click(screen.getByRole('button', { name: 'Versenden' }));
        for (const name of [/PDF herunterladen/, /Per E-Mail senden/]) {
            const eintrag = await screen.findByRole('menuitem', { name });
            expect(eintrag).toHaveAttribute('aria-disabled', 'true');
            expect(eintrag).toHaveTextContent('Die Umsatzsteuer wird gerade umgestellt.');
        }
        await user.keyboard('{Escape}');

        freigeben();
        expect(await screen.findByText(/^Umsatzsteuer umgestellt\./)).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Versenden' }));
        expect(await screen.findByRole('menuitem', { name: /PDF herunterladen/ })).not.toHaveAttribute('aria-disabled', 'true');
    });

    it('sperrt den Versand einer Rechnung, die zur schon gestellten Rechnung im Auftrag nicht passt', async () => {
        const user = userEvent.setup();
        starte({ abweichung: { typ: 'RECHNUNG', ...VORSCHLAG, steuerartVorschlagGrund: 'VORGANG' } });
        expect(await screen.findByText(/In diesem Auftrag gibt es schon eine Rechnung ohne Umsatzsteuer\./)).toBeInTheDocument();
        await user.click(screen.getByRole('button', { name: 'Versenden' }));
        expect(await screen.findByRole('menuitem', { name: /Per E-Mail senden/ })).toHaveTextContent('Stell zuerst oben die Umsatzsteuer um.');
    });
});
