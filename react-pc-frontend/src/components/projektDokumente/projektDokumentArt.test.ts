/** Dateiart und Gruppierung der Projekt-Dokumente. DSGVO: nur Dummy-Daten. */
import { afterEach, describe, expect, it } from 'vitest';
import type { ProjektDokument } from '../../types';
import { gruppiereDokumente, isImageFile, isPdfFile, openViaNetworkPath, shouldOpenViaNetwork } from './projektDokumentArt';

const dok = (teil: Partial<ProjektDokument>) => ({ id: 1, originalDateiname: 'a.pdf', url: '/x', ...teil }) as ProjektDokument;

describe('projektDokumentArt', () => {
    afterEach(() => { window.location.hash = ''; });

    it('erkennt Bilder an Endung oder Dateityp und PDFs an der Endung', () => {
        expect(isImageFile(dok({ originalDateiname: 'Foto.JPG' }))).toBe(true);
        expect(isImageFile(dok({ originalDateiname: 'scan', dateityp: 'image/png' }))).toBe(true);
        expect(isImageFile(dok({ originalDateiname: 'a.pdf' }))).toBe(false);
        expect(isPdfFile(dok({ originalDateiname: 'Plan.PDF' }))).toBe(true);
        expect(isPdfFile(dok({ originalDateiname: undefined }))).toBe(false);
    });

    it('öffnet Excel, HiCAD und Tenado über den Netzwerkpfad', () => {
        for (const name of ['a.xls', 'a.xlsx', 'a.XLSM', 'a.sza', 'a.tcd']) expect(shouldOpenViaNetwork(dok({ originalDateiname: name }))).toBe(true);
        expect(shouldOpenViaNetwork(dok({ originalDateiname: 'a.pdf' }))).toBe(false);
        expect(openViaNetworkPath(dok({ netzwerkPfad: undefined }))).toBe(false);
    });

    it('gruppiert nach Dokumentgruppe, ohne Gruppe unter „Diverse Dokumente“', () => {
        const gruppen = gruppiereDokumente([
            dok({ id: 1, dokumentGruppe: 'BILDER' }), dok({ id: 2, dokumentGruppe: undefined }), dok({ id: 3, dokumentGruppe: 'BILDER' }),
        ]);
        expect(Object.keys(gruppen).sort()).toEqual(['BILDER', 'DIVERSE_DOKUMENTE']);
        expect(gruppen.BILDER.map(d => d.id)).toEqual([1, 3]);
        expect(gruppen.DIVERSE_DOKUMENTE.map(d => d.id)).toEqual([2]);
    });
});
