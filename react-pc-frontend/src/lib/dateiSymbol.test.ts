/** Dateiart-Symbole (PDF, Excel, Tenado, HiCAD) für Anhang- und Dokumentlisten. */
import { existsSync } from 'node:fs';
import { join } from 'node:path';
import { describe, expect, it } from 'vitest';
import { dateiSymbolUrl } from './dateiSymbol';

describe('dateiSymbolUrl', () => {
    it('liefert das Symbol aus public/ je Endung, groß oder klein geschrieben', () => {
        expect(dateiSymbolUrl('Aufmass.PDF')).toBe('/pdf_icon.jpg');
        for (const name of ['a.xlsx', 'a.xls', 'a.xlsm', 'a.XLSB']) expect(dateiSymbolUrl(name)).toBe('/excel_image.jpg');
        expect(dateiSymbolUrl('Gelaender.tcd')).toBe('/tenado_logo.jpg');
        expect(dateiSymbolUrl('Treppe.sza')).toBe('/hicad_logo.png');
    });

    it('liefert null für andere Dateien und ohne Namen', () => {
        expect(dateiSymbolUrl('Foto.png')).toBeNull();
        expect(dateiSymbolUrl('Brief.docx')).toBeNull();
        expect(dateiSymbolUrl('pdf')).toBeNull();
        expect(dateiSymbolUrl('')).toBeNull();
        expect(dateiSymbolUrl(undefined)).toBeNull();
    });

    it('verweist nur auf Bilder, die es in public/ wirklich gibt', () => {
        for (const name of ['a.pdf', 'a.xlsx', 'a.tcd', 'a.sza']) {
            expect(existsSync(join(__dirname, '../../public', dateiSymbolUrl(name)!))).toBe(true);
        }
    });
});
