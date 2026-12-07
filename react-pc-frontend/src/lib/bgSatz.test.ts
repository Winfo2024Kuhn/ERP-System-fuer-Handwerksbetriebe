import { describe, expect, it } from 'vitest';
import { bgSatzQuelleText, bgSatzZeile, type BgSatzInfo } from './bgSatz';

const satz = (teil: Partial<BgSatzInfo>): BgSatzInfo => ({ prozent: 2.14, quelle: 'BESCHEID', bescheidJahr: 2025, gewerkName: null, ...teil });

describe('bgSatzQuelleText', () => {
    it('nennt die Herkunft des Satzes in Worten', () => {
        expect(bgSatzQuelleText(satz({}))).toBe('aus Ihrem Bescheid für 2025');
        expect(bgSatzQuelleText(satz({ quelle: 'GEWERK', bescheidJahr: null, gewerkName: 'Metallbau' })))
            .toBe('Standard für Metallbau, noch kein Bescheid eingetragen');
        expect(bgSatzQuelleText(satz({ quelle: 'EIGENER_SATZ', bescheidJahr: null }))).toBe('von Ihnen eingetragen');
        expect(bgSatzQuelleText(satz({ quelle: 'KEINER', prozent: 0, bescheidJahr: null })))
            .toBe('noch kein Satz: bitte Gewerk wählen oder Bescheid eintragen');
    });

    it('kommt ohne Gewerkname und ohne Jahr aus', () => {
        expect(bgSatzQuelleText(satz({ quelle: 'GEWERK', gewerkName: null }))).toBe('Standard Ihres Gewerks, noch kein Bescheid eingetragen');
        expect(bgSatzQuelleText(satz({ bescheidJahr: null }))).toBe('aus Ihrem Bescheid');
    });
});

describe('bgSatzZeile', () => {
    it('setzt Satz und Herkunft zu einer Zeile zusammen', () => {
        expect(bgSatzZeile(satz({}))).toBe('BG-Satz 2,14 % aus Ihrem Bescheid für 2025');
        expect(bgSatzZeile(satz({ quelle: 'EIGENER_SATZ' }))).toBe('BG-Satz 2,14 % von Ihnen eingetragen');
    });

    it('sagt ohne Satz, was zu tun ist', () => {
        expect(bgSatzZeile(satz({ quelle: 'KEINER', prozent: 0 }))).toBe('Noch kein BG-Satz: bitte Gewerk wählen oder Bescheid eintragen');
    });
});
