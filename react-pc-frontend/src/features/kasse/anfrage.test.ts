import { afterEach, describe, expect, it, vi } from 'vitest';
import { KasseFehler, kasseJson } from './anfrage';

const antworte = (body: unknown, status: number) => vi.stubGlobal('fetch', vi.fn(async () => new Response(JSON.stringify(body), { status })));
const fehler = async () => kasseJson('/x', undefined, 'Ersatz').then(() => null, (e: unknown) => e as KasseFehler);

afterEach(() => vi.unstubAllGlobals());

describe('Anfragen an die Kasse', () => {
    it('hängt den Rat des Servers an die Meldung', async () => {
        antworte({ message: 'Der Monat ist zu.', hinweis: 'Nimm ein späteres Datum.' }, 409);
        expect(await fehler()).toMatchObject({ message: 'Der Monat ist zu. Nimm ein späteres Datum.', status: 409, konflikt: null });
    });

    it('liefert die Zahlen, wenn das Bargeld nicht reicht', async () => {
        antworte({ message: 'Zu wenig.', projizierterSaldo: -5.5, mindestbestand: 10 }, 409);
        expect((await fehler())?.konflikt).toEqual({ projizierterSaldo: -5.5, mindestbestand: 10 });
    });

    it('liefert den Fehlbetrag beim Gehalt', async () => {
        antworte({ message: 'Fehlt.', fehlbetrag: 120 }, 409);
        expect((await fehler())?.fehlbetrag).toBe(120);
    });

    it('zeigt nie den englischen Statustext eines Absturzes', async () => {
        antworte({ timestamp: 'x', path: '/x', error: 'Internal Server Error' }, 500);
        expect((await fehler())?.message).toBe('Ersatz');
    });

    it('sagt, wenn der Server nicht erreichbar ist', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => { throw new TypeError('x'); }));
        expect((await fehler())?.message).toContain('Keine Verbindung zum Server');
    });
});
