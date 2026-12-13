import type { ProjektDokument } from '../../types';

/** Dokumente je Gruppe; ohne Gruppe unter „Diverse Dokumente“. */
export type GruppierteDokumente = Record<string, ProjektDokument[]>;

export const isImageFile = (doc: ProjektDokument): boolean => {
    const filename = doc.originalDateiname?.toLowerCase() || '';
    const type = doc.dateityp?.toLowerCase() || '';
    return type.includes('image') || !!filename.match(/\.(jpg|jpeg|png|gif|webp|bmp)$/);
};

export const isPdfFile = (doc: ProjektDokument): boolean => {
    const filename = doc.originalDateiname?.toLowerCase() || '';
    return filename.endsWith('.pdf');
};

/** Excel, HiCAD (`.sza`) und Tenado (`.tcd`) öffnen im Programm über den Netzwerkpfad. */
export const shouldOpenViaNetwork = (doc: ProjektDokument): boolean => {
    const filename = doc.originalDateiname?.toLowerCase() || '';
    return (
        filename.endsWith('.xls') ||
        filename.endsWith('.xlsx') ||
        filename.endsWith('.xlsm') ||
        filename.endsWith('.sza') ||
        filename.endsWith('.tcd')
    );
};

/** Öffnet die Datei über das openfile://-Protokoll; `false`, wenn kein Netzwerkpfad bekannt ist. */
export const openViaNetworkPath = (doc: ProjektDokument): boolean => {
    if (doc.netzwerkPfad) {
        // Netzwerkpfad muss URL-encoded als Query-Parameter übergeben werden
        // Format: openfile://?path=\\SERVER\Share\path\to\file.ext
        const encodedPath = encodeURIComponent(doc.netzwerkPfad);
        window.location.href = `openfile://?path=${encodedPath}`;
        return true;
    }
    return false;
};

export function gruppiereDokumente(documents: ProjektDokument[]): GruppierteDokumente {
    return documents.reduce((acc, doc) => {
        const group = doc.dokumentGruppe || 'DIVERSE_DOKUMENTE';
        if (!acc[group]) acc[group] = [];
        acc[group].push(doc);
        return acc;
    }, {} as GruppierteDokumente);
}
