import { afterEach, describe, expect, it, vi } from 'vitest';
import { stelleBrowserNach } from './bildTestbrowser';
import { MAX_MUSTERBILDER, MUSTER_MAX_KANTE, MUSTER_ZIEL_BYTES, verkleinereMusterbild } from './musterBild';

const datei = (type: string, size = 5000) => new File([new Uint8Array(size)], 'vorbild.png', { type });

describe('verkleinereMusterbild', () => {
    afterEach(() => {
        vi.restoreAllMocks();
        vi.unstubAllGlobals();
    });

    it('lässt Screenshots in voller Größe und als PNG, damit die Schrift lesbar bleibt', async () => {
        const aufrufe = stelleBrowserNach({ breite: 1400, hoehe: 500 });
        expect(await verkleinereMusterbild(datei('image/png'))).toMatchObject({ name: 'vorbild.png', dataUri: expect.stringMatching(/^data:image\/png;base64,/) });
        expect(aufrufe).toEqual([{ typ: 'image/png', breite: 1400 }]);
    });

    it('alle Bilder zusammen bleiben unter der Grenze des Servers (14 MB)', () => {
        expect(MAX_MUSTERBILDER * MUSTER_ZIEL_BYTES).toBeLessThan(14 * 1024 * 1024);
    });

    it('verkleinert große Fotos auf die längste Kante', async () => {
        const aufrufe = stelleBrowserNach({ breite: 3000, hoehe: 6000 });
        await verkleinereMusterbild(datei('image/jpeg'));
        expect(aufrufe).toEqual([{ typ: 'image/jpeg', breite: MUSTER_MAX_KANTE / 2 }]);
    });

    it('nimmt JPEG, wenn das PNG zu groß würde, und erst danach weniger Pixel', async () => {
        const zuGross = MUSTER_ZIEL_BYTES + 50_000;
        const aufrufe = stelleBrowserNach({ breite: 2000, hoehe: 1000, groessen: [zuGross, zuGross, zuGross, 100_000] });
        await verkleinereMusterbild(datei('image/png'));
        expect(aufrufe.map((a) => [a.typ, a.breite])).toEqual([['image/png', 2000], ['image/jpeg', 2000], ['image/jpeg', 2000], ['image/jpeg', 1600]]);
    });

    it('meldet falschen Typ, zu große und beschädigte Dateien verständlich', async () => {
        await expect(verkleinereMusterbild(datei('image/gif'))).rejects.toThrow('„vorbild.png“ geht nicht. Nimm ein Bild im Format PNG, JPG oder WebP.');
        await expect(verkleinereMusterbild(datei('image/png', 15 * 1024 * 1024 + 1))).rejects.toThrow(/höchstens 15/);
        stelleBrowserNach({ breite: 10, hoehe: 10, ladeFehler: true });
        await expect(verkleinereMusterbild(datei('image/png'))).rejects.toThrow(/nicht gelesen werden/);
    });
});
