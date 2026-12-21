/**
 * „In Stammdaten speichern“ für einen Textbaustein aus dem Dokumenteditor.
 * DSGVO: nur Dummy-Daten.
 */
import { afterEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { ToastProvider } from '../../ui/toast';
import { ConfirmProvider } from '../../ui/confirm-dialog';
import { TEST_GRUPPEN, TEST_KATALOG } from '../../textbaustein/__tests__/testdaten';
import { TextbausteinStammdatenDialog } from './TextbausteinStammdatenDialog';
import type { TextbausteinApiDto } from '../types';

const ORIGINAL: TextbausteinApiDto = {
    id: 4,
    name: 'Statik',
    typ: 'FREITEXT',
    beschreibung: 'Hinweis zur Statik',
    html: '<p>{{Anrede}} {{KUNDENNAME}}, die Typenstatik liegt zugrunde.</p>',
    dokumenttypen: ['Angebot'],
    sortOrder: 7,
};
const DOKUMENT_HTML = '<p>Sehr geehrter Herr Max Mustermann, die Typenstatik liegt zugrunde. Zahlbar bis {{ZAHLUNGSZIEL}}.</p>';
/** Ohne ersetzte Platzhalter: hier darf „ändern“ vorbelegt sein. */
const SAUBER: TextbausteinApiDto = { ...ORIGINAL, html: '<p>Die Typenstatik liegt zugrunde.</p>' };
const SAUBER_HTML = '<p>Die Typenstatik liegt zugrunde. Zahlbar bis {{ZAHLUNGSZIEL}}.</p>';

function antwort(body: unknown, status = 200): Response {
    return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
}

function stubFetch(speichern: (url: string, init?: RequestInit) => Response) {
    const fetchMock = vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = String(input);
        if (url === '/api/textbausteine/placeholders') return antwort(TEST_KATALOG);
        if (url === '/api/textbausteine/dokumenttyp-gruppen') return antwort(TEST_GRUPPEN);
        return speichern(url, init);
    });
    vi.stubGlobal('fetch', fetchMock);
    return fetchMock;
}

function zeige(original: TextbausteinApiDto | null = ORIGINAL, html = DOKUMENT_HTML) {
    const onGespeichert = vi.fn();
    const onSchliessen = vi.fn();
    render(
        <ToastProvider>
            <ConfirmProvider>
                <TextbausteinStammdatenDialog
                    html={html}
                    original={original ?? undefined}
                    dokumentart="Rechnung"
                    onGespeichert={onGespeichert}
                    onSchliessen={onSchliessen}
                />
            </ConfirmProvider>
        </ToastProvider>,
    );
    return { onGespeichert, onSchliessen };
}

/** Wartet, bis Platzhalter geladen sind und der Bearbeiten-Dialog steht (vorher zeigt er „wird geladen“). */
async function fenster() {
    await screen.findByLabelText(/Name/);
    return screen.getByRole('dialog', { name: 'In Stammdaten speichern' });
}
const gesendet = (fetchMock: ReturnType<typeof stubFetch>, methode: string) =>
    fetchMock.mock.calls.find(([, init]) => init?.method === methode);

afterEach(() => vi.unstubAllGlobals());

describe('TextbausteinStammdatenDialog', () => {
    it('ändert den gespeicherten Textbaustein und behält dessen Angaben', async () => {
        const fetchMock = stubFetch(() => antwort({ ...SAUBER, placeholders: [], dokumenttypen: ['Angebot'] }));
        const { onGespeichert, onSchliessen } = zeige(SAUBER, SAUBER_HTML);
        const dialog = await fenster();
        expect(within(dialog).getByRole('radio', { name: 'Gespeicherten Textbaustein überschreiben' })).toHaveAttribute('aria-checked', 'true');
        expect(screen.getByLabelText(/Name/)).toHaveValue('Statik');
        await waitFor(() => expect(dialog.querySelector('.ProseMirror [data-platzhalter-chip="{{ZAHLUNGSZIEL}}"]')).not.toBeNull());

        fireEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));

        await waitFor(() => expect(onGespeichert).toHaveBeenCalledWith(expect.objectContaining({ id: 4 }), 'aendern'));
        const [url, init] = gesendet(fetchMock, 'PUT')!;
        expect(url).toBe('/api/textbausteine/4');
        const body = JSON.parse(String(init!.body));
        expect(body).toMatchObject({ name: 'Statik', typ: 'FREITEXT', beschreibung: 'Hinweis zur Statik', sortOrder: 7, dokumenttypen: ['Angebot'] });
        expect(body.html).toContain('{{ZAHLUNGSZIEL}}');
        expect(body.html).toContain('Typenstatik');
        expect(screen.queryByRole('alertdialog')).toBeNull();
        expect(await screen.findByText(/Textbaustein „Statik“ in den Stammdaten gespeichert/)).toBeInTheDocument();
        expect(onSchliessen).toHaveBeenCalled();
    });

    it('legt einen neuen Textbaustein mit „(Kopie)“ und der aktuellen Dokumentart an', async () => {
        const fetchMock = stubFetch(() => antwort({ ...ORIGINAL, id: 50, name: 'Statik (Kopie)', placeholders: [], dokumenttypen: ['Rechnung'] }));
        const { onGespeichert } = zeige();
        const dialog = await fenster();

        fireEvent.click(within(dialog).getByRole('radio', { name: 'Als neuen Textbaustein speichern' }));
        expect(screen.getByLabelText(/Name/)).toHaveValue('Statik (Kopie)');
        fireEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));

        await waitFor(() => expect(onGespeichert).toHaveBeenCalledWith(expect.objectContaining({ id: 50 }), 'neu'));
        const [url, init] = gesendet(fetchMock, 'POST')!;
        expect(url).toBe('/api/textbausteine');
        expect(JSON.parse(String(init!.body))).toMatchObject({ name: 'Statik (Kopie)', dokumenttypen: ['Rechnung'], sortOrder: null });
    });

    it('bietet ohne gespeicherten Ursprung nur „neu“ an und verlangt einen Namen', async () => {
        stubFetch(() => antwort({}));
        zeige(null);
        const dialog = await fenster();
        const aendern = within(dialog).getByRole('radio', { name: 'Gespeicherten Textbaustein überschreiben' });
        expect(aendern).toHaveAttribute('aria-disabled', 'true');
        expect(within(dialog).getByRole('radio', { name: 'Als neuen Textbaustein speichern' })).toHaveAttribute('aria-checked', 'true');
        expect(screen.getByLabelText(/Name/)).toHaveValue('');
        expect(within(dialog).queryByText(/standen Platzhalter/)).toBeNull();
    });

    it('weist auf Platzhalter hin, die beim Einfügen durch Werte ersetzt wurden', async () => {
        stubFetch(() => antwort({}));
        zeige();
        const dialog = await fenster();
        expect(within(dialog).getByText(/Im gespeicherten Textbaustein standen Platzhalter: Anrede, Kundenname\./)).toBeInTheDocument();
    });

    it('schlägt bei ersetzten Platzhaltern „neu“ vor und fragt vor dem Überschreiben nach', async () => {
        const fetchMock = stubFetch(() => antwort({ ...ORIGINAL, placeholders: [], dokumenttypen: ['Angebot'] }));
        const { onGespeichert } = zeige();
        const dialog = await fenster();
        expect(within(dialog).getByRole('radio', { name: 'Als neuen Textbaustein speichern' })).toHaveAttribute('aria-checked', 'true');

        fireEvent.click(within(dialog).getByRole('radio', { name: 'Gespeicherten Textbaustein überschreiben' }));
        fireEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        const rueckfrage = await screen.findByText(
            'Im Text stehen jetzt echte Werte statt der Platzhalter Anrede, Kundenname. Diese Werte erscheinen dann in allen künftigen Dokumenten. Trotzdem überschreiben?',
        );
        expect(rueckfrage).toBeInTheDocument();
        const frage = screen.getByRole('dialog', { name: 'Gespeicherten Textbaustein überschreiben?' });
        expect(within(frage).getByRole('button', { name: 'Abbrechen' })).toHaveFocus();
        fireEvent.click(within(frage).getByRole('button', { name: 'Abbrechen' }));
        await waitFor(() => expect(screen.queryByRole('button', { name: 'Trotzdem überschreiben' })).toBeNull());
        expect(gesendet(fetchMock, 'PUT')).toBeUndefined();

        fireEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        fireEvent.click(await screen.findByRole('button', { name: 'Trotzdem überschreiben' }));
        await waitFor(() => expect(onGespeichert).toHaveBeenCalledWith(expect.objectContaining({ id: 4 }), 'aendern'));
        expect(gesendet(fetchMock, 'PUT')![0]).toBe('/api/textbausteine/4');
    });

    it('zeigt die Meldung des Servers und bleibt offen', async () => {
        stubFetch(() => antwort({ message: 'Name ist schon vergeben.' }, 400));
        const { onGespeichert, onSchliessen } = zeige(SAUBER, SAUBER_HTML);
        const dialog = await fenster();
        fireEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Name ist schon vergeben.')).toBeInTheDocument();
        expect(onGespeichert).not.toHaveBeenCalled();
        expect(onSchliessen).not.toHaveBeenCalled();
    });
});
