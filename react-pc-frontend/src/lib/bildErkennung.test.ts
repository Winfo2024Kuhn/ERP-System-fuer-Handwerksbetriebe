import { describe, expect, it } from 'vitest';
import { istBildBlob, istHeicBlob } from './bildErkennung';

const blob = (bytes: number[] | string) => new Blob([typeof bytes === 'string' ? bytes : new Uint8Array(bytes)]);

describe('istHeicBlob', () => {
    it.each(['heic', 'heix', 'mif1'])('erkennt iPhone-Fotos (%s)', async (marke) => {
        expect(await istHeicBlob(blob(`\0\0\0\x18ftyp${marke}`))).toBe(true);
    });

    it.each(['%PDF-1.4 test', '\0\0\0\x18ftypmp42', 'GIF89a000000', ''])('lehnt „%s“ ab', async (inhalt) => {
        expect(await istHeicBlob(blob(inhalt))).toBe(false);
    });
});

describe('istBildBlob', () => {
    it.each([
        ['JPEG', [0xff, 0xd8, 0xff, 0xe0, 0, 0, 0, 0, 0, 0, 0, 0]],
        ['PNG', [0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0, 0, 0, 0]],
        ['WebP', 'RIFF0000WEBP'],
        ['GIF', 'GIF89a000000'],
    ])('erkennt %s am Dateianfang', async (_name, inhalt) => {
        expect(await istBildBlob(blob(inhalt))).toBe(true);
    });

    it.each(['%PDF-1.4 test', '<svg xmlns="x"></svg>', '<html></html>', ''])('lehnt „%s“ ab', async (inhalt) => {
        expect(await istBildBlob(blob(inhalt))).toBe(false);
    });
});
