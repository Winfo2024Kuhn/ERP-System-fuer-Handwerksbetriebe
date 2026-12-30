import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ConfirmProvider } from '../../../../components/ui/confirm-dialog';
import { ToastProvider } from '../../../../components/ui/toast';
import { dokument, geklaert, gemischt, inOrdnung, nachweis, position, ROHR, wartend, zeile } from '../wareneingang.testdaten';
import type { Nachweis } from '../wareneingangTypen';
import { LieferungFenster } from './LieferungFenster';

const PFAD = '/api/bestellungen-uebersicht/wareneingang/71';
const antwort = (body: unknown, status = 200) => ({ ok: status < 300, status, json: async () => body }) as Response;
/** Was der Server als Nächstes liefert. */
let stand: Nachweis;
let schreiben: () => Response;
const gesendet = () => vi.mocked(fetch).mock.calls.filter(([, init]) => init?.method).map(([url, init]) => ({ url, methode: init!.method, body: JSON.parse(init!.body as string) }));
const gelesen = () => vi.mocked(fetch).mock.calls.filter(([, init]) => !init?.method).map(([url]) => String(url));

beforeEach(() => {
    stand = nachweis();
    schreiben = () => antwort(stand);
    vi.stubGlobal('fetch', vi.fn(async (_url: RequestInfo | URL, init?: RequestInit) => (init?.method ? schreiben() : antwort(stand))));
});

const onGeaendert = vi.fn();
const onSchliessen = vi.fn();
async function oeffne(projektId?: number) {
    render(<MemoryRouter><ToastProvider><ConfirmProvider><LieferungFenster id={71} projektId={projektId} onGeaendert={onGeaendert} onSchliessen={onSchliessen} /></ConfirmProvider></ToastProvider></MemoryRouter>);
    return screen.findByRole('dialog', { name: /Lieferschein 4711/ });
}

describe('Lieferung ansehen', () => {
    it('beantwortet oben: Was fehlt, was ist mit der Rechnung, was ist zu tun', async () => {
        const fenster = await oeffne();
        expect(within(fenster).getByText('2 von 10 Stk Rohr 60,3 x 2,9 fehlen. Reklamation offen.')).toBeInTheDocument();
        expect(within(fenster).getByText('Die Rechnung RE-4711 ist zurückgestellt.')).toBeInTheDocument();
        expect(within(fenster).getByText('Kontrolliert von Max Mustermann am 01.12.2026, 10:15 Uhr')).toBeInTheDocument();
        expect(within(fenster).getByRole('button', { name: 'Mangel klären' })).toBeEnabled();
    });

    it('zeigt den Mangel mit Bemerkung und Foto, Passendes erst auf Klick', async () => {
        const fenster = await oeffne();
        const mangel = within(fenster).getByRole('table', { name: 'Das ist aufgefallen' });
        expect(within(mangel).getByText('Zwei fehlen im Bund')).toBeInTheDocument();
        expect(within(mangel).getByText('Menge falsch')).toBeInTheDocument();
        expect(within(mangel).getByText(/Charge 812345/)).toBeInTheDocument();
        expect(within(fenster).queryByText('Artikel 2')).not.toBeInTheDocument();
        await userEvent.click(within(fenster).getByRole('button', { name: '8 weitere Positionen passen' }));
        expect(within(fenster).getByText('Artikel 2')).toBeInTheDocument();
        await userEvent.click(within(mangel).getByRole('button', { name: 'Foto 1 zu Rohr 60,3 x 2,9 vergrößern' }));
        expect(await screen.findByRole('dialog', { name: /Foto 1/ })).toBeInTheDocument();
    });

    it('hält den Verlauf zugeklappt und öffnet Dokumente', async () => {
        stand = nachweis({ dokumente: [dokument(71, 'LIEFERSCHEIN', '4711'), dokument(75, 'WERKSTOFFZEUGNIS', 'WZ-31', { pdfUrl: null })] });
        const fenster = await oeffne();
        expect(within(fenster).queryByText('Kontrolliert, 1 Mangel.')).not.toBeInTheDocument();
        await userEvent.click(within(fenster).getByRole('button', { name: 'Verlauf (1)' }));
        expect(within(fenster).getByText('Kontrolliert, 1 Mangel.')).toBeInTheDocument();
        expect(within(fenster).getByRole('button', { name: /^Lieferschein 4711/ })).toBeEnabled();
        expect(within(fenster).getByText('Werkstoffzeugnis WZ-31')).toBeInTheDocument();
        expect(within(fenster).queryByRole('button', { name: /Werkstoffzeugnis/ })).not.toBeInTheDocument();
    });

    it('hat ohne offene Reklamation keinen Hauptknopf und klappt Passendes gleich auf', async () => {
        stand = inOrdnung();
        const fenster = await oeffne();
        expect(within(fenster).getByText('Alles passt laut Bestellung.')).toBeInTheDocument();
        expect(within(fenster).queryByRole('button', { name: 'Mangel klären' })).not.toBeInTheDocument();
        expect(within(fenster).getByText('Artikel 1')).toBeInTheDocument();
        expect(within(fenster).queryByText(/zurückgestellt/)).not.toBeInTheDocument();
    });

    it('sagt, wo eine noch nicht kontrollierte Lieferung geprüft wird', async () => {
        stand = nachweis({ kontrolle: null, lieferung: zeile({ stand: 'NICHT_KONTROLLIERT', kontrolliertAm: null, kontrolliertVon: null }), positionen: [position(1, { id: null, angekommen: null })], fotos: [], verlauf: [], dokumente: [] });
        const fenster = await oeffne();
        expect(within(fenster).getByText('Die Werkstatt prüft diese Lieferung am Handy unter „Ware angekommen“.')).toBeInTheDocument();
        expect(within(fenster).queryByRole('columnheader', { name: 'Angekommen' })).not.toBeInTheDocument();
        expect(within(fenster).queryByRole('button', { name: 'Kontrolle berichtigen' })).not.toBeInTheDocument();
    });

    it('zeigt eine Lieferung auch bei ausgeschalteter Kontrolle und schickt dann niemanden ans Handy', async () => {
        stand = nachweis({ kontrolle: null, lieferung: { ...zeile({ kontrolliertAm: null, kontrolliertVon: null }), stand: null }, positionen: [position(1, { id: null, angekommen: null })], fotos: [], verlauf: [], dokumente: [] });
        const fenster = await oeffne();
        expect(within(fenster).getByText('Nicht kontrolliert.')).toBeInTheDocument();
        expect(within(fenster).getByText('Die Kontrolle am Handy ist ausgeschaltet.')).toBeInTheDocument();
        expect(within(fenster).queryByText(/Die Werkstatt prüft/)).not.toBeInTheDocument();
    });

    it('lässt eine offene Reklamation auch ohne eingetragenen Mangel klären', async () => {
        stand = nachweis({ kontrolle: { ...nachweis().kontrolle!, ergebnis: 'PASST' }, positionen: [position(1)], fotos: [] });
        const fenster = await oeffne();
        expect(within(fenster).getByText('Nach der Berichtigung ist kein Mangel mehr eingetragen. Reklamation offen.')).toBeInTheDocument();
        expect(within(fenster).getByRole('button', { name: 'Mangel klären' })).toBeEnabled();
    });

    it('erklärt, warum jemand ohne zugeordneten Mitarbeiter nichts ändern kann', async () => {
        stand = nachweis({ darfBearbeiten: false });
        const fenster = await oeffne();
        expect(within(fenster).queryByRole('button', { name: 'Mangel klären' })).not.toBeInTheDocument();
        expect(within(fenster).getByText(/Dein Benutzer ist keinem Mitarbeiter zugeordnet.*Die Zuordnung macht ein Admin oben rechts unter „Benutzer verwalten“\./)).toBeInTheDocument();
    });

    it('sagt zuerst, dass die Rechnung wartet, dann den genauen Grund und den nächsten Schritt', async () => {
        stand = wartend();
        const fenster = await oeffne();
        const kopf = within(fenster).getByRole('region', { name: 'Ergebnis' });
        const saetze = [...kopf.querySelectorAll('p')].map(p => p.textContent);
        expect(saetze[0]).toBe('Die Rechnung RE-4711 ist zurückgestellt.');
        expect(saetze[1]).toBe('2 Stk Rohr 60,3 x 2,9 fehlen (Lieferschein 4711).');
        expect(within(kopf).getByText(/Kommt nichts mehr, trag über „Kontrolle berichtigen“ den Mangel ein und klär ihn\./)).toBeInTheDocument();
        expect(within(kopf).queryByText(/Alles passt|Es fehlt noch Ware, oder/)).not.toBeInTheDocument();
        expect(within(kopf).queryByRole('link')).not.toBeInTheDocument();
        expect(kopf).toHaveClass('bg-amber-50');
        expect(kopf.querySelector('svg')).toHaveClass('text-amber-600');
    });

    it('führt zur anderen Lieferung, wenn es an der hängt', async () => {
        stand = wartend({ text: 'Reklamation offen: Flachstahl 60 x 8, beschädigt (Lieferschein LS-900).', lieferungId: 80, grund: 'REKLAMATION_OFFEN' });
        const fenster = await oeffne(5);
        expect(within(fenster).getByText('Reklamation offen: Flachstahl 60 x 8, beschädigt (Lieferschein LS-900).')).toBeInTheDocument();
        expect(within(fenster).getByRole('link', { name: 'Andere Lieferung ansehen' })).toHaveAttribute('href', '/bestellungen?tab=wareneingang&lieferung=80');
        expect(within(fenster).queryByText(/trag über/)).not.toBeInTheDocument();
    });

    it('trennt im Projekt Fotos zur ganzen Lieferung von Fotos zu anderen Positionen', async () => {
        const foto = (id: number, positionId: number | null) => ({ id, positionId, url: `/api/test-foto/${id}`, vorschauUrl: `/api/test-foto/${id}/klein` });
        stand = nachweis({ nurTeil: true, fotos: [foto(1, 1), foto(2, null), foto(3, 99)] });
        const fenster = await oeffne(5);
        expect(within(fenster).getByRole('heading', { name: 'Fotos zur ganzen Lieferung' })).toBeInTheDocument();
        expect(within(fenster).getByRole('heading', { name: 'Fotos zu anderen Positionen' })).toBeInTheDocument();
        expect(within(fenster).getAllByRole('button', { name: /zu der ganzen Lieferung vergrößern/ })).toHaveLength(1);
        expect(within(fenster).getAllByRole('button', { name: /zu anderen Positionen vergrößern/ })).toHaveLength(1);
    });

    it('zeigt im Verlauf jede Art mit Symbol, auch eine unbekannte', async () => {
        const arten = ['KONTROLLIERT', 'BERICHTIGT', 'GEKLAERT', 'REKLAMATION', 'FOTO', 'UMGEZOGEN', 'GIBT_ES_NOCH_NICHT'];
        const verlauf = arten.map((art, i) => ({ id: i, am: '2026-12-02T08:00:00', von: 'Automatisch', art, text: `Eintrag ${art}` }));
        stand = nachweis({ verlauf: verlauf as unknown as Nachweis['verlauf'], verlaufGesamt: arten.length });
        const fenster = await oeffne();
        await userEvent.click(within(fenster).getByRole('button', { name: 'Verlauf (7)' }));
        const symbole = arten.map(art => within(fenster).getByText(`Eintrag ${art}`).closest('li')!.querySelector('svg')!);
        symbole.forEach(symbol => expect(symbol).toHaveAttribute('aria-hidden', 'true'));
        expect(new Set(symbole.map(symbol => symbol.innerHTML)).size).toBe(arten.length);
        expect(within(fenster).getAllByText('Automatisch · 02.12.2026, 08:00 Uhr')).toHaveLength(arten.length);
    });

    it('zählt den ganzen Verlauf und lädt ältere Einträge nach', async () => {
        const eintrag = (id: number) => ({ id, am: '2026-12-02T08:00:00', von: 'Erika Musterfrau', art: 'BERICHTIGT' as const, text: `Änderung ${id}` });
        stand = nachweis({ verlauf: [eintrag(3), eintrag(2)], verlaufGesamt: 3 });
        const fenster = await oeffne();
        await userEvent.click(within(fenster).getByRole('button', { name: 'Verlauf (3)' }));
        expect(within(fenster).queryByText('Änderung 1')).not.toBeInTheDocument();
        vi.mocked(fetch).mockResolvedValueOnce(antwort({ eintraege: [eintrag(2), eintrag(1)], gesamt: 3 }));
        await userEvent.click(within(fenster).getByRole('button', { name: /Mehr laden/ }));
        expect(await within(fenster).findByText('Änderung 1')).toBeInTheDocument();
        expect(gelesen().at(-1)).toBe(`${PFAD}/verlauf?seite=1&groesse=100`);
        expect(within(fenster).getAllByText('Änderung 2')).toHaveLength(1);
        expect(within(fenster).queryByRole('button', { name: /Mehr laden/ })).not.toBeInTheDocument();
    });

    it('hört auf der letzten Seite auf, auch wenn inzwischen ein Eintrag dazukam', async () => {
        const eintrag = (id: number) => ({ id, am: '2026-12-02T08:00:00', von: 'Erika Musterfrau', art: 'BERICHTIGT' as const, text: `Änderung ${id}` });
        stand = nachweis({ verlauf: [eintrag(3), eintrag(2)], verlaufGesamt: 3 });
        const fenster = await oeffne();
        await userEvent.click(within(fenster).getByRole('button', { name: 'Verlauf (3)' }));
        vi.mocked(fetch).mockResolvedValueOnce(antwort({ eintraege: [eintrag(2), eintrag(1)], gesamt: 4 }));
        await userEvent.click(within(fenster).getByRole('button', { name: /Mehr laden/ }));
        expect(await within(fenster).findByText('Änderung 1')).toBeInTheDocument();
        expect(within(fenster).queryByRole('button', { name: /Mehr laden/ })).not.toBeInTheDocument();
    });

    it('kennzeichnet geklärte Mängel neben offenen, auch in „Mangel klären“ zählt nur der offene', async () => {
        stand = gemischt();
        const fenster = await oeffne();
        expect(within(fenster).getByText('Menge falsch, geklärt')).toBeInTheDocument();
        expect(within(fenster).getByText('Beschädigt')).toBeInTheDocument();
        await userEvent.click(within(fenster).getByRole('button', { name: 'Mangel klären' }));
        expect(within(await screen.findByRole('dialog', { name: 'Mangel klären' })).getByText('Flachstahl 60 x 8 ist beschädigt. Reklamation offen.')).toBeInTheDocument();
    });

    it('sagt, wenn ältere Einträge nicht geladen werden können, und lässt es noch einmal zu', async () => {
        stand = nachweis({ verlaufGesamt: 3 });
        const fenster = await oeffne();
        await userEvent.click(within(fenster).getByRole('button', { name: 'Verlauf (3)' }));
        vi.mocked(fetch).mockResolvedValueOnce(antwort({}, 500));
        await userEvent.click(within(fenster).getByRole('button', { name: /Mehr laden/ }));
        expect(await screen.findByText('Der ältere Verlauf konnte nicht geladen werden.')).toBeInTheDocument();
        expect(within(fenster).getByRole('button', { name: /Mehr laden/ })).toBeEnabled();
    });

    it('fragt im Projekt nach dessen Positionen und sagt es dazu', async () => {
        stand = nachweis({ nurTeil: true });
        const fenster = await oeffne(5);
        expect(gelesen()).toEqual([`${PFAD}?projektId=5`]);
        expect(within(fenster).getByText('Hier stehen nur die Positionen dieses Projekts. Die Lieferung enthält noch weitere.')).toBeInTheDocument();
    });

    it('zeigt einen Fehler mit „Erneut versuchen“', async () => {
        vi.mocked(fetch).mockResolvedValueOnce(antwort({ message: 'Diese Lieferung gibt es nicht mehr.' }, 404));
        render(<MemoryRouter><ToastProvider><ConfirmProvider><LieferungFenster id={71} onGeaendert={onGeaendert} onSchliessen={onSchliessen} /></ConfirmProvider></ToastProvider></MemoryRouter>);
        const fenster = await screen.findByRole('dialog', { name: 'Lieferung' });
        expect(await within(fenster).findByText('Diese Lieferung gibt es nicht mehr.')).toBeInTheDocument();
        await userEvent.click(within(fenster).getByRole('button', { name: 'Erneut versuchen' }));
        expect(await screen.findByRole('dialog', { name: /Lieferschein 4711/ })).toBeInTheDocument();
    });
});

describe('Mangel klären', () => {
    const oeffneKlaeren = async () => {
        const fenster = await oeffne();
        await userEvent.click(within(fenster).getByRole('button', { name: 'Mangel klären' }));
        return screen.findByRole('dialog', { name: 'Mangel klären' });
    };

    it('sagt vorher, was passiert, speichert und zeigt sofort den neuen Stand', async () => {
        const dialog = await oeffneKlaeren();
        expect(within(dialog).getByText('Die Rechnung RE-4711 wird wieder freigegeben.')).toBeInTheDocument();
        expect(within(dialog).getAllByRole('radio')).toHaveLength(3);
        await userEvent.click(within(dialog).getByRole('radio', { name: /Nachgeliefert/ }));
        await userEvent.type(within(dialog).getByLabelText('Bemerkung (freiwillig)'), 'Kam am Freitag');
        const neu = geklaert();
        schreiben = () => antwort(neu);
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('2 von 10 Stk Rohr 60,3 x 2,9 fehlten. Geklärt: nachgeliefert.')).toBeInTheDocument();
        expect(gesendet()).toEqual([{ url: `${PFAD}/klaerung`, methode: 'POST', body: { version: 2, ergebnis: 'NACHGELIEFERT', bemerkung: 'Kam am Freitag' } }]);
        expect(screen.queryByRole('dialog', { name: 'Mangel klären' })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Mangel klären' })).not.toBeInTheDocument();
        expect(screen.getByText('Klärung gespeichert. Die Rechnung RE-4711 ist wieder frei.')).toBeInTheDocument();
        expect(screen.getByText(/Kam mit der Tour am Freitag/)).toBeInTheDocument();
        expect(onGeaendert).toHaveBeenCalledWith(neu.lieferung);
    });

    it('erinnert nur bei „Gutschrift“ daran, sie beim Bezahlen abzuziehen', async () => {
        const abziehen = 'Die Rechnung wird in voller Höhe frei. Zieh die Gutschrift beim Bezahlen selbst ab.';
        const dialog = await oeffneKlaeren();
        expect(within(dialog).queryByText(abziehen)).not.toBeInTheDocument();
        await userEvent.click(within(dialog).getByRole('radio', { name: /Gutschrift/ }));
        expect(within(dialog).getByText(abziehen)).toBeInTheDocument();
        await userEvent.click(within(dialog).getByRole('radio', { name: /So behalten/ }));
        expect(within(dialog).queryByText(abziehen)).not.toBeInTheDocument();
    });

    it('verlangt eine Auswahl, bevor etwas gespeichert wird', async () => {
        const dialog = await oeffneKlaeren();
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(within(dialog).getByRole('alert')).toHaveTextContent('Wähl aus, wie der Mangel ausgegangen ist.');
        expect(gesendet()).toEqual([]);
    });

    it('behält bei einem Fehler die Eingaben', async () => {
        const dialog = await oeffneKlaeren();
        await userEvent.click(within(dialog).getByRole('radio', { name: /Gutschrift/ }));
        await userEvent.type(within(dialog).getByLabelText('Bemerkung (freiwillig)'), 'Telefonisch');
        schreiben = () => antwort({}, 500);
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(await within(dialog).findByRole('alert')).toHaveTextContent('Die Klärung konnte nicht gespeichert werden.');
        expect(within(dialog).getByRole('radio', { name: /Gutschrift/ })).toBeChecked();
        expect(within(dialog).getByLabelText('Bemerkung (freiwillig)')).toHaveValue('Telefonisch');
    });

    it('holt bei veraltetem Stand den neuen, ein zweiter Klick speichert damit', async () => {
        const dialog = await oeffneKlaeren();
        await userEvent.click(within(dialog).getByRole('radio', { name: /So behalten/ }));
        schreiben = () => antwort({ message: 'Jemand anders hat die Kontrolle gerade geändert.' }, 409);
        stand = nachweis({ kontrolle: { ...nachweis().kontrolle!, version: 7 } });
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(await within(dialog).findByRole('alert')).toHaveTextContent('Jemand anders hat die Kontrolle gerade geändert.');
        await waitFor(() => expect(gelesen()).toHaveLength(2));
        schreiben = () => antwort(geklaert());
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        await waitFor(() => expect(gesendet().at(-1)!.body.version).toBe(7));
    });
});

describe('Kontrolle berichtigen', () => {
    const oeffneBerichtigen = async () => {
        const fenster = await oeffne();
        await userEvent.click(within(fenster).getByRole('button', { name: 'Kontrolle berichtigen' }));
        return screen.findByRole('dialog', { name: 'Kontrolle berichtigen' });
    };

    it('speichert nur Geändertes mit Grund und sagt vorher, dass die Reklamation wegfällt', async () => {
        const dialog = await oeffneBerichtigen();
        const feld = within(dialog).getByLabelText('Angekommen: Rohr 60,3 x 2,9');
        await userEvent.clear(feld);
        await userEvent.type(feld, '10');
        expect(within(dialog).getByText('Damit ist kein offener Mangel mehr übrig. Die Reklamation wird storniert.')).toBeInTheDocument();
        await userEvent.type(within(dialog).getByLabelText('Warum berichtigst du?'), 'Falsch gezählt');
        schreiben = () => antwort(inOrdnung());
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Alles passt laut Bestellung.')).toBeInTheDocument();
        expect(gesendet()).toEqual([{ url: `${PFAD}/kontrolle`, methode: 'PUT', body: { version: 2, grund: 'Falsch gezählt', positionen: [{ id: 1, angekommen: 10, mangel: null, bemerkung: 'Zwei fehlen im Bund' }] } }]);
        expect(screen.getByText('Berichtigung gespeichert. Die Rechnung RE-4711 ist wieder frei.')).toBeInTheDocument();
    });

    /** Der Kollege war schneller: 409, danach liefert der Server seinen Stand. */
    const kollege = (angekommen: number) => {
        schreiben = () => antwort({ message: 'Jemand anders hat die Kontrolle gerade geändert.' }, 409);
        stand = nachweis({ kontrolle: { ...nachweis().kontrolle!, version: 7 }, positionen: [{ ...ROHR, angekommen }] });
    };
    const speichere = (dialog: HTMLElement) => userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));

    it('überschreibt nach 409 nicht, was der Kollege an einem anderen Feld geändert hat', async () => {
        const dialog = await oeffneBerichtigen();
        const bemerkung = within(dialog).getByLabelText('Bemerkung: Rohr 60,3 x 2,9');
        await userEvent.clear(bemerkung);
        await userEvent.type(bemerkung, 'Kommt Montag');
        await userEvent.type(within(dialog).getByLabelText('Warum berichtigst du?'), 'Nachgefragt');
        kollege(9);
        await speichere(dialog);
        await waitFor(() => expect(within(dialog).getByLabelText('Angekommen: Rohr 60,3 x 2,9')).toHaveValue('9'));
        expect(bemerkung).toHaveValue('Kommt Montag');
        expect(within(dialog).queryByText(/deine Eingabe/)).not.toBeInTheDocument();
        schreiben = () => antwort(stand);
        await speichere(dialog);
        await waitFor(() => expect(gesendet()).toHaveLength(2));
        expect(gesendet()[1].body).toEqual({ version: 7, grund: 'Nachgefragt', positionen: [{ id: 1, angekommen: 9, mangel: 'MENGE_FALSCH', bemerkung: 'Kommt Montag' }] });
    });

    it('zeigt nach 409 beide Werte, wenn der Kollege dasselbe Feld geändert hat, und lässt seinen übernehmen', async () => {
        const dialog = await oeffneBerichtigen();
        const feld = within(dialog).getByLabelText('Angekommen: Rohr 60,3 x 2,9');
        await userEvent.clear(feld);
        await userEvent.type(feld, '10');
        await userEvent.type(within(dialog).getByLabelText('Warum berichtigst du?'), 'Falsch gezählt');
        kollege(9);
        await speichere(dialog);
        expect(await within(dialog).findByText(/Angekommen: jetzt 9.Stk, deine Eingabe 10.Stk\./)).toBeInTheDocument();
        expect(feld).toHaveValue('10');
        await userEvent.click(within(dialog).getByRole('button', { name: /Neuen Wert übernehmen/ }));
        expect(feld).toHaveValue('9');
        expect(within(dialog).queryByText(/deine Eingabe/)).not.toBeInTheDocument();
    });

    it('speichert nicht, solange der neue Stand noch lädt', async () => {
        const dialog = await oeffneBerichtigen();
        await userEvent.type(within(dialog).getByLabelText('Bemerkung: Rohr 60,3 x 2,9'), '!');
        await userEvent.type(within(dialog).getByLabelText('Warum berichtigst du?'), 'Test');
        kollege(9);
        let fertig!: () => void;
        vi.mocked(fetch).mockResolvedValueOnce(schreiben()).mockReturnValueOnce(new Promise<Response>(ok => { fertig = () => ok(antwort(stand)); }));
        await speichere(dialog);
        expect(await within(dialog).findByRole('alert')).toHaveTextContent('Jemand anders');
        expect(within(dialog).getByRole('button', { name: /Neuer Stand wird geladen/ })).toBeDisabled();
        fertig();
        expect(await within(dialog).findByRole('button', { name: 'Speichern' })).toBeEnabled();
    });

    it('verlangt eine Änderung und einen Grund und nennt sie am Feld', async () => {
        const dialog = await oeffneBerichtigen();
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(within(dialog).getByText('Du hast noch nichts geändert.')).toBeInTheDocument();
        const feld = within(dialog).getByLabelText('Angekommen: Artikel 2');
        await userEvent.clear(feld);
        await userEvent.type(feld, '9');
        await userEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(within(dialog).getByText('Schreib kurz dazu, warum.')).toBeInTheDocument();
        expect(within(dialog).getByLabelText('Warum berichtigst du?')).toHaveFocus();
        expect(gesendet()).toEqual([]);
    });

    it('fragt nach, bevor Änderungen verloren gehen', async () => {
        const dialog = await oeffneBerichtigen();
        await userEvent.type(within(dialog).getByLabelText('Warum berichtigst du?'), 'Test');
        await userEvent.click(within(dialog).getByRole('button', { name: 'Abbrechen' }));
        const frage = await screen.findByRole('dialog', { name: 'Änderungen verwerfen?' });
        await userEvent.click(within(frage).getByRole('button', { name: 'Weiter bearbeiten' }));
        expect(within(dialog).getByLabelText('Warum berichtigst du?')).toHaveValue('Test');
    });
});
