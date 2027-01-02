import { act, cleanup, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { LESE_GRENZE_MS } from '../../../components/dokumentPruefen/lesen';
import type { Beleg } from '../../../types';
import { json } from '../../kasse/kasseTestdaten';
import { pdf, waehle, zeigeFenster } from '../../lieferanten/dokumente/hochladen/fensterTesthilfe';
import { beleg, belegSeite, stubbeBelege } from '../belegTestdaten';
import { KI_NACHFRAGE_MS } from '../useBelegListe';
import { BelegHochladenFenster } from './BelegHochladenFenster';

/** „Beleg hochladen“: dasselbe Fenster wie bei Rechnungen, der Beleg liegt aber schon nach dem Hochladen im Eingang. Nur Dummy-Daten. */
const ki = vi.hoisted(() => ({ aktiv: true }));
vi.mock('../../ki/useKiAktiv', async (original) => ({ ...await original<object>(), useKiFunktionAktiv: () => ki.aktiv }));
vi.mock('../../../components/ui/PdfCanvasViewer', () => ({ PdfCanvasViewer: ({ url }: { url: string }) => <div data-testid="pdf">{url}</div> }));

const liestNoch = beleg({ id: 7, belegNummer: null, belegDatum: null, betragBrutto: null, lieferantName: null, mimeType: 'application/pdf', dokumentTyp: null, kiAnalyseStatus: 'PENDING', seite: 'BELEGE' });
const gelesen = beleg({ ...liestNoch, belegNummer: 'Q-1', belegDatum: '2026-09-09', betragBrutto: 119, betragNetto: 100, mwstSatz: 19, dokumentTyp: 'BELEG', zahlungsart: 'EC-Karte', gegenpartei: 'Tankstelle Beispiel', kiAnalyseStatus: 'DONE' });

let stand: Beleg;
let hochladen: () => Response | Promise<Response>;
const gespeichert: Record<string, unknown>[] = [];
beforeEach(() => {
    ki.aktiv = true;
    stand = liestNoch;
    hochladen = () => json(liestNoch);
    gespeichert.length = 0;
    vi.useFakeTimers({ shouldAdvanceTime: true });
});
afterEach(() => { cleanup(); vi.useRealTimers(); vi.unstubAllGlobals(); vi.restoreAllMocks(); });

function oeffne() {
    const uploads: FormData[] = [];
    stubbeBelege({
        liste: () => belegSeite([]),
        sonst: (url, init) => {
            if (url.pathname === '/api/buchhaltung/belege' && init?.method === 'POST') { uploads.push(init.body as FormData); return hochladen(); }
            if (url.pathname === '/api/buchhaltung/kasse/saldo') return json({ saldo: 300, mindestbestand: 0 });
            if (url.pathname === '/api/lieferanten') return json({ lieferanten: [], gesamt: 0 });
            if (url.pathname !== '/api/buchhaltung/belege/7') return undefined;
            if (init?.method !== 'PUT') return json(stand);
            gespeichert.push(JSON.parse(String(init.body)) as Record<string, unknown>);
            return json({ ...stand, ...gespeichert.at(-1), status: 'VALIDIERT' });
        },
    });
    const onClose = vi.fn();
    const onGeaendert = vi.fn();
    zeigeFenster(<BelegHochladenFenster stammdaten={{ sachkonten: [], zahlungsarten: [{ name: 'EC-Karte' }, { name: 'Bar' }] as never }} onClose={onClose} onGeaendert={onGeaendert} />);
    return { uploads, onClose, onGeaendert };
}
const fenster = () => screen.getByRole('dialog', { name: 'Beleg hochladen' });
const takt = (ms = KI_NACHFRAGE_MS) => act(async () => { await vi.advanceTimersByTimeAsync(ms); });

it('zeigt erst die Datei und „Analysiere …“, dann die gelesenen Angaben; eine Korrektur geht so an den Server', async () => {
    const { uploads, onClose, onGeaendert } = oeffne();
    expect(within(fenster()).getByRole('button', { name: 'Datei auswählen' })).toBeInTheDocument();
    waehle('Belegdatei', pdf('quittung.pdf'));
    expect(await screen.findByText('Analysiere Datei mit KI …')).toBeInTheDocument();
    expect(await screen.findByTestId('pdf')).toHaveTextContent('blob:');
    expect((uploads[0].get('datei') as File).name).toBe('quittung.pdf');
    expect(onGeaendert).toHaveBeenCalledTimes(1);

    stand = gelesen;
    await takt();
    fireEvent.click(await screen.findByRole('button', { name: 'Angaben bearbeiten' }));
    fireEvent.change(screen.getByLabelText(/^Betrag/), { target: { value: '191' } });
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(gespeichert[0]).toMatchObject({ status: 'VALIDIERT', betragBrutto: 191 });
    expect(screen.queryByText(/liegt unter „Noch zu prüfen“/)).toBeNull();
});

it('„Angaben selbst eintragen“ beendet das Warten, die KI überschreibt danach nichts Getipptes', async () => {
    oeffne();
    waehle('Belegdatei', pdf());
    fireEvent.click(await screen.findByRole('button', { name: 'Angaben selbst eintragen' }));
    const betrag = await screen.findByLabelText(/^Betrag/);
    fireEvent.change(betrag, { target: { value: '55' } });
    stand = gelesen;
    await takt();
    await takt();
    expect(betrag).toHaveValue('55');
});

it('wartet höchstens 90 Sekunden', async () => {
    oeffne();
    waehle('Belegdatei', pdf());
    await screen.findByText('Analysiere Datei mit KI …');
    await takt(LESE_GRENZE_MS);
    expect(screen.queryByText('Analysiere Datei mit KI …')).toBeNull();
    expect(await screen.findByLabelText(/^Betrag/)).toBeInTheDocument();
});

it('ohne KI steht nichts von der KI da, die Angaben trägt man selbst ein', async () => {
    ki.aktiv = false;
    hochladen = () => json({ ...liestNoch, kiAnalyseStatus: 'FAILED' });
    stand = { ...liestNoch, kiAnalyseStatus: 'FAILED', kiFehlerText: 'GeminiException: 401' } as Beleg;
    oeffne();
    waehle('Belegdatei', pdf());
    expect(await screen.findByText('Die KI ist aus. Trag die Angaben selbst ein.')).toBeInTheDocument();
    expect(screen.queryByText(/GeminiException|konnte den Beleg nicht lesen/)).toBeNull();
});

it('scheitert das Hochladen, bleibt die Datei gewählt und es geht noch einmal', async () => {
    hochladen = () => json({ message: 'Die Datei ist zu groß.' }, 413);
    const { uploads, onGeaendert } = oeffne();
    waehle('Belegdatei', pdf());
    expect(await within(fenster()).findByRole('alert')).toHaveTextContent('Die Datei ist zu groß.');
    expect(onGeaendert).not.toHaveBeenCalled();
    hochladen = () => json(liestNoch);
    fireEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
    expect(await screen.findByText('Analysiere Datei mit KI …')).toBeInTheDocument();
    expect(uploads).toHaveLength(2);
});

it('solange hochgeladen wird, schließt nichts das Fenster', async () => {
    hochladen = () => new Promise<Response>(() => undefined);
    const { onClose } = oeffne();
    waehle('Belegdatei', pdf());
    expect(await screen.findByText('Beleg wird hochgeladen …')).toBeInTheDocument();
    fireEvent.keyDown(fenster(), { key: 'Escape' });
    expect(onClose).not.toHaveBeenCalled();
});

it('sagt beim Schließen, wo der Beleg liegt', async () => {
    const { onClose, onGeaendert } = oeffne();
    waehle('Belegdatei', pdf());
    await screen.findByText('Analysiere Datei mit KI …');
    fireEvent.click(within(fenster()).getAllByRole('button', { name: 'Schließen' })[0]);
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(screen.getByText('Der Beleg liegt unter „Noch zu prüfen“.')).toBeInTheDocument();
    expect(onGeaendert).toHaveBeenCalledTimes(2);
});

it('erklärt, warum ein Beleg nach dem Lesen verworfen ist', async () => {
    const { onClose } = oeffne();
    waehle('Belegdatei', pdf());
    await screen.findByText('Analysiere Datei mit KI …');
    stand = { ...gelesen, status: 'VERWORFEN', dokumentTyp: 'LIEFERSCHEIN' };
    await takt();
    expect(await screen.findByRole('heading', { name: 'Der Beleg wurde nicht angenommen' })).toBeInTheDocument();
    expect(screen.getByText(/Erkannt wurde: Lieferschein/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: 'Speichern' })).toBeNull();
    fireEvent.click(within(fenster()).getAllByRole('button', { name: 'Schließen' })[0]);
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(screen.queryByText(/liegt unter „Noch zu prüfen“/)).toBeNull();
});

it('ist der Beleg schon verworfen, fragt „Schließen“ nicht mehr nach den getippten Angaben', async () => {
    const { onClose } = oeffne();
    waehle('Belegdatei', pdf());
    fireEvent.click(await screen.findByRole('button', { name: 'Angaben selbst eintragen' }));
    fireEvent.change(await screen.findByLabelText(/^Betrag/), { target: { value: '55' } });
    stand = { ...gelesen, status: 'VERWORFEN', dokumentTyp: 'LIEFERSCHEIN' };
    await takt();
    await screen.findByRole('heading', { name: 'Der Beleg wurde nicht angenommen' });
    fireEvent.click(within(fenster()).getAllByRole('button', { name: 'Schließen' })[0]);
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect(screen.queryByRole('button', { name: 'Weiter bearbeiten' })).toBeNull();
});
