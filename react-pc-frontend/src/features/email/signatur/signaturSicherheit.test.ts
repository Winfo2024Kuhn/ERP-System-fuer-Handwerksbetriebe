import { describe, expect, it } from 'vitest';
import {
    bildLinkAufbereiten, dataUriBytes, istErlaubtesBildDataUri, MAX_BILD_BYTES, sichereBildUrl,
} from './signaturSicherheit';

const PIXEL_PNG = 'data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==';

describe('Data-URIs für Bilder', () => {
    it('erlaubt png/jpeg/gif/webp als base64', () => {
        expect(istErlaubtesBildDataUri(PIXEL_PNG)).toBe(true);
        for (const typ of ['jpeg', 'gif', 'webp']) {
            expect(istErlaubtesBildDataUri(`data:image/${typ};base64,AAAA`)).toBe(true);
        }
    });
    it('verbietet SVG, HTML, nicht-base64 und kaputte Daten', () => {
        expect(istErlaubtesBildDataUri('data:image/svg+xml;base64,PHN2Zz48L3N2Zz4=')).toBe(false);
        expect(istErlaubtesBildDataUri('data:text/html;base64,PGI+eDwvYj4=')).toBe(false);
        expect(istErlaubtesBildDataUri('data:image/png,rohdaten')).toBe(false);
        expect(istErlaubtesBildDataUri('data:image/png;base64,AA"onerror="x')).toBe(false);
        expect(istErlaubtesBildDataUri('data:image/png;base64,')).toBe(false);
        expect(istErlaubtesBildDataUri('data:image/png;base64')).toBe(false);
        expect(istErlaubtesBildDataUri(null)).toBe(false);
    });
    it('verbietet Bilder über 1 MB', () => {
        const zuGross = `data:image/png;base64,${'A'.repeat(Math.ceil((MAX_BILD_BYTES + 10) / 3) * 4)}`;
        expect(istErlaubtesBildDataUri(zuGross)).toBe(false);
    });
    it('berechnet die Größe aus dem Base64-Text', () => {
        expect(dataUriBytes('data:image/png;base64,AAAA')).toBe(3);
        expect(dataUriBytes('data:image/png;base64,AAA=')).toBe(2);
        expect(dataUriBytes('data:image/png;base64,AA==')).toBe(1);
        expect(dataUriBytes('ohne-komma')).toBe(0);
    });
});

describe('sichereBildUrl', () => {
    it('Links und erlaubte Data-URIs', () => {
        expect(sichereBildUrl('https://example.com/logo.png')).toBe('https://example.com/logo.png');
        expect(sichereBildUrl(PIXEL_PNG)).toBe(PIXEL_PNG);
    });
    it('verwirft alles andere, auch Links ohne Schema', () => {
        expect(sichereBildUrl('javascript:alert(1)')).toBe('');
        expect(sichereBildUrl('http://example.com/logo.png')).toBe('');
        expect(sichereBildUrl('data:image/svg+xml;base64,PHN2Zz4=')).toBe('');
        expect(sichereBildUrl('www.example.com/logo.png')).toBe('');
        expect(sichereBildUrl('/api/datei/1')).toBe('');
        expect(sichereBildUrl('')).toBe('');
    });
});

describe('bildLinkAufbereiten', () => {
    it('macht aus Dropbox-Freigabelinks direkte Bildlinks', () => {
        expect(bildLinkAufbereiten('https://www.dropbox.com/scl/fi/abc/logo.png?rlkey=xyz&dl=0'))
            .toBe('https://www.dropbox.com/scl/fi/abc/logo.png?rlkey=xyz&raw=1');
        expect(bildLinkAufbereiten('https://dropbox.com/s/abc/logo.png')).toBe('https://dropbox.com/s/abc/logo.png?raw=1');
    });
    it('lässt andere und fertige Links unverändert', () => {
        expect(bildLinkAufbereiten('https://www.dropbox.com/s/a.png?raw=1')).toBe('https://www.dropbox.com/s/a.png?raw=1');
        expect(bildLinkAufbereiten('https://example.com/dropbox.com.png')).toBe('https://example.com/dropbox.com.png');
        expect(bildLinkAufbereiten('https://evil-dropbox.com/a.png')).toBe('https://evil-dropbox.com/a.png');
        expect(bildLinkAufbereiten(' http://www.dropbox.com/a.png ')).toBe('http://www.dropbox.com/a.png');
        expect(bildLinkAufbereiten('https://[kaputt')).toBe('https://[kaputt');
    });
});
