import { act, fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { antwort, aufrufe, stubbeFetch } from '../../../telefon/telefonTestdaten';
import { LESE_GRENZE_MS } from '../../../../components/dokumentPruefen/lesen';
import { eintrag, NICHTS_GELESEN } from './hochladenTestdaten';
import { gesendet, pdf, waehle, zeigeFenster } from './fensterTesthilfe';
import { LieferantHochladenFenster } from './LieferantHochladenFenster';

/** Dokument beim Lieferanten hochladen, prüfen, speichern. Nur Dummy-Daten. */
const ki = vi.hoisted(() => ({ aktiv: true }));
vi.mock('../../../ki/useKiAktiv', () => ({ useKiFunktionAktiv: () => ki.aktiv, KI_AUS_ERKLAERUNG: 'Ein Administrator schaltet sie ein.' }));
vi.mock('../../../../components/ui/PdfCanvasViewer', () => ({ PdfCanvasViewer: ({ url }: { url: string }) => <div data-testid="pdf">{url}</div> }));

const LESEN = '/api/lieferanten/7/dokumente/analyze';
const SPEICHERN = '/api/lieferanten/7/dokumente/import';
const SAMMEL = [eintrag({ dokumentNummer: 'ER-1' }, btoa('%PDF-1'), '1'), eintrag({ dokumentNummer: 'ER-2', bereitsGezahlt: null }, btoa('%PDF-2'), '2-3'), eintrag({ dokumentNummer: 'ER-3' }, null, '4')];

let lesen: () => Response | Promise<Response>;
let speichern: () => Response;
beforeEach(() => {
    ki.aktiv = true;
    lesen = () => antwort([eintrag()]);
    speichern = () => antwort({ id: 5, typ: 'RECHNUNG' });
});
afterEach(() => { vi.unstubAllGlobals(); vi.restoreAllMocks(); vi.useRealTimers(); });

function zeige() {
    const mock = stubbeFetch((url) => (url.pathname === LESEN ? lesen() : url.pathname === SPEICHERN ? speichern() : undefined));
    const onClose = vi.fn();
    const onGespeichert = vi.fn();
    zeigeFenster(<LieferantHochladenFenster lieferantId={7} onClose={onClose} onGespeichert={onGespeichert} />);
    const gespeichert = () => Promise.all(aufrufe(mock, SPEICHERN, 'POST').map(([, init]) => gesendet(init)));
    return { mock, onClose, onGespeichert, gespeichert };
}
const brutto = () => screen.getByLabelText('Betrag brutto (€)');
const speichernKnopf = (name = 'Speichern') => screen.getByRole('button', { name });

describe('mit KI', () => {
    it('zeigt beim Lesen schon die Datei, füllt vor und schickt genau die Korrektur', async () => {
        let fertig: (r: Response) => void = () => undefined;
        lesen = () => new Promise((r) => { fertig = r; });
        const { onClose, onGespeichert, gespeichert } = zeige();
        waehle('Dokumentdatei', pdf());
        expect(await screen.findByText('Analysiere Datei mit KI …')).toBeInTheDocument();
        expect(await screen.findByTestId('pdf')).toHaveTextContent('blob:http://localhost/datei');
        await act(async () => fertig(antwort([eintrag()])));
        expect(screen.getByText('Von der KI gelesen, bitte prüfen.')).toBeInTheDocument();
        expect(screen.queryByText(/Konfidenz|Quelle:/)).toBeNull();
        expect(brutto()).toHaveValue('119,00');
        fireEvent.change(brutto(), { target: { value: '1.191,50' } });
        fireEvent.click(speichernKnopf());
        await waitFor(() => expect(onClose).toHaveBeenCalled());
        const [{ datei, metadaten }] = await gespeichert();
        expect(datei.name).toBe('rechnung.pdf');
        expect(metadaten).toMatchObject({ dokumentNummer: 'RE-4711', betragBrutto: 1191.5, betragNetto: 100, bereitsGezahlt: false, bankkonto: null });
        expect(onGespeichert).toHaveBeenCalledWith({ id: 5, typ: 'RECHNUNG' });
        expect(screen.getByText('Rechnung RE-4711 gespeichert.')).toBeInTheDocument();
    });

    it('hebt nicht erkannte wichtige Felder hervor und sperrt ohne Nummer', async () => {
        lesen = () => antwort([eintrag({ dokumentNummer: null, dokumentDatum: null })]);
        zeige();
        waehle('Dokumentdatei', pdf());
        expect(await screen.findAllByText('Nicht erkannt, bitte eintragen')).toHaveLength(2);
        expect(speichernKnopf()).toBeDisabled();
        expect(screen.getByText('Trag noch die Rechnungsnummer ein.')).toBeInTheDocument();
        fireEvent.change(screen.getByLabelText('Rechnungsnummer'), { target: { value: 'RE-1' } });
        expect(speichernKnopf()).toBeEnabled();
    });

    it('behält bei 409 die Eingaben und meldet es im Fenster', async () => {
        speichern = () => antwort({ message: 'RE-4711 gibt es bei diesem Lieferanten schon.' }, 409);
        const { onClose } = zeige();
        waehle('Dokumentdatei', pdf());
        await screen.findByLabelText('Betrag brutto (€)');
        fireEvent.change(brutto(), { target: { value: '191' } });
        fireEvent.click(speichernKnopf());
        const dialog = screen.getByRole('dialog');
        expect(await within(dialog).findByRole('alert')).toHaveTextContent('RE-4711 gibt es bei diesem Lieferanten schon.');
        expect(brutto()).toHaveValue('191');
        expect(onClose).not.toHaveBeenCalled();
    });

    it('unlesbare Zahl geht nicht an den Server', async () => {
        const { gespeichert } = zeige();
        waehle('Dokumentdatei', pdf());
        fireEvent.change(await screen.findByLabelText('Betrag brutto (€)'), { target: { value: '19x' } });
        fireEvent.click(speichernKnopf());
        expect(await screen.findByText(/Bitte Betrag brutto als vollständige Zahl/)).toBeInTheDocument();
        expect(await gespeichert()).toHaveLength(0);
    });
});

describe('ohne Ergebnis', () => {
    it('KI aus: gleiche Felder leer, kurzer Hinweis, keine „nicht erkannt“-Marken', async () => {
        ki.aktiv = false;
        lesen = () => antwort([{ pageRange: 'alle', splitPdfBase64: null, analyzeResponse: NICHTS_GELESEN }]);
        zeige();
        waehle('Dokumentdatei', pdf());
        expect(screen.getByText('Datei wird gelesen …')).toBeInTheDocument();
        expect(await screen.findByText('Die KI ist aus. Trag die Angaben selbst ein.')).toBeInTheDocument();
        expect(brutto()).toHaveValue('');
        expect(screen.getByRole('checkbox', { name: 'Bereits bezahlt' })).not.toBeChecked();
        expect(screen.queryByText('Nicht erkannt, bitte eintragen')).toBeNull();
    });

    it('Fehler beim Lesen: Datei und Vorschau bleiben, Meldung als Toast', async () => {
        lesen = () => antwort({ message: 'Das PDF ist beschädigt.' }, 400);
        zeige();
        waehle('Dokumentdatei', pdf('kaputt.pdf'));
        expect(await screen.findByText('Die Datei konnte nicht gelesen werden. Trag die Angaben selbst ein.')).toBeInTheDocument();
        expect(screen.getByText('Das PDF ist beschädigt.')).toBeInTheDocument();
        expect(screen.getByText('kaputt.pdf')).toBeInTheDocument();
        expect(screen.getByTestId('pdf')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Andere Datei' }));
        expect(await screen.findByRole('button', { name: 'Datei auswählen' })).toBeInTheDocument();
    });

    it('„Angaben selbst eintragen“ beendet das Warten, die späte Antwort überschreibt nichts', async () => {
        let fertig: (r: Response) => void = () => undefined;
        lesen = () => new Promise((r) => { fertig = r; });
        zeige();
        waehle('Dokumentdatei', pdf());
        fireEvent.click(await screen.findByRole('button', { name: 'Angaben selbst eintragen' }));
        fireEvent.change(screen.getByLabelText('Rechnungsnummer'), { target: { value: 'VON-HAND' } });
        await act(async () => fertig(antwort([eintrag()])));
        expect(screen.getByLabelText('Rechnungsnummer')).toHaveValue('VON-HAND');
        expect(brutto()).toHaveValue('');
    });

    it('nach 90 Sekunden geht es von selbst weiter', async () => {
        vi.useFakeTimers({ shouldAdvanceTime: true });
        lesen = () => new Promise(() => undefined);
        zeige();
        waehle('Dokumentdatei', pdf());
        await act(async () => { vi.advanceTimersByTime(LESE_GRENZE_MS + 10); });
        expect(screen.getAllByText('Das Lesen dauert zu lange. Trag die Angaben selbst ein.').length).toBeGreaterThan(0);
        expect(screen.getByLabelText('Rechnungsnummer')).toHaveValue('');
    });
});

describe('Sammel-PDF', () => {
    beforeEach(() => { lesen = () => antwort(SAMMEL); });

    it('speichert nichts von selbst, geht einzeln durch und zählt am Ende', async () => {
        const { onClose, gespeichert } = zeige();
        waehle('Dokumentdatei', pdf('sammel.pdf'));
        expect(await screen.findByText('Rechnung 1 von 3')).toBeInTheDocument();
        expect(screen.getByRole('checkbox', { name: 'Bereits bezahlt' })).not.toBeChecked();
        expect(await gespeichert()).toHaveLength(0);
        fireEvent.click(speichernKnopf('Speichern & nächste'));
        expect(await screen.findByText('Rechnung 2 von 3')).toBeInTheDocument();
        expect(screen.getByText('ER-1 gespeichert.')).toBeInTheDocument();
        expect(screen.getByLabelText('Rechnungsnummer')).toHaveValue('ER-2');
        fireEvent.click(screen.getByRole('button', { name: 'Überspringen' }));
        expect(await screen.findByText('Rechnung 3 von 3')).toBeInTheDocument();
        // Die Seiten fehlen: Das steht da, statt still die ganze Datei abzulegen.
        expect(screen.getByText(/Gespeichert wird hier die ganze Datei mit allen 3 Rechnungen/)).toBeInTheDocument();
        fireEvent.click(speichernKnopf());
        await waitFor(() => expect(onClose).toHaveBeenCalled());
        const alle = await gespeichert();
        expect(alle.map((g) => [g.datei.name, g.metadaten.dokumentNummer, g.metadaten.bereitsGezahlt])).toEqual([['ER-1_seiten_1.pdf', 'ER-1', false], ['sammel.pdf', 'ER-3', false]]);
        expect(screen.getByText('2 Rechnungen gespeichert, 1 übersprungen.')).toBeInTheDocument();
    });

    it('Tippen lädt die Vorschau nicht neu, Überspringen fragt nach eigenen Eingaben', async () => {
        zeige();
        waehle('Dokumentdatei', pdf());
        await screen.findByText('Rechnung 1 von 3');
        const vorher = vi.mocked(URL.createObjectURL).mock.calls.length;
        fireEvent.change(brutto(), { target: { value: '5' } });
        fireEvent.change(brutto(), { target: { value: '50' } });
        expect(vi.mocked(URL.createObjectURL).mock.calls.length).toBe(vorher);
        fireEvent.click(screen.getByRole('button', { name: 'Überspringen' }));
        expect(await screen.findByText('Deine Eingaben sind noch nicht gespeichert.')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Verwerfen' }));
        expect(await screen.findByText('Rechnung 2 von 3')).toBeInTheDocument();
    });

    it('nennt beim Schließen die Zahl der offenen Rechnungen', async () => {
        const { onClose } = zeige();
        waehle('Dokumentdatei', pdf());
        await screen.findByText('Rechnung 1 von 3');
        fireEvent.click(speichernKnopf('Speichern & nächste'));
        await screen.findByText('Rechnung 2 von 3');
        fireEvent.click(screen.getByRole('button', { name: 'Abbrechen' }));
        expect(await screen.findByText('2 Rechnungen aus dieser Datei sind noch nicht gespeichert. Eine ist schon gespeichert und bleibt.')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Verwerfen' }));
        await waitFor(() => expect(onClose).toHaveBeenCalled());
        expect(screen.getByText('1 Rechnung gespeichert, 2 nicht gespeichert.')).toBeInTheDocument();
    });
});

it('eine XML zeigt links die Lesefassung, ohne sie ein zweites Mal zu holen', async () => {
    ki.aktiv = false;
    lesen = () => antwort([eintrag({ analyseQuelle: 'XML' })]);
    const mock = stubbeFetch((url) => (url.pathname === LESEN ? lesen() : url.pathname.endsWith('/lesefassung') ? new Response('%PDF-1.4') : undefined));
    zeigeFenster(<LieferantHochladenFenster lieferantId={7} onClose={vi.fn()} onGespeichert={vi.fn()} />);
    waehle('Dokumentdatei', new File(['<Invoice />'], 'rechnung.xml', { type: 'text/xml' }));
    expect(await screen.findByText('Aus der E-Rechnung gelesen.')).toBeInTheDocument();
    expect(await screen.findByTitle('PDF Vorschau')).toHaveAttribute('src', 'blob:http://localhost/datei');
    expect(screen.getByRole('button', { name: /Vorschau einer E-Rechnung/ })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Datei ansehen' }));
    fireEvent.click(screen.getByRole('button', { name: 'Zurück zu den Angaben' }));
    expect(aufrufe(mock, '/api/lieferanten/7/dokumente/lesefassung', 'POST')).toHaveLength(1);
});

it('beim Lesen einer XML steht nichts von der KI da, auch wenn sie an ist', async () => {
    lesen = () => new Promise<Response>(() => undefined);
    zeige();
    waehle('Dokumentdatei', new File(['<Invoice />'], 'rechnung.XML', { type: '' }));
    expect(await screen.findByText('Datei wird gelesen …')).toBeInTheDocument();
    expect(screen.queryByText('Analysiere Datei mit KI …')).toBeNull();
});

it('Rechnung: MwSt-Satz sichtbar und mitgeschickt; als Auftragsbestätigung stattdessen der Liefertermin', async () => {
    lesen = () => antwort([eintrag({ mwstSatz: 0.07, liefertermin: '2026-11-20' })]);
    const { onClose, gespeichert } = zeige();
    waehle('Dokumentdatei', pdf());
    const satz = await screen.findByLabelText('MwSt-Satz (%)');
    expect(satz).toHaveValue('7');
    expect(screen.queryByLabelText('Liefertermin')).toBeNull();
    fireEvent.change(satz, { target: { value: '190' } });
    fireEvent.click(speichernKnopf());
    expect(await screen.findByText(/MwSt-Satz.*höchstens/)).toBeInTheDocument();
    fireEvent.click(screen.getByLabelText('Was ist das?'));
    fireEvent.click(await screen.findByRole('option', { name: 'Auftragsbestätigung' }));
    expect(screen.queryByLabelText('MwSt-Satz (%)')).toBeNull();
    expect(screen.getByLabelText('Liefertermin')).toHaveTextContent('20.11.2026');
    fireEvent.click(speichernKnopf());
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect((await gespeichert())[0].metadaten).toMatchObject({ dokumentTyp: 'AUFTRAGSBESTAETIGUNG', mwstSatz: null, liefertermin: '2026-11-20' });
});

it('eine unlesbare XML hat keine Vorschau, lässt sich aber eintragen', async () => {
    lesen = () => antwort([{ pageRange: 'alle', splitPdfBase64: null, analyzeResponse: NICHTS_GELESEN }]);
    stubbeFetch((url) => (url.pathname === LESEN ? lesen() : url.pathname.endsWith('/lesefassung') ? antwort({ message: 'Die Datei ist keine lesbare E-Rechnung.' }, 400) : undefined));
    zeigeFenster(<LieferantHochladenFenster lieferantId={7} onClose={vi.fn()} onGespeichert={vi.fn()} />);
    waehle('Dokumentdatei', new File(['<kaputt'], 'kaputt.xml', { type: 'text/xml' }));
    expect(await screen.findByText('Für diese Datei gibt es keine Vorschau.')).toBeInTheDocument();
    expect(screen.getByText('Die Datei ist keine lesbare E-Rechnung.')).toBeInTheDocument();
    expect(screen.getByLabelText('Rechnungsnummer')).toBeInTheDocument();
});

it('das gelesene Bankkonto geht unverändert mit', async () => {
    const bankkonto = { iban: 'DE02120300000000202051', bic: 'BYLADEM1001', kontoinhaber: 'Max Mustermann', quelle: 'KI' as const };
    lesen = () => antwort([eintrag({ bankkonto })]);
    const { onClose, gespeichert } = zeige();
    waehle('Dokumentdatei', pdf());
    await screen.findByLabelText('Betrag brutto (€)');
    fireEvent.click(speichernKnopf());
    await waitFor(() => expect(onClose).toHaveBeenCalled());
    expect((await gespeichert())[0].metadaten.bankkonto).toEqual(bankkonto);
});

it('fragt nach eigenen Eingaben, ohne Eingaben nicht', async () => {
    const { onClose } = zeige();
    waehle('Dokumentdatei', pdf());
    fireEvent.change(await screen.findByLabelText('Betrag brutto (€)'), { target: { value: '191' } });
    fireEvent.keyDown(document, { key: 'Escape' });
    const weiter = await screen.findByRole('button', { name: 'Weiter bearbeiten' });
    await act(async () => { fireEvent.click(weiter); });
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.change(brutto(), { target: { value: '119,00' } });
    fireEvent.click(screen.getByRole('button', { name: 'Abbrechen' }));
    await waitFor(() => expect(onClose).toHaveBeenCalled());
});
