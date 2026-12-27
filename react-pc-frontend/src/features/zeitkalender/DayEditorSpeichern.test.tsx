import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { DayEditorModal } from './DayEditorModal';
import type { Buchung } from './kalenderTypen';

const { toast } = vi.hoisted(() => ({ toast: { error: vi.fn(), success: vi.fn(), warning: vi.fn(), info: vi.fn() } }));
vi.mock('../../components/ui/toast', () => ({ useToast: () => toast }));
vi.mock('../../auth/AuthContext', () => ({ useAuth: () => ({ isAdmin: true }) }));
vi.mock('../../components/ui/confirm-dialog', () => ({ useConfirm: () => vi.fn() }));

const b = (id: number, start: string, ende: string | null, patch: Partial<Buchung> = {}): Buchung => ({
    id, projektId: 1, arbeitsgangId: 1, projektName: 'Musterhaus', arbeitsgangName: 'Montage',
    startZeit: start, endeZeit: ende, dauerMinuten: null, dauerFormatiert: null, notiz: '', typ: 'ARBEIT', ...patch,
});
const pause = (id: number, start: string, ende: string) => b(id, start, ende, { typ: 'PAUSE', projektId: -1 });

interface Aufruf { weg: string; inhalt: Record<string, unknown> }
let aufrufe: Aufruf[];
/** Aufrufe wie „PUT 1“, die der Server ablehnt. */
let abgelehnt: string[];
/** Zusätzliche Antwortfelder je Aufruf, z. B. vom Server angeschlossene Zeiten. */
let antworten: Record<string, object>;
/** Hält die Antworten des Servers zurück, bis der Test sie freigibt. */
let warteAufFreigabe: Promise<void> | undefined;

beforeEach(() => {
    aufrufe = [];
    abgelehnt = [];
    antworten = {};
    warteAufFreigabe = undefined;
    Object.values(toast).forEach(f => f.mockReset());
    let naechsteId = 100;
    vi.stubGlobal('fetch', vi.fn(async (url: string, init: RequestInit) => {
        const id = url.split('/buchungen/')[1];
        const weg = id ? `${init.method} ${id}` : `${init.method}`;
        aufrufe.push({ weg, inhalt: JSON.parse(String(init.body)) });
        await warteAufFreigabe;
        if (abgelehnt.includes(weg)) return new Response(JSON.stringify({ message: 'Server sagt nein.' }), { status: 400, headers: { 'Content-Type': 'application/json' } });
        return new Response(JSON.stringify({ id: id ? Number(id) : naechsteId++, ...antworten[weg] }), { status: 200, headers: { 'Content-Type': 'application/json' } });
    }));
});
afterEach(() => vi.unstubAllGlobals());

const zeigeMit = (onClose: () => void, ...buchungen: Buchung[]) => render(<DayEditorModal
    tag={{ datum: '2026-11-18', wochentag: 3, istFeiertag: false, feiertagName: null, sollStunden: 8, istStunden: 4, buchungen }}
    mitarbeiterId={1} projekte={[]} arbeitsgaenge={[{ id: 1, beschreibung: 'Montage' }]} onClose={onClose}
/>);
const zeige = (...buchungen: Buchung[]) => zeigeMit(vi.fn(), ...buchungen);
const feld = (name: string) => screen.getByRole('textbox', { name });
const tippe = (name: string, wert: string) => fireEvent.change(feld(name), { target: { value: wert } });
/** „Alle Speichern“ klicken; der Knopf heißt kurz nach dem Erfolg „Gespeichert!“. */
const speichern = () => fireEvent.click(screen.getByRole('button', { name: /Alle Speichern|Gespeichert!/ }));
const fertig = (anzahl: number) => waitFor(() => {
    expect(aufrufe).toHaveLength(anzahl);
    expect(screen.getByRole('button', { name: /Alle Speichern|Gespeichert!/ })).toBeEnabled();
});
const rueckfrage = () => screen.findByRole('dialog', { name: 'Buchungen überschneiden sich' });
const zeiten = (i: Record<string, unknown>) => [i.startZeit, i.endeZeit].map(z => (typeof z === 'string' ? z.slice(11) : z));

describe('Speichern schickt nur geänderte Uhrzeiten', () => {
    it('lässt den Beginn weg, wenn nur das Ende geändert wurde', async () => {
        zeige(b(1, '16:43', '17:00'));
        tippe('Bis Buchung 1', '17:30');
        speichern();
        await fertig(1);
        expect(aufrufe[0].weg).toBe('PUT 1');
        expect(aufrufe[0].inhalt).not.toHaveProperty('startZeit');
        expect(aufrufe[0].inhalt.endeZeit).toBe('2026-11-18T17:30:00');
    });

    it('lässt eine hin und zurück getippte Uhrzeit weg', async () => {
        zeige(b(1, '16:43', '17:00'));
        tippe('Von Buchung 1', '16:50');
        tippe('Von Buchung 1', '16:43');
        speichern();
        await fertig(1);
        expect(aufrufe[0].inhalt).not.toHaveProperty('startZeit');
        expect(aufrufe[0].inhalt).not.toHaveProperty('endeZeit');
    });

    it('vergleicht nach dem Speichern mit dem neuen Stand', async () => {
        zeige(b(1, '07:00', '12:00'));
        tippe('Bis Buchung 1', '13:00');
        speichern();
        await fertig(1);
        tippe('Bis Buchung 1', '12:00');
        speichern();
        await fertig(2);
        expect(aufrufe[1].inhalt.endeZeit).toBe('2026-11-18T12:00:00');
        expect(aufrufe[1].inhalt).not.toHaveProperty('startZeit');
    });

    it('merkt sich auch den Stand einer gerade angelegten Buchung', async () => {
        zeige(b(-900, '07:00', '12:00'));
        speichern();
        await fertig(1);
        expect(aufrufe[0].weg).toBe('POST');
        tippe('Bis Buchung 1', '13:00');
        speichern();
        await fertig(2);
        expect(aufrufe[1].weg).toBe('PUT 100');
        expect(aufrufe[1].inhalt).not.toHaveProperty('startZeit');
        expect(aufrufe[1].inhalt.endeZeit).toBe('2026-11-18T13:00:00');
    });

    it('schickt den durch eine Pause verschobenen Beginn mit', async () => {
        zeige(b(1, '07:00', '12:00'), pause(2, '12:00', '12:30'), b(3, '12:30', '16:00'));
        tippe('Bis Buchung 2', '13:00');
        speichern();
        await fertig(2);
        expect(aufrufe.map(a => [a.weg, ...zeiten(a.inhalt)])).toEqual([['PUT 3', '13:00:00', undefined], ['PUT 2', undefined, '13:00:00']]);
    });
});

describe('Stand nach dem Speichern', () => {
    it('übernimmt die Zeiten, die der Server wirklich gespeichert hat', async () => {
        antworten['PUT 1'] = { startZeit: '08:00', endeZeit: '12:00' };
        zeige(b(1, '08:00', '11:00'));
        tippe('Bis Buchung 1', '12:01');
        speichern();
        await fertig(1);
        expect(feld('Bis Buchung 1')).toHaveValue('12:00');

        tippe('Bis Buchung 1', '12:01');
        speichern();
        await fertig(2);
        expect(zeiten(aufrufe[1].inhalt)).toEqual([undefined, '12:01:00']);
    });

    it('verlegt eine Grenze nach hinten, indem zuerst der spätere Eintrag Platz macht', async () => {
        zeige(b(1, '08:00', '12:00'), b(2, '12:00', '16:00'));
        tippe('Bis Buchung 1', '12:01');
        tippe('Von Buchung 2', '12:01');
        speichern();
        await fertig(2);
        expect(aufrufe.map(a => a.weg)).toEqual(['PUT 2', 'PUT 1']);
    });
});

describe('Während Rückfrage und Speichern', () => {
    const duplizieren = () => fireEvent.keyDown(window, { key: 'd', ctrlKey: true });
    const zeilen = () => screen.getAllByRole('textbox', { name: /^Von Buchung/, hidden: true });

    it('wirken Tastenkürzel nicht, solange die Rückfrage offen ist', async () => {
        zeige(b(1, '07:00', '12:00'), pause(2, '11:00', '12:30'));
        speichern();
        const dialog = await rueckfrage();
        duplizieren();
        expect(zeilen()).toHaveLength(2);
        fireEvent.click(within(dialog).getByRole('button', { name: 'Abbrechen' }));
        duplizieren();
        expect(zeilen()).toHaveLength(3);
    });

    it('sind Liste, Tastenkürzel und Schließen gesperrt, bis alles gespeichert ist', async () => {
        let freigeben = () => {};
        warteAufFreigabe = new Promise(fertigMelden => { freigeben = fertigMelden; });
        const onClose = vi.fn();
        zeigeMit(onClose, b(1, '07:00', '12:00'));
        tippe('Bis Buchung 1', '13:00');
        speichern();
        const liste = feld('Bis Buchung 1').closest('[data-testid="tag-liste"]');
        expect(liste).toHaveAttribute('inert');
        expect(liste).toContainElement(screen.getByRole('button', { name: 'Neue Buchung', hidden: true }));
        duplizieren();
        expect(zeilen()).toHaveLength(1);
        for (const name of ['Schließen', 'Tageserfassung schließen']) {
            const knopf = screen.getByRole('button', { name });
            expect(knopf).toBeDisabled();
            expect(knopf).toHaveAttribute('title', 'Wird gerade gespeichert');
        }

        freigeben();
        await fertig(1);
        expect(liste).not.toHaveAttribute('inert');
        fireEvent.click(screen.getByRole('button', { name: 'Schließen' }));
        await waitFor(() => expect(onClose).toHaveBeenCalledOnce());
    });
});

describe('Rückfrage bei Überschneidungen', () => {
    it('„Abbrechen“ speichert nichts und behält die Eingaben', async () => {
        zeige(b(1, '07:00', '12:00'), pause(2, '12:00', '12:30'));
        tippe('Bis Buchung 1', '12:15');
        speichern();
        fireEvent.click(within(await rueckfrage()).getByRole('button', { name: 'Abbrechen' }));
        expect(screen.queryByRole('dialog', { name: 'Buchungen überschneiden sich' })).not.toBeInTheDocument();
        expect(aufrufe).toEqual([]);
        expect(feld('Bis Buchung 1')).toHaveValue('12:15');
    });

    it('„Trotzdem speichern“ schickt die Zeiten wie eingetippt', async () => {
        zeige(b(1, '07:00', '12:00'), pause(2, '12:00', '12:30'));
        tippe('Bis Buchung 1', '12:15');
        speichern();
        fireEvent.click(within(await rueckfrage()).getByRole('button', { name: 'Trotzdem speichern' }));
        await fertig(1);
        expect(zeiten(aufrufe[0].inhalt)).toEqual([undefined, '12:15:00']);
    });

    it('„Kürzen und speichern“ kürzt zuerst den Bestand und legt danach den abgeteilten Teil an', async () => {
        zeige(b(-901, '09:00', '10:00'), b(1, '07:00', '16:00'));
        speichern();
        fireEvent.click(within(await rueckfrage()).getByRole('button', { name: 'Kürzen und speichern' }));
        await fertig(3);
        expect(aufrufe.map(a => [a.weg, ...zeiten(a.inhalt)])).toEqual([
            ['PUT 1', undefined, '09:00:00'], ['POST', '09:00:00', '10:00:00'], ['POST', '10:00:00', '16:00:00'],
        ]);
        expect([1, 2, 3].map(n => [feld(`Von Buchung ${n}`), feld(`Bis Buchung ${n}`)].map(f => (f as HTMLInputElement).value)))
            .toEqual([['07:00', '09:00'], ['09:00', '10:00'], ['10:00', '16:00']]);

        // Alles gespeichert: ein zweites Speichern schickt nichts mehr.
        speichern();
        await fertig(3);
    });

    it('legt nach einem Teilfehler beim zweiten Speichern nichts doppelt an', async () => {
        abgelehnt = ['PUT 1'];
        zeige(b(-902, '09:00', '10:00'), b(1, '07:00', '16:00'));
        speichern();
        fireEvent.click(within(await rueckfrage()).getByRole('button', { name: 'Kürzen und speichern' }));
        // Der abgeteilte Rest wartet, solange der gekürzte Bestand nicht gespeichert ist: sonst zählt er doppelt.
        await fertig(2);
        expect(aufrufe.map(a => a.weg)).toEqual(['PUT 1', 'POST']);
        expect(toast.error).toHaveBeenCalledWith('Server sagt nein.');
        expect(feld('Bis Buchung 1')).toHaveValue('09:00');

        abgelehnt = [];
        speichern();
        await fertig(4);
        expect(aufrufe.slice(2).map(a => [a.weg, ...zeiten(a.inhalt)])).toEqual([['PUT 1', undefined, '09:00:00'], ['POST', '10:00:00', '16:00:00']]);
    });

    it('zeigt den gekürzten Stand, wenn an der gekürzten Buchung noch die Tätigkeit fehlt', async () => {
        zeige(b(1, '07:00', '12:15', { arbeitsgangId: undefined }), pause(2, '12:00', '12:30'));
        speichern();
        fireEvent.click(within(await rueckfrage()).getByRole('button', { name: 'Kürzen und speichern' }));
        await waitFor(() => expect(toast.error).toHaveBeenCalledWith('Bitte für jede geänderte Buchung ein Projekt und eine Tätigkeit wählen.'));
        expect(aufrufe).toEqual([]);
        expect(feld('Bis Buchung 1')).toHaveValue('12:00');
    });

    it('sperrt „Trotzdem speichern“, wenn zwei neue Einträge gleich beginnen', async () => {
        zeige(b(-903, '07:00', '09:00'), b(-904, '07:00', '09:00'));
        speichern();
        expect(within(await rueckfrage()).getByRole('button', { name: 'Trotzdem speichern' })).toBeDisabled();
    });
});
