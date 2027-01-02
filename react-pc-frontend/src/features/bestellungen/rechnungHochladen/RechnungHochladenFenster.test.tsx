import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { eintrag } from '../../lieferanten/dokumente/hochladen/hochladenTestdaten';
import { gesendet, pdf, waehle, zeigeFenster } from '../../lieferanten/dokumente/hochladen/fensterTesthilfe';
import { antwort, aufrufe, stubbeFetch } from '../../telefon/telefonTestdaten';
import { RechnungHochladenFenster } from './RechnungHochladenFenster';

/** Rechnung zu einer Bestellung hochladen. Nur Dummy-Daten. */
vi.mock('../../../components/ui/PdfCanvasViewer', () => ({ PdfCanvasViewer: ({ url }: { url: string }) => <div data-testid="pdf">{url}</div> }));

const LESEN = '/api/lieferanten/3/dokumente/analyze';
const VORGABE = '/api/bestellungen-uebersicht/rechnung-vorgabe';
const SPEICHERN = '/api/bestellungen-uebersicht/rechnung-hochladen';
const vorgabe = { lieferantId: 3, lieferantName: 'Max Mustermann GmbH', bestellDokumentNummer: 'AB-12', bestellDokumentTyp: 'AUFTRAGSBESTAETIGUNG', bestellnummer: 'B-12' };

let lesen: () => Response;
let laden: () => Response;
let speichern: () => Response;
beforeEach(() => {
    lesen = () => antwort([eintrag()]);
    laden = () => antwort(vorgabe);
    speichern = () => antwort({ id: 99, typ: 'RECHNUNG' });
});
afterEach(() => { vi.unstubAllGlobals(); vi.restoreAllMocks(); });

function zeige() {
    const mock = stubbeFetch((url) => {
        if (url.pathname === VORGABE && url.searchParams.get('bestellDokumentId') === '12') return laden();
        return url.pathname === LESEN ? lesen() : url.pathname === SPEICHERN ? speichern() : undefined;
    });
    const onClose = vi.fn();
    zeigeFenster(<RechnungHochladenFenster bestellDokumentId={12} onClose={onClose} />);
    return { mock, onClose, gespeichert: () => Promise.all(aufrufe(mock, SPEICHERN, 'POST').map(([, init]) => gesendet(init))) };
}

it('Beispiel aus dem Alltag: KI liest 119 €, auf der Rechnung stehen 191 €, die Korrektur hängt an der Bestellung', async () => {
    const { onClose, gespeichert } = zeige();
    await screen.findByRole('button', { name: 'Datei auswählen' });
    waehle('Rechnungsdatei', pdf());
    fireEvent.change(await screen.findByLabelText('Betrag brutto (€)'), { target: { value: '191' } });
    expect(screen.getByText('Max Mustermann GmbH')).toBeInTheDocument();
    expect(screen.getByText('Die Rechnung hängt danach an Auftragsbestätigung AB-12.')).toBeInTheDocument();
    expect(screen.queryByLabelText('Was ist das?')).toBeNull();
    expect(screen.getByLabelText('Bestellnummer')).toHaveValue('B-12');
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(onClose).toHaveBeenCalledWith(true));
    const [{ daten, metadaten }] = await gespeichert();
    expect(daten.get('bestellDokumentId')).toBe('12');
    expect(metadaten).toMatchObject({ dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-4711', betragBrutto: 191, bestellnummer: 'B-12' });
    expect(screen.getByText('Rechnung gespeichert und zugeordnet.')).toBeInTheDocument();
    expect(screen.queryByText(/im Hintergrund/)).toBeNull();
});

it('weist auf eine andere Bestellnummer und eine andere Art hin', async () => {
    lesen = () => antwort([eintrag({ dokumentTyp: 'LIEFERSCHEIN', bestellnummer: 'B-99' })]);
    zeige();
    await screen.findByRole('button', { name: 'Datei auswählen' });
    waehle('Rechnungsdatei', pdf());
    expect(await screen.findByText('Auf der Rechnung steht Bestellnummer B-99')).toBeInTheDocument();
    expect(screen.getByLabelText('Bestellnummer')).toHaveValue('B-12');
    expect(screen.getByText('Laut Datei ist das keine Rechnung (erkannt: Lieferschein). Gespeichert wird sie hier als Rechnung.')).toBeInTheDocument();
});

it('409 behält die Eingaben, schließen meldet „nichts gespeichert“', async () => {
    speichern = () => antwort({ message: 'Die Rechnung RE-4711 gibt es schon.' }, 409);
    const { onClose } = zeige();
    await screen.findByRole('button', { name: 'Datei auswählen' });
    waehle('Rechnungsdatei', pdf());
    await screen.findByLabelText('Rechnungsnummer');
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    expect(await within(screen.getByRole('dialog')).findByRole('alert')).toHaveTextContent('gibt es schon');
    expect(screen.getByLabelText('Rechnungsnummer')).toHaveValue('RE-4711');
    fireEvent.click(screen.getByRole('button', { name: 'Abbrechen' }));
    await waitFor(() => expect(onClose).toHaveBeenCalledWith(false));
});

it('Sammel-PDF: jede gespeicherte hängt an der Bestellung, ohne Klick keine', async () => {
    lesen = () => antwort([eintrag({ dokumentNummer: 'ER-1' }, btoa('a'), '1'), eintrag({ dokumentNummer: 'ER-2' }, btoa('b'), '2')]);
    const { onClose, gespeichert } = zeige();
    await screen.findByRole('button', { name: 'Datei auswählen' });
    waehle('Rechnungsdatei', pdf());
    await screen.findByText('Rechnung 1 von 2');
    expect(await gespeichert()).toHaveLength(0);
    fireEvent.click(screen.getByRole('button', { name: 'Speichern & nächste' }));
    await screen.findByText('Rechnung 2 von 2');
    expect(onClose).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Speichern' }));
    await waitFor(() => expect(onClose).toHaveBeenCalledWith(true));
    expect((await gespeichert()).map((g) => [g.daten.get('bestellDokumentId'), g.metadaten.dokumentNummer, g.metadaten.bereitsGezahlt])).toEqual([['12', 'ER-1', false], ['12', 'ER-2', false]]);
    expect(screen.getByText('2 Rechnungen gespeichert und zugeordnet.')).toBeInTheDocument();
});

it('lässt sich die Bestellung nicht laden, steht der Grund da und es geht noch einmal', async () => {
    laden = () => antwort({ message: 'Diese Bestellung gibt es nicht mehr.' }, 404);
    zeige();
    expect((await screen.findAllByText('Diese Bestellung gibt es nicht mehr.')).length).toBeGreaterThan(0);
    laden = () => antwort(vorgabe);
    fireEvent.click(screen.getByRole('button', { name: 'Erneut versuchen' }));
    expect(await screen.findByRole('button', { name: 'Datei auswählen' })).toBeInTheDocument();
});
