import { describe, expect, it } from 'vitest';
import { erechnungArt, erechnungInfo, istXmlDatei, kennzeichenText, sichereXmlAdresse, xmlDateiname, VORSCHAU_INFO } from './erechnungRegeln';

const XML_URL = '/api/lieferanten/7/dokumente/42/original-xml';

describe('sichereXmlAdresse', () => {
    it('lässt nur die Download-Adresse der Original-XML durch', () => {
        expect(sichereXmlAdresse(XML_URL)).toBe(XML_URL);
    });

    it('verwirft fremde und gefährliche Adressen', () => {
        for (const url of [null, undefined, '', 'https://fremd.invalid/x.xml', '//fremd.invalid/x', 'javascript:alert(1)',
            '/api/lieferanten/7/dokumente/42/download', '/api/lieferanten/7/dokumente/42/original-xml?x=1',
            '/api/lieferanten/../admin/dokumente/42/original-xml']) {
            expect(sichereXmlAdresse(url)).toBeNull();
        }
    });
});

describe('erechnungArt', () => {
    it('kennt Lesefassung und E-Rechnung mit PDF', () => {
        expect(erechnungArt({ originalXmlUrl: XML_URL, lesefassung: true })).toBe('lesefassung');
        expect(erechnungArt({ originalXmlUrl: XML_URL, lesefassung: false })).toBe('mitPdf');
        expect(erechnungArt({ originalXmlUrl: XML_URL })).toBe('mitPdf');
    });

    it('ist ohne gespeicherte XML keine E-Rechnung, auch bei alten Antworten ohne die Felder', () => {
        expect(erechnungArt({})).toBeNull();
        expect(erechnungArt({ originalXmlUrl: null, lesefassung: false })).toBeNull();
        expect(erechnungArt({ originalXmlUrl: null, lesefassung: true })).toBeNull();
        expect(erechnungArt({ originalXmlUrl: 'javascript:alert(1)', lesefassung: true })).toBeNull();
    });
});

describe('Texte', () => {
    it('nennt am Kennzeichen die Lesefassung dazu', () => {
        expect(kennzeichenText('lesefassung')).toBe('E-Rechnung · Lesefassung');
        expect(kennzeichenText('mitPdf')).toBe('E-Rechnung');
        expect(kennzeichenText('vorschau')).toBe('E-Rechnung · Lesefassung');
    });

    it('hat je Art einen eigenen Info-Text', () => {
        expect(erechnungInfo('lesefassung').titel).toBe('Lesefassung einer E-Rechnung');
        expect(erechnungInfo('mitPdf').titel).toBe('E-Rechnung mit PDF');
        expect(erechnungInfo('vorschau')).toBe(VORSCHAU_INFO);
        expect(VORSCHAU_INFO.titel).toBe('Vorschau einer E-Rechnung');
        expect(VORSCHAU_INFO.wirkung).toContain('Gespeichert wird noch nichts.');
    });
});

describe('xmlDateiname', () => {
    it('macht aus dem Namen des Belegs einen XML-Namen', () => {
        expect(xmlDateiname('RE-4711.xml')).toBe('RE-4711.xml');
        expect(xmlDateiname('RE-4711.XML')).toBe('RE-4711.XML');
        expect(xmlDateiname('Rechnung Musterlieferant.pdf')).toBe('Rechnung Musterlieferant.xml');
        expect(xmlDateiname('rechnung')).toBe('rechnung.xml');
    });

    it('entfernt Pfade und verbotene Zeichen und hat einen Ersatznamen', () => {
        expect(xmlDateiname('../../etc/pass:wd.pdf')).toBe('pass_wd.xml');
        expect(xmlDateiname('C:\\Belege\\re?1.pdf')).toBe('re_1.xml');
        expect(xmlDateiname(null)).toBe('E-Rechnung.xml');
        expect(xmlDateiname('  ')).toBe('E-Rechnung.xml');
        expect(xmlDateiname('.pdf')).toBe('E-Rechnung.xml');
    });
});

describe('istXmlDatei', () => {
    it('erkennt XML an der Endung', () => {
        expect(istXmlDatei(new File(['<a />'], 'rechnung.XML', { type: 'text/xml' }))).toBe(true);
        expect(istXmlDatei(new File(['<a />'], 'rechnung.xml'))).toBe(true);
        expect(istXmlDatei(new File(['%PDF'], 'rechnung.pdf', { type: 'application/pdf' }))).toBe(false);
        expect(istXmlDatei(new File(['%PDF'], 'rechnung.xml.pdf'))).toBe(false);
        expect(istXmlDatei(null)).toBe(false);
    });
});
