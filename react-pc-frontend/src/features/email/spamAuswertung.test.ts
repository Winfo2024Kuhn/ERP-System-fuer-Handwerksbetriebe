import { afterEach, describe, expect, it, vi } from 'vitest';
import { antwort } from '../telefon/telefonTestdaten';
import { istLeer, ladeSpamAuswertung, SpamAuswertungKeinRecht } from './spamAuswertung';

afterEach(() => vi.unstubAllGlobals());

describe('ladeSpamAuswertung', () => {
    it('holt die Zahlen und macht fehlende Werte zu 0', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => antwort({ tage: 30, istSpamVonHand: 4, kiPruefungen: '7' })));
        await expect(ladeSpamAuswertung(30)).resolves.toEqual({
            tage: 30, istSpamVonHand: 4, keinSpamVonHand: 0, automatischSpam: 0, kiPruefungen: 0, vielleichtSpamOffen: 0,
        });
    });

    it('meldet fehlendes Recht (403) als eigenen Fehler', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => antwort({ message: 'Kein Zugriff.' }, 403)));
        await expect(ladeSpamAuswertung(30)).rejects.toBeInstanceOf(SpamAuswertungKeinRecht);
    });

    it('wirft sonst die Meldung des Servers oder einen Ersatztext', async () => {
        vi.stubGlobal('fetch', vi.fn(async () => antwort(undefined, 500)));
        await expect(ladeSpamAuswertung(30)).rejects.toThrow('Die Auswertung konnte nicht geladen werden.');
        vi.stubGlobal('fetch', vi.fn(async () => { throw new TypeError('offline'); }));
        await expect(ladeSpamAuswertung(30)).rejects.toThrow('Verbindung zum Server fehlgeschlagen.');
    });

    it('erkennt eine leere Auswertung', () => {
        const leer = { tage: 30, istSpamVonHand: 0, keinSpamVonHand: 0, automatischSpam: 0, kiPruefungen: 0, vielleichtSpamOffen: 0 };
        expect(istLeer(leer)).toBe(true);
        expect(istLeer({ ...leer, kiPruefungen: 1 })).toBe(false);
    });
});
