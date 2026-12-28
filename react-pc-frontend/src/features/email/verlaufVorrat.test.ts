import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import {
    FRISCH_MS, HOECHSTENS_GEMERKT, HOECHSTENS_VORLADEN,
    gemerkterVerlauf, holeVerlauf, holeVerlaufNeu, ladeVerlaufVor, vergissNachAenderung, vergissVerlaeufe,
} from './verlaufVorrat';

/** Dummy-Verläufe (DSGVO), Antworten einzeln steuerbar. */
const verlauf = (id: number) => ({ rootEmailId: id, focusedEmailId: id, emails: [] });
let offen: Array<{ id: number; antworte: (res: Response) => void; scheitere: () => void }>;
const fetchMock = vi.fn((url: string) => new Promise<Response>((antworte, scheitere) => {
    offen.push({ id: Number(url.split('/')[3]), antworte, scheitere: () => scheitere(new Error('offline')) });
}));
const antworteAuf = async (id: number, res = new Response(JSON.stringify(verlauf(id)))) => {
    const index = offen.findIndex(o => o.id === id);
    offen.splice(index, 1)[0].antworte(res);
    await vi.advanceTimersByTimeAsync(0);
};
const lade = async (id: number) => { const abruf = holeVerlauf(id); await antworteAuf(id); return abruf; };

beforeEach(() => { vi.useFakeTimers(); offen = []; vi.stubGlobal('fetch', fetchMock); vergissVerlaeufe(); });
afterEach(() => { vi.useRealTimers(); vi.unstubAllGlobals(); });

describe('Verlaufs-Vorrat: holen', () => {
    it('teilt sich gleichzeitige Abrufe derselben Mail, auch zwischen Vorladen und Klick', async () => {
        ladeVerlaufVor(7);
        const abruf = holeVerlauf(7);
        expect(fetchMock).toHaveBeenCalledTimes(1);
        expect(fetchMock).toHaveBeenCalledWith('/api/emails/7/thread');
        await antworteAuf(7);
        expect(await abruf).toEqual(verlauf(7));
    });

    it('liefert einen frischen Verlauf ohne Abruf, einen älteren holt er neu und zeigt ihn solange weiter', async () => {
        await lade(7);
        expect(await holeVerlauf(7)).toBe(gemerkterVerlauf(7));
        expect(fetchMock).toHaveBeenCalledTimes(1);
        vi.advanceTimersByTime(FRISCH_MS + 1);
        void holeVerlauf(7);
        expect(fetchMock).toHaveBeenCalledTimes(2);
        expect(gemerkterVerlauf(7)).toEqual(verlauf(7));
    });

    it('merkt sich nie Fehler; eine Ablehnung wirft auch den gemerkten Verlauf weg', async () => {
        const offline = holeVerlauf(7);
        offen.pop()!.scheitere();
        expect(await offline).toBeUndefined();
        expect(gemerkterVerlauf(7)).toBeNull();

        await lade(7);
        vi.advanceTimersByTime(FRISCH_MS + 1);
        const abgelehnt = holeVerlauf(7);
        await antworteAuf(7, new Response('', { status: 404 }));
        expect(await abgelehnt).toBeNull();
        expect(gemerkterVerlauf(7)).toBeNull();
    });

    it('eine Störung beim Server wirft den gemerkten Verlauf nicht weg', async () => {
        await lade(7);
        vi.advanceTimersByTime(FRISCH_MS + 1);
        const gestoert = holeVerlauf(7);
        await antworteAuf(7, new Response('', { status: 500 }));
        expect(await gestoert).toBeUndefined();
        expect(gemerkterVerlauf(7)).toEqual(verlauf(7));
    });

    it('hält höchstens 20 Verläufe, der älteste fliegt raus', async () => {
        for (let id = 1; id <= HOECHSTENS_GEMERKT + 1; id++) await lade(id);
        expect(gemerkterVerlauf(1)).toBeNull();
        expect(gemerkterVerlauf(2)).not.toBeNull();
        expect(gemerkterVerlauf(HOECHSTENS_GEMERKT + 1)).not.toBeNull();
    });

    it('holt auf Wunsch immer frisch und vergisst dabei auch andere Mails desselben Verlaufs', async () => {
        await lade(7);
        await lade(8);
        const neu = holeVerlaufNeu(7);
        expect(fetchMock).toHaveBeenCalledTimes(3);
        expect(gemerkterVerlauf(8)).toBeNull();
        await antworteAuf(7);
        expect(await neu).toEqual(verlauf(7));
        expect(gemerkterVerlauf(7)).not.toBeNull();
    });
});

describe('Verlaufs-Vorrat: vorladen', () => {
    it('lädt einen frischen Verlauf nicht noch einmal vor', async () => {
        await lade(7);
        ladeVerlaufVor(7);
        expect(fetchMock).toHaveBeenCalledTimes(1);
    });

    it('lädt höchstens zwei gleichzeitig vor; danach kommt nur die zuletzt angefragte Mail dran', async () => {
        [1, 2, 3, 4].forEach(id => ladeVerlaufVor(id));
        expect(offen.map(o => o.id)).toEqual([1, 2]);
        expect(offen).toHaveLength(HOECHSTENS_VORLADEN);
        await antworteAuf(1);
        expect(offen.map(o => o.id)).toEqual([2, 4]);
        await antworteAuf(2);
        expect(offen.map(o => o.id)).toEqual([4]);
    });

    it('lädt eine wartende Mail nicht mehr vor, wenn der Zeiger weg ist', async () => {
        ladeVerlaufVor(1);
        ladeVerlaufVor(2);
        const absagen = ladeVerlaufVor(3);
        absagen();
        await antworteAuf(1);
        expect(offen.map(o => o.id)).toEqual([2]);
    });

    it('ein Klick wartet nie auf das Vorladen', () => {
        [1, 2].forEach(id => ladeVerlaufVor(id));
        void holeVerlauf(3);
        expect(offen.map(o => o.id)).toEqual([1, 2, 3]);
    });
});

describe('Verlaufs-Vorrat: vergessen', () => {
    it('ist nach dem Vergessen leer, und eine noch laufende Antwort landet nicht mehr darin', async () => {
        await lade(7);
        void holeVerlauf(8);
        vergissVerlaeufe();
        await antworteAuf(8);
        expect(gemerkterVerlauf(7)).toBeNull();
        expect(gemerkterVerlauf(8)).toBeNull();
    });

    it('ist leer, sobald der Server die Sitzung ablehnt', async () => {
        await lade(7);
        window.dispatchEvent(new CustomEvent('auth:session-expired'));
        expect(gemerkterVerlauf(7)).toBeNull();
    });

    it.each([
        ['/api/emails/7/reply', 'POST'], ['/api/emails/send', 'POST'], ['/api/emails/drafts', 'POST'],
        ['/api/emails/drafts/3', 'PUT'], ['/api/emails/drafts/3', 'delete'], ['/api/emails/7/assign/projekt/2', 'POST'],
        ['/api/emails/7/unassign', 'POST'], ['/api/emails/papierkorb', 'POST'], ['/api/lieferanten/5/emails', 'POST'],
        ['/api/anfragen/3/zugang', 'POST'],
    ])('vergisst nach %s (%s)', async (pfad, methode) => {
        await lade(7);
        vergissNachAenderung(pfad, methode);
        expect(gemerkterVerlauf(7)).toBeNull();
    });

    it.each([
        ['/api/emails/7', 'GET'], ['/api/emails/7/mark-read', 'POST'], ['/api/emails/mark-all-read', 'POST'],
        ['/api/emails/7/toggle-star', 'POST'], ['/api/projekte/2', 'PUT'], ['/api/lieferanten/5', 'PUT'], ['/api/lieferanten/5/emails', 'GET'], ['/api/emailsuche', 'POST'],
        ['/api/anfragen/3/zugang', 'GET'], ['/api/anfragen/3/zugang/entziehen', 'POST'],
    ])('behält alles nach %s (%s)', async (pfad, methode) => {
        await lade(7);
        vergissNachAenderung(pfad, methode);
        expect(gemerkterVerlauf(7)).not.toBeNull();
    });
});
