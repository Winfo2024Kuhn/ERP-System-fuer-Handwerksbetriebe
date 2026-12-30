import { afterEach, describe, expect, it, vi } from 'vitest';
import { TeilFehler, holeZurueck, legeAb } from './ablegenApi';

const ids = (n: number) => Array.from({ length: n }, (_, i) => i + 1);
/** Die Anfrage Nr. `kaputt` (ab 1) scheitert, alle anderen gelingen. */
function stubbe(kaputt: number) {
    let nr = 0;
    vi.stubGlobal('fetch', vi.fn(async () => (++nr === kaputt ? { ok: false, status: 500, json: async () => ({}) } : { ok: true, status: 200, json: async () => ({}) }) as Response));
}

describe('ablegenApi', () => {
    afterEach(() => vi.unstubAllGlobals());

    it('sagt ehrlich, dass ein Teil schon abgelegt ist, wenn erst ein späteres Paket scheitert', async () => {
        stubbe(2);
        const fehler = await legeAb(ids(600)).catch((e: unknown) => e);
        expect(fehler).toBeInstanceOf(TeilFehler);
        expect((fehler as Error).message).toBe('Ein Teil ist schon abgelegt, der Rest nicht. Leg den Rest noch einmal ab.');
        stubbe(2);
        await expect(holeZurueck(ids(600))).rejects.toThrow('Ein Teil ist schon zurückgeholt, der Rest nicht. Versuch es noch einmal.');
    });

    it('scheitert schon das erste Paket, ist nichts passiert', async () => {
        stubbe(1);
        const fehler = await legeAb(ids(600)).catch((e: unknown) => e);
        expect(fehler).not.toBeInstanceOf(TeilFehler);
        expect((fehler as Error).message).toBe('Ablegen hat nicht geklappt. Versuch es noch einmal.');
    });
});
