import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { createMemoryRouter, Link, RouterProvider } from 'react-router-dom';
import { ToastProvider } from '../../ui/toast';
import { ConfirmProvider } from '../../ui/confirm-dialog';
import { BereichProbeMitWache } from '../testHilfen';
import { NummernSettingsSection } from './NummernSettingsSection';
import { testRegel, testVorschau } from './nummern/nummernTestdaten';
import type { NummernBereich, NummernRegel, NummernVorschau } from './nummern/nummernTypen';

const antwort = (body: unknown, status = 200) =>
    new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });

/** Kleiner Server: merkt sich gespeicherte Regeln und alle Anfragen. */
function server() {
    const regeln: Record<NummernBereich, NummernRegel> = {
        AUFTRAG: testRegel('AUFTRAG'), DOKUMENT: testRegel('DOKUMENT'), ANFRAGE: testRegel('ANFRAGE'),
    };
    const s = {
        regeln,
        vorschau: (regel: NummernRegel): NummernVorschau => testVorschau({ beispiele: [{ bezeichnung: 'Beispiel', nummer: `${regel.praefix}[${regel.muster}]${regel.suffix}` }] }),
        speichern: null as null | (() => Response),
        gespeichert: [] as NummernRegel[],
        ladeAufrufe: 0,
        protokollGesamt: 12,
        regelnKaputt: false,
        skontoKaputt: false,
        mahnungenKaputt: false,
    };
    vi.stubGlobal('fetch', vi.fn(async (input: RequestInfo | URL, init?: RequestInit) => {
        const url = new URL(String(input), 'http://localhost');
        if (url.pathname === '/api/settings/nummern') {
            s.ladeAufrufe += 1;
            if (s.regelnKaputt) return antwort({ message: 'Nummern gerade nicht erreichbar.' }, 500);
            return antwort({ regeln: Object.values(s.regeln) });
        }
        if (url.pathname.endsWith('/protokoll')) {
            const page = Number(url.searchParams.get('page'));
            const anzahl = page === 0 ? 10 : s.protokollGesamt - 10;
            return antwort({
                page, size: 10, gesamt: s.protokollGesamt,
                eintraege: Array.from({ length: anzahl }, (_, i) => ({
                    id: page * 10 + i + 1, zeitpunkt: '2026-12-23T10:15:00', benutzer: 'Max Mustermann', bereich: 'DOKUMENT', beschreibung: `Änderung ${page * 10 + i + 1}`,
                })),
            });
        }
        if (url.pathname === '/api/firma/skonto') {
            if (s.skontoKaputt) return antwort({ message: 'Skonto gerade nicht erreichbar.' }, 500);
            return antwort(init?.body ? JSON.parse(String(init.body)) : { modus: 'FUER_ALLE', prozent: 2, tage: 10 });
        }
        if (url.pathname === '/api/firma/mahnverfahren') {
            if (s.mahnungenKaputt) return antwort({ message: 'Mahnungen gerade nicht erreichbar.' }, 500);
            return antwort(init?.body ? JSON.parse(String(init.body))
                : { aktiv: true, tageBisZahlungserinnerung: 3, fristZahlungserinnerung: 7, fristErsteMahnung: 7, fristZweiteMahnung: 7 });
        }
        const regel = JSON.parse(String(init?.body)) as NummernRegel;
        if (url.pathname.endsWith('/vorschau')) return antwort(s.vorschau(regel));
        s.gespeichert.push(regel);
        if (s.speichern) return s.speichern();
        const neu = { ...regel, version: regel.version + 1, naechsteNummer: regel.naechsteNummer ?? 43 };
        s.regeln[regel.bereich] = neu;
        return antwort(neu);
    }));
    return s;
}

const bereich = (name: string) => screen.findByRole('link', { name: new RegExp(`^${name}`) });
const speichernKnopf = () => screen.getByRole('button', { name: 'Speichern' });

function zeige(thema?: string) {
    const router = createMemoryRouter([
        { path: '/', element: <><BereichProbeMitWache Bereich={NummernSettingsSection} thema={thema} /><Link to="/weg">Andere Seite</Link></> },
        { path: '/weg', element: <p>Woanders</p> },
    ]);
    render(<ToastProvider><ConfirmProvider><RouterProvider router={router} /></ConfirmProvider></ToastProvider>);
}

async function oeffne(name: string) {
    fireEvent.click(await bereich(name));
    await screen.findByRole('heading', { name: `Nummern für ${name}` });
}

async function waehleFormat(name: RegExp) {
    fireEvent.click(await screen.findByRole('combobox', { name: 'Format' }));
    fireEvent.click(await screen.findByRole('option', { name }));
}

const speichernFrei = () => waitFor(() => expect(speichernKnopf()).toBeEnabled());

describe('NummernSettingsSection', () => {
    let s: ReturnType<typeof server>;
    beforeEach(() => { s = server(); });
    afterEach(() => { vi.unstubAllGlobals(); });

    it('zeigt Aufträge „wie bisher“ mit Erklärung, ohne Zählfelder', async () => {
        zeige();
        expect(await screen.findByRole('heading', { name: 'Nummern für Aufträge' })).toBeInTheDocument();
        expect(screen.getByRole('link', { name: /^Aufträge/ })).toHaveTextContent('Wie bisher');
        expect(screen.getByRole('combobox', { name: 'Format' })).toHaveTextContent('Wie bisher');
        expect(screen.getByText(/Kunde im Jahr, dann der wievielte Auftrag/)).toBeInTheDocument();
        expect(screen.queryByLabelText('Nächste Nummer')).not.toBeInTheDocument();
        expect(speichernKnopf()).toBeDisabled();
        expect(speichernKnopf()).toHaveAttribute('title', 'Du hast noch nichts geändert.');
    });

    it('hat Skonto als eigenes Thema, auch wenn die Nummern nicht geladen werden können', async () => {
        s.regelnKaputt = true;
        zeige();
        expect(await screen.findByText('Nummern gerade nicht erreichbar.', { selector: '[role=alert]' })).toBeInTheDocument();
        const skonto = within(screen.getByRole('list', { name: 'Kundenrechnungen' })).getByRole('link', { name: /^Skonto/ });
        expect(skonto).toHaveTextContent(/Für alle: 2\s% in 10\sTagen/);
        expect(within(screen.getByRole('list', { name: 'Nummern' })).getAllByRole('link')).toHaveLength(4);

        fireEvent.click(skonto);
        fireEvent.click(await screen.findByRole('radio', { name: /Kein Skonto/ }));
        fireEvent.click(speichernKnopf());
        expect(await screen.findByText('Skonto gespeichert.')).toBeInTheDocument();
        expect(skonto).toHaveTextContent('Kein Skonto');
    });

    it('zeigt die Nummern, wenn das Skonto nicht geladen werden kann', async () => {
        s.skontoKaputt = true;
        zeige();
        expect(await screen.findByRole('heading', { name: 'Nummern für Aufträge' })).toBeInTheDocument();
        fireEvent.click(screen.getByRole('link', { name: 'Skonto' }));
        expect(await screen.findByText('Skonto gerade nicht erreichbar.', { selector: '[role=alert]' })).toBeInTheDocument();
        s.skontoKaputt = false;
        fireEvent.click(screen.getByRole('button', { name: 'Neu laden' }));
        expect(await screen.findByRole('radio', { name: /Für alle Kunden gleich/ })).toBeChecked();
    });

    it('hat Mahnungen nach Skonto als eigenes Thema, auch wenn Nummern und Skonto nicht geladen werden können', async () => {
        s.regelnKaputt = true;
        s.skontoKaputt = true;
        zeige('mahnungen');
        const mahnungen = screen.getByRole('link', { name: /^Mahnungen/ });
        expect(screen.getAllByRole('link').filter(link => link.closest('nav')).at(-1)).toBe(mahnungen);
        const schalter = await screen.findByRole('switch', { name: 'Automatisch mahnen' });
        expect(schalter).toBeChecked();
        expect(mahnungen).toHaveTextContent('eingeschaltet');
        fireEvent.click(schalter);
        fireEvent.click(speichernKnopf());
        expect(await screen.findByText('Einstellung für Mahnungen gespeichert.')).toBeInTheDocument();
        expect(mahnungen).toHaveTextContent('ausgeschaltet');
    });

    it('zeigt Nummern und Skonto, wenn die Mahnungen nicht geladen werden können', async () => {
        s.mahnungenKaputt = true;
        zeige();
        expect(await screen.findByRole('heading', { name: 'Nummern für Aufträge' })).toBeInTheDocument();
        expect(screen.getByRole('link', { name: /^Skonto/ })).toHaveTextContent(/Für alle/);
        fireEvent.click(screen.getByRole('link', { name: 'Mahnungen' }));
        expect(await screen.findByText('Mahnungen gerade nicht erreichbar.', { selector: '[role=alert]' })).toBeInTheDocument();
        s.mahnungenKaputt = false;
        fireEvent.click(screen.getByRole('button', { name: 'Neu laden' }));
        expect(await screen.findByRole('switch', { name: 'Automatisch mahnen' })).toBeChecked();
    });

    it('füllt „Als eigenes Muster anpassen“ mit genau dem heutigen Auftrags-Schema vor', async () => {
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: 'Als eigenes Muster anpassen' }));
        expect(screen.getByLabelText('Muster')).toHaveValue('{JJJJ}/{MM}/{KJ:3}{NR:2}');
        expect(screen.getByRole('radio', { name: 'jedes Jahr' })).toBeChecked();
        expect(screen.getByRole('radio', { name: 'für jeden Kunden' })).toBeChecked();
        expect(screen.getByRole('radio', { name: '0' })).toBeChecked();
        expect(screen.queryByLabelText('Nächste Nummer')).not.toBeInTheDocument();
        fireEvent.click(screen.getByRole('radio', { name: 'für den ganzen Betrieb' }));
        expect(screen.getByLabelText('Nächste Nummer')).toBeInTheDocument();
    });

    it('fragt vor dem Speichern nach, speichert die Regel und lädt die letzten Änderungen neu', async () => {
        zeige();
        await waehleFormat(/Mit Jahr \(/);
        fireEvent.change(screen.getByLabelText(/Text davor/), { target: { value: 'A-' } });
        expect(await screen.findByText('A-[{JJJJ}-{NR:4}]')).toBeInTheDocument();
        await speichernFrei();
        fireEvent.click(speichernKnopf());
        const dialog = await screen.findByRole('dialog');
        expect(within(dialog).getByText('Gilt nur für neue Belege. Bestehende bleiben unverändert.')).toBeInTheDocument();
        expect(s.gespeichert).toHaveLength(0);
        fireEvent.click(within(dialog).getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Nummern für Aufträge gespeichert.')).toBeInTheDocument();
        expect(s.gespeichert[0]).toMatchObject({ bereich: 'AUFTRAG', format: 'MUSTER', muster: '{JJJJ}-{NR:4}', praefix: 'A-', zaehltNeu: 'JAHR', naechsteNummer: null, version: 0 });
        expect(speichernKnopf()).toBeDisabled();
        expect(await bereich('Aufträge')).toHaveTextContent('Mit Jahr (');
        expect(vi.mocked(fetch).mock.calls.filter(([url]) => String(url).includes('/protokoll'))).toHaveLength(2);
    });

    it('sperrt Speichern bei ungültigem Muster und zeigt die Meldung des Servers', async () => {
        s.vorschau = (regel) => (regel.muster.includes('{NR') ? testVorschau()
            : testVorschau({ gueltig: false, meldung: 'Im Muster fehlt die laufende Zahl.', beispiele: [], naechsteNummer: null, zaehlerErklaerung: null }));
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: 'Als eigenes Muster anpassen' }));
        await speichernFrei();
        fireEvent.change(screen.getByLabelText('Muster'), { target: { value: '{JJJJ}' } });
        expect(speichernKnopf()).toBeDisabled();
        expect(await screen.findByText('Im Muster fehlt die laufende Zahl.')).toBeInTheDocument();
        expect(speichernKnopf()).toBeDisabled();
        expect(speichernKnopf()).toHaveAttribute('title', 'Im Muster fehlt die laufende Zahl.');
    });

    it('setzt Bausteine an der Schreibmarke ein', async () => {
        zeige();
        fireEvent.click(await screen.findByRole('button', { name: 'Als eigenes Muster anpassen' }));
        const feld = screen.getByLabelText('Muster') as HTMLInputElement;
        feld.setSelectionRange(6, 6);
        fireEvent.select(feld);
        fireEvent.click(screen.getByRole('button', { name: 'Kundennummer einfügen' }));
        fireEvent.click(screen.getByRole('button', { name: '- einfügen' }));
        expect(feld).toHaveValue('{JJJJ}{KN}-/{MM}/{KJ:3}{NR:2}');
    });

    it('zeigt bei 409 die Meldung und lädt den neuen Stand', async () => {
        zeige();
        await waehleFormat(/Mit Jahr \(/);
        await speichernFrei();
        s.speichern = () => antwort({ message: 'Die Einstellung wurde inzwischen geändert.' }, 409);
        s.regeln.AUFTRAG = testRegel('AUFTRAG', { format: 'MUSTER', muster: '{NR}', zaehltNeu: 'NIE', version: 5 });
        fireEvent.click(speichernKnopf());
        fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Die Einstellung wurde inzwischen geändert.')).toBeInTheDocument();
        await waitFor(() => expect(screen.getByRole('combobox', { name: 'Format' })).toHaveTextContent('Einfach hochzählen'));
        expect(s.ladeAufrufe).toBe(2);
    });

    it('behält die Eingaben, wenn das Speichern abgelehnt wird', async () => {
        zeige();
        await waehleFormat(/Mit Jahr \(/);
        await speichernFrei();
        s.speichern = () => antwort({ message: 'Nummer 3 ist schon vergeben.' }, 400);
        fireEvent.click(speichernKnopf());
        fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Speichern' }));
        expect(await screen.findByText('Nummer 3 ist schon vergeben.')).toBeInTheDocument();
        expect(screen.getByRole('combobox', { name: 'Format' })).toHaveTextContent('Mit Jahr');
    });

    it('fragt beim Bereichswechsel und beim Verlassen der Seite nach ungespeicherten Änderungen', async () => {
        zeige();
        await waehleFormat(/Mit Jahr \(/);
        fireEvent.click(await bereich('Anfragen'));
        fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Abbrechen' }));
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
        expect(await bereich('Aufträge')).toHaveAttribute('aria-current', 'true');

        fireEvent.click(screen.getByRole('link', { name: 'Andere Seite' }));
        expect(await screen.findByRole('dialog')).toBeInTheDocument();
        expect(screen.queryByText('Woanders')).not.toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Abbrechen' }));
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());

        fireEvent.click(await bereich('Anfragen'));
        fireEvent.click(await screen.findByRole('button', { name: 'Verwerfen' }));
        expect(await screen.findByRole('heading', { name: 'Nummern für Anfragen' })).toBeInTheDocument();
        expect(screen.getByRole('combobox', { name: 'Format' })).toHaveTextContent('Keine eigene Nummer (wie bisher)');
        // Verworfen heißt weg: Zurück bei den Aufträgen steht wieder der gespeicherte Stand.
        await oeffne('Aufträge');
        expect(await screen.findByRole('combobox', { name: 'Format' })).toHaveTextContent('Wie bisher');
        expect(speichernKnopf()).toBeDisabled();
    });

    it('hat bei Dokumenten einen Text davor je Dokumentart, die nächste Nummer und den Schalter für Folgedokumente', async () => {
        zeige();
        await oeffne('Dokumente');
        const angebot = await screen.findByLabelText('Text davor für Angebot');
        expect(angebot).toHaveValue('AG-');
        const schalter = screen.getByRole('switch', { name: 'Folgedokumente übernehmen die Nummer' });
        expect(schalter).not.toBeChecked();
        await waehleFormat(/Mit Jahr und Monat/);
        expect(schalter).toBeChecked();
        fireEvent.change(angebot, { target: { value: '' } });
        fireEvent.change(screen.getByLabelText('Nächste Nummer'), { target: { value: '12x0' } });
        await speichernFrei();
        fireEvent.click(speichernKnopf());
        fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Speichern' }));
        await screen.findByText('Nummern für Dokumente gespeichert.');
        expect(s.gespeichert[0]).toMatchObject({ naechsteNummer: 120, folgedokumenteUebernehmen: true });
        expect(s.gespeichert[0].dokumentPraefixe[0]).toEqual({ typ: 'ANGEBOT', bezeichnung: 'Angebot', praefix: '' });
    });

    it('lässt den selbst umgestellten Schalter für Folgedokumente beim Formatwechsel stehen, bis gespeichert ist', async () => {
        zeige();
        await oeffne('Dokumente');
        await waehleFormat(/Mit Jahr \(/);
        const schalter = screen.getByRole('switch', { name: 'Folgedokumente übernehmen die Nummer' });
        expect(schalter).toBeChecked();
        fireEvent.click(schalter);
        await waehleFormat(/Mit Jahr und Monat/);
        expect(schalter).not.toBeChecked();
        await speichernFrei();
        fireEvent.click(speichernKnopf());
        fireEvent.click(within(await screen.findByRole('dialog')).getByRole('button', { name: 'Speichern' }));
        await screen.findByText('Nummern für Dokumente gespeichert.');
        await waehleFormat(/Mit Jahr \(/);
        expect(schalter).toBeChecked();
    });

    it('lässt „Nächste Nummer“ leer und ausfüllbar, wenn der Server keine freie Zahl vorschlägt', async () => {
        s.vorschau = (regel) => testVorschau({ naechsteNummer: regel.naechsteNummer });
        zeige();
        await oeffne('Dokumente');
        const feld = await screen.findByLabelText('Nächste Nummer');
        await waitFor(() => expect(feld).toHaveValue(''));
        fireEvent.change(feld, { target: { value: '90000' } });
        expect(feld).toHaveValue('90000');
        await speichernFrei();
    });

    it('zeigt die letzten Änderungen seitenweise und nur zum Lesen', async () => {
        zeige('protokoll');
        const liste = await screen.findByRole('region', { name: 'Letzte Änderungen' });
        expect(await within(liste).findByText('Änderung 1')).toBeInTheDocument();
        expect(within(liste).getByText('10 von 12 angezeigt')).toBeInTheDocument();
        expect(await bereich('Protokoll')).toHaveTextContent('12 Änderungen');
        expect(within(liste).queryByRole('button', { name: /löschen|bearbeiten/i })).not.toBeInTheDocument();
        fireEvent.click(within(liste).getByRole('button', { name: 'Mehr laden' }));
        expect(await within(liste).findByText('Änderung 12')).toBeInTheDocument();
    });

    it('zeigt einen Fehler beim Laden mit „Neu laden“', async () => {
        const normal = globalThis.fetch;
        vi.stubGlobal('fetch', vi.fn(async () => antwort({ message: 'Server gestört.' }, 500)));
        zeige();
        const knopf = await screen.findByRole('button', { name: 'Neu laden' });
        vi.stubGlobal('fetch', normal);
        fireEvent.click(knopf);
        expect(await screen.findByRole('combobox', { name: 'Format' })).toBeInTheDocument();
    });
});
