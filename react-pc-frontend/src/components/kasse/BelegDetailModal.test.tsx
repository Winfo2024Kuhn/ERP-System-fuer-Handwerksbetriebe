import { afterEach, describe, expect, it, vi } from 'vitest';
import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { ToastProvider } from '../ui/toast';
import { BelegDetailModal } from './BelegDetailModal';
import { beleg as testBeleg } from '../../features/belege/belegTestdaten';
import type { Beleg, Zahlungsart } from '../../types';

afterEach(() => { cleanup(); vi.unstubAllGlobals(); });

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
const zahlungsarten = ['Bar', 'Überweisung', 'Rechnung'].map((bezeichnung, i) => ({ id: i + 1, bezeichnung, aktiv: true, sortierung: i })) as Zahlungsart[];
const rechnung = (teil: Partial<Beleg> = {}) => testBeleg({
    id: 5, dokumentTyp: 'RECHNUNG', belegKategorie: 'BANK', zahlungsart: 'Überweisung', lieferantId: 8, lieferantName: 'Muster Tankstelle', betragBrutto: 50, ...teil,
});

interface Optionen { detail?: Beleg; antwort?: () => Response; sonst?: (pfad: string) => Response | undefined }

async function oeffne(beleg: Beleg, { detail = beleg, antwort = () => json({ ...beleg, uebernahme: null }), sonst }: Optionen = {}) {
    const gesendet: Record<string, unknown>[] = [];
    const pfade: string[] = [];
    vi.stubGlobal('fetch', vi.fn(async (eingabe: RequestInfo | URL, init?: RequestInit) => {
        const pfad = String(eingabe);
        pfade.push(pfad);
        if (init?.method === 'PUT') { gesendet.push(JSON.parse(String(init.body))); return antwort(); }
        if (pfad === '/api/buchhaltung/belege/5') return json(detail);
        return sonst?.(pfad) ?? json(pfad.includes('/api/lieferanten') ? { lieferanten: [], gesamt: 0 } : []);
    }));
    const onSaved = vi.fn();
    render(<ToastProvider><BelegDetailModal beleg={beleg} sachkonten={[]} zahlungsarten={zahlungsarten} onClose={vi.fn()} onSaved={onSaved} onDeleted={vi.fn()} /></ToastProvider>);
    // Erst nach dem Detail ist Speichern erlaubt.
    await waitFor(() => expect(pfade).toContain('/api/buchhaltung/belege/5'));
    await waitFor(() => expect(screen.getByRole('button', { name: 'Prüfen & speichern' })).toBeEnabled());
    await new Promise(weiter => setTimeout(weiter, 0));
    return { gesendet, pfade, onSaved };
}

const waehle = (feld: string, option: string) => {
    fireEvent.click(screen.getByRole('combobox', { name: feld }));
    fireEvent.click(screen.getByRole('option', { name: option }));
};
const speichern = () => fireEvent.click(screen.getByRole('button', { name: 'Prüfen & speichern' }));

describe('BelegDetailModal: Aufbau', () => {
    it('fragt erst nach dem Lieferanten, dann nach der Zahlung, und kennt keine Baustelle mehr', async () => {
        const { pfade } = await oeffne(rechnung());
        const titel = screen.getAllByRole('heading', { level: 3 }).map(h => h.textContent);
        expect(titel).toEqual(['Wie viel und wann?', 'Was ist das für ein Beleg?', 'Wie wurde bezahlt?', 'Von wem war der Beleg?', 'Ist die Rechnung schon bezahlt?', 'Wofür war das?']);
        expect(screen.queryByText(/Baustelle/)).not.toBeInTheDocument();
        expect(pfade.some(p => p.includes('kostenstellen'))).toBe(false);
    });

    it.each(['Von wem war der Beleg?', 'Ist die Rechnung schon bezahlt?', 'Wofür war das?'])('erklärt „%s“ mit einem Info-Knopf', async (titel) => {
        await oeffne(rechnung());
        fireEvent.click(screen.getByRole('button', { name: `Mehr zu: ${titel}` }));
        const info = screen.getByRole('dialog', { name: titel });
        expect(within(info).getByText('Was bewirkt das?')).toBeInTheDocument();
    });

    it('nennt bei fest gebuchten Belegen keine Kostenstelle', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => json(rechnung({ festgeschrieben: true }))));
        render(<ToastProvider><BelegDetailModal beleg={rechnung({ festgeschrieben: true })} sachkonten={[]} zahlungsarten={zahlungsarten} onClose={vi.fn()} onSaved={vi.fn()} onDeleted={vi.fn()} /></ToastProvider>);
        expect(screen.getByText('Dieser Beleg ist fest gebucht.')).toBeInTheDocument();
        expect(screen.queryByText(/Kostenstelle/)).not.toBeInTheDocument();
        expect(screen.getByText(/Art des Belegs/)).toBeInTheDocument();
        expect(screen.getByRole('combobox', { name: 'Was ist das für ein Beleg?' })).toBeDisabled();
    });
});

describe('BelegDetailModal: Art des Belegs', () => {
    it('ist mit der erkannten Art vorbelegt und sendet sie unverändert nicht mit', async () => {
        const { gesendet } = await oeffne(rechnung());
        expect(screen.getByRole('combobox', { name: 'Was ist das für ein Beleg?' })).toHaveTextContent('Rechnung');
        speichern();
        await waitFor(() => expect(gesendet).toHaveLength(1));
        expect(gesendet[0]).not.toHaveProperty('dokumentTyp');
        expect(gesendet[0]).not.toHaveProperty('kostenstellenSplits');
        expect(gesendet[0]).not.toHaveProperty('kostenstelleId');
        expect(gesendet[0]).toMatchObject({ lieferantId: 8, zahlungsstatus: 'OFFEN', bezahltAm: null });
    });

    it('zeigt eine erst im Detail erkannte Art und sendet die Änderung ohne Zahlungsstand', async () => {
        const { gesendet } = await oeffne(rechnung({ dokumentTyp: null }), { detail: rechnung() });
        await waitFor(() => expect(screen.getByText('Ist die Rechnung schon bezahlt?')).toBeInTheDocument());
        waehle('Was ist das für ein Beleg?', 'Lieferschein');
        expect(screen.queryByText('Ist die Rechnung schon bezahlt?')).not.toBeInTheDocument();
        speichern();
        await waitFor(() => expect(gesendet).toHaveLength(1));
        expect(gesendet[0]).toMatchObject({ dokumentTyp: 'LIEFERSCHEIN' });
        expect(gesendet[0]).not.toHaveProperty('zahlungsstatus');
    });

    it('fragt bei Zahlungsart „Rechnung“ auch bei einem Kassenbon nach der Zahlung', async () => {
        await oeffne(rechnung({ dokumentTyp: null, lieferantId: null, lieferantName: null }));
        expect(screen.queryByText('Ist die Rechnung schon bezahlt?')).not.toBeInTheDocument();
        waehle('Wie wurde bezahlt?', 'Rechnung');
        expect(screen.getByText('Ist die Rechnung schon bezahlt?')).toBeInTheDocument();
    });
});

describe('BelegDetailModal: Lieferant', () => {
    it('verlangt bei einer offenen Rechnung den Lieferanten, direkt am Feld und ohne zu speichern', async () => {
        const { gesendet } = await oeffne(rechnung({ lieferantId: null, lieferantName: null }));
        speichern();
        const meldung = await screen.findByText('Bitte wähle aus, von wem die Rechnung ist.');
        expect(meldung).toHaveAttribute('role', 'alert');
        const knopf = screen.getByRole('button', { name: 'Wählen' });
        expect(knopf).toHaveFocus();
        expect(knopf).toHaveAccessibleDescription('Bitte wähle aus, von wem die Rechnung ist.');
        expect(gesendet).toHaveLength(0);

        // Ist die Rechnung bezahlt, braucht es keinen Lieferanten.
        fireEvent.click(screen.getByRole('radio', { name: /Ja, bezahlt/ }));
        expect(screen.queryByText('Bitte wähle aus, von wem die Rechnung ist.')).not.toBeInTheDocument();
        speichern();
        await waitFor(() => expect(gesendet).toHaveLength(1));
        expect(gesendet[0]).toMatchObject({ zahlungsstatus: 'BEZAHLT', lieferantId: null });
    });

    it('nimmt den Lieferanten mit „Entfernen“ wieder weg und sendet 0', async () => {
        const { gesendet } = await oeffne(rechnung({ zahlungsart: 'Bar' }));
        expect(screen.getByRole('button', { name: 'Wechseln' })).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Entfernen' }));
        expect(screen.getByRole('textbox', { name: 'Lieferant' })).toHaveValue('');
        expect(screen.queryByRole('button', { name: 'Entfernen' })).not.toBeInTheDocument();
        speichern();
        await waitFor(() => expect(gesendet).toHaveLength(1));
        expect(gesendet[0]?.lieferantId).toBe(0);
    });
});

describe('BelegDetailModal: Kassenbon mit Lieferant', () => {
    const frage = 'Ist die Rechnung schon bezahlt?';

    it.each([null, 'SONSTIG', 'BELEG'])('fragt bei Art %s und Überweisung nach der Zahlung und sendet den Stand', async (dokumentTyp) => {
        const { gesendet } = await oeffne(rechnung({ dokumentTyp } as Partial<Beleg>));
        expect(screen.getByText(frage)).toBeInTheDocument();
        expect(screen.getByRole('radio', { name: 'Nein, noch nicht bezahlt' })).toBeChecked();
        speichern();
        await waitFor(() => expect(gesendet).toHaveLength(1));
        expect(gesendet[0]).toMatchObject({ zahlungsstatus: 'OFFEN', bezahltAm: null, lieferantId: 8 });
    });

    it('lässt die Frage weg, sobald der Lieferant entfernt ist, und sendet keinen Zahlungsstand', async () => {
        const { gesendet } = await oeffne(rechnung({ dokumentTyp: null }));
        // Beim Kassenbon ist der Lieferant freiwillig, also steht dort auch kein „Pflicht“.
        expect(screen.queryByText(/^Pflicht/)).not.toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Entfernen' }));
        expect(screen.queryByText(frage)).not.toBeInTheDocument();
        speichern();
        await waitFor(() => expect(gesendet).toHaveLength(1));
        expect(gesendet[0]).toMatchObject({ lieferantId: 0 });
        expect(gesendet[0]).not.toHaveProperty('zahlungsstatus');
    });

    it.each([['Bar', {}], ['Überweisung', { belegKategorie: 'PRIVATENTNAHME' }]] as const)('fragt nicht bei %s %o', async (zahlungsart, teil) => {
        await oeffne(rechnung({ dokumentTyp: null, zahlungsart, ...teil }));
        expect(screen.queryByText(frage)).not.toBeInTheDocument();
    });
});

describe('BelegDetailModal: Bezahlt am', () => {
    it('sendet bei Bar das Belegdatum aus dem Formular statt heute', async () => {
        const { gesendet } = await oeffne(rechnung({ zahlungsart: 'Bar', belegDatum: '2026-09-01' }));
        speichern();
        await waitFor(() => expect(gesendet).toHaveLength(1));
        expect(gesendet[0]).toMatchObject({ zahlungsstatus: 'BEZAHLT', bezahltAm: '2026-09-01', belegDatum: '2026-09-01' });
    });

    it.each([{ belegKategorie: 'PRIVATEINLAGE' }, { belegKategorie: 'PRIVATENTNAHME' }, { istUmbuchung: true }] as const)('fragt und sendet bei %o nichts zur Zahlung', async (teil) => {
        const { gesendet } = await oeffne(rechnung(teil));
        expect(screen.queryByText('Ist die Rechnung schon bezahlt?')).not.toBeInTheDocument();
        speichern();
        await waitFor(() => expect(gesendet).toHaveLength(1));
        expect(gesendet[0]).not.toHaveProperty('zahlungsstatus');
        expect(gesendet[0]).not.toHaveProperty('bezahltAm');
    });

    it('rät bei doppelter Rechnung nur dann zum Nachsehen, wenn sie bezahlt ist', async () => {
        await oeffne(rechnung({ zahlungsart: 'Bar' }), { antwort: () => json({ ...rechnung(), uebernahme: 'SCHON_VORHANDEN' }) });
        speichern();
        expect(await screen.findByText(/Prüf in Offene Posten, ob sie dort schon als bezahlt steht/)).toBeInTheDocument();
    });
});

describe('BelegDetailModal: Kassenstand', () => {
    const saldo = (pfad: string) => pfad === '/api/buchhaltung/kasse/saldo' ? json({ saldo: 200, mindestbestand: 0 }) : undefined;

    it('zeigt ihn bei Überweisung nicht, auch wenn der Beleg noch als Kassenausgabe abgelegt ist', async () => {
        const { pfade } = await oeffne(rechnung({ belegKategorie: 'KASSE_AUSGABE' }), { sonst: saldo });
        expect(screen.queryByText(/Kassenstand jetzt/)).not.toBeInTheDocument();
        expect(pfade).not.toContain('/api/buchhaltung/kasse/saldo');
    });

    it('folgt der gewählten Zahlungsart in beide Richtungen', async () => {
        await oeffne(rechnung(), { sonst: saldo });
        waehle('Wie wurde bezahlt?', 'Bar');
        expect(await screen.findByText(/Kassenstand jetzt/)).toHaveTextContent('200,00 €');
        expect(screen.getByText(/Nach Validierung/)).toHaveTextContent('150,00 €');
        waehle('Wie wurde bezahlt?', 'Überweisung');
        expect(screen.queryByText(/Kassenstand jetzt/)).not.toBeInTheDocument();
    });
});

describe('BelegDetailModal: Rückmeldung', () => {
    it.each([
        ['OFFENE_POSTEN', 'status', 'Beleg gespeichert. Die Rechnung steht jetzt in Offene Posten.'],
        ['SCHON_VORHANDEN', 'alert', /gibt es bei dem Lieferanten schon/],
        [null, 'status', 'Beleg gespeichert.'],
    ] as const)('meldet %s als Toast', async (uebernahme, rolle, text) => {
        const { onSaved } = await oeffne(rechnung(), { antwort: () => json({ ...rechnung(), uebernahme }) });
        speichern();
        const toast = (await screen.findByText(text)).closest(`[role="${rolle}"]`);
        expect(toast).not.toBeNull();
        expect(onSaved).toHaveBeenCalledOnce();
    });

    it('zeigt bei 409 ohne Kassenstand die Meldung des Servers und behält die Eingaben', async () => {
        const { onSaved } = await oeffne(rechnung(), { antwort: () => json({ message: 'Die Rechnung ist schon genehmigt.' }, 409) });
        fireEvent.change(screen.getByRole('textbox', { name: 'Betrag (€)' }), { target: { value: '77,70' } });
        speichern();
        expect(await screen.findByText('Die Rechnung ist schon genehmigt.')).toBeInTheDocument();
        expect(screen.queryByRole('button', { name: /Privateinlage/ })).not.toBeInTheDocument();
        expect(screen.getByRole('textbox', { name: 'Betrag (€)' })).toHaveValue('77,70');
        expect(onSaved).not.toHaveBeenCalled();
    });

    it('meldet, wenn die Belegdetails nicht geladen werden können', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => { throw new TypeError('Failed to fetch'); }));
        render(<ToastProvider><BelegDetailModal beleg={rechnung()} sachkonten={[]} zahlungsarten={zahlungsarten} onClose={vi.fn()} onSaved={vi.fn()} onDeleted={vi.fn()} /></ToastProvider>);
        expect(await screen.findByText(/Die Belegdetails konnten nicht geladen werden/)).toBeInTheDocument();
    });
});
