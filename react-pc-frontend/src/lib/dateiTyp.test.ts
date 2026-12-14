import { describe, expect, it } from 'vitest';
import { bereinigterMimeTyp, dateitypFuer, mimeTypAusDateiname } from './dateiTyp';

describe('mimeTypAusDateiname', () => {
    it.each([
        ['Kundenzeichnung Zaun.pdf', 'application/pdf'],
        ['AUFMASS.PDF', 'application/pdf'],
        ['Foto.jpg', 'image/jpeg'],
        ['Foto.JPEG', 'image/jpeg'],
        ['Skizze.png', 'image/png'],
        ['Logo.gif', 'image/gif'],
        ['Bild.webp', 'image/webp'],
        ['iPhone.HEIC', 'image/heic'],
        ['iPhone.heif', 'image/heif'],
        ['Scan.bmp', 'image/bmp'],
        ['Scan.tiff', 'image/tiff'],
        ['Liste.xlsx', 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet'],
        ['Brief.docx', 'application/vnd.openxmlformats-officedocument.wordprocessingml.document'],
        ['Notiz.txt', 'text/plain'],
        ['Vortrag.ppt', 'application/vnd.ms-powerpoint'],
        ['Vortrag.pptx', 'application/vnd.openxmlformats-officedocument.presentationml.presentation'],
        ['Vortrag.odp', 'application/vnd.oasis.opendocument.presentation'],
        ['Brief.rtf', 'application/rtf'],
        ['Rechnung.xml', 'application/xml'],
        ['Weitergeleitet.msg', 'application/vnd.ms-outlook'],
    ])('%s → %s', (name, typ) => {
        expect(mimeTypAusDateiname(name)).toBe(typ);
    });

    it('liefert null bei unbekannter oder fehlender Endung', () => {
        expect(mimeTypAusDateiname('Zeichnung.tcd')).toBeNull();
        expect(mimeTypAusDateiname('ohne-endung')).toBeNull();
        expect(mimeTypAusDateiname('Punkt-am-Ende.')).toBeNull();
        expect(mimeTypAusDateiname('')).toBeNull();
        expect(mimeTypAusDateiname(null)).toBeNull();
        expect(mimeTypAusDateiname(undefined)).toBeNull();
    });
});

describe('bereinigterMimeTyp', () => {
    it('nimmt Parameter weg, kürzt Leerzeichen und schreibt klein', () => {
        expect(bereinigterMimeTyp('application/pdf; charset=binary')).toBe('application/pdf');
        expect(bereinigterMimeTyp('  Image/PNG ')).toBe('image/png');
    });

    it('liefert einen leeren Text für leere Werte', () => {
        expect(bereinigterMimeTyp('')).toBe('');
        expect(bereinigterMimeTyp('  ;charset=utf-8')).toBe('');
        expect(bereinigterMimeTyp(null)).toBe('');
        expect(bereinigterMimeTyp(undefined)).toBe('');
    });
});

describe('dateitypFuer', () => {
    it('bevorzugt den Typ der bekannten Endung vor geratenen Server-Typen', () => {
        expect(dateitypFuer('Kundenzeichnung Zaun.pdf', 'application/x-pdf')).toBe('application/pdf');
        expect(dateitypFuer('Kundenzeichnung Zaun.pdf', 'binary/octet-stream')).toBe('application/pdf');
        expect(dateitypFuer('Foto.jpg', 'image/pjpeg')).toBe('image/jpeg');
    });

    it('nimmt bei unbekannter Endung den ersten bereinigten Typ', () => {
        expect(dateitypFuer('Zeichnung.tcd', 'application/x-tenado; version=2', 'application/octet-stream'))
            .toBe('application/x-tenado');
    });

    it('überspringt leere und allgemeine Typen zugunsten eines genaueren', () => {
        expect(dateitypFuer('Zeichnung.tcd', '', 'application/x-tenado')).toBe('application/x-tenado');
        expect(dateitypFuer('Zeichnung.tcd', 'application/octet-stream', 'application/x-tenado')).toBe('application/x-tenado');
        expect(dateitypFuer('Zeichnung.tcd', 'binary/octet-stream', undefined, 'application/x-tenado')).toBe('application/x-tenado');
    });

    it('fällt ohne brauchbaren Typ auf application/octet-stream zurück', () => {
        expect(dateitypFuer('Zeichnung.tcd')).toBe('application/octet-stream');
        expect(dateitypFuer('Zeichnung.tcd', '', null, 'binary/octet-stream')).toBe('application/octet-stream');
    });
});
