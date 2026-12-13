import type { ProjektDokument } from '../../types';
import { openViaNetworkPath, shouldOpenViaNetwork } from './projektDokumentArt';

/** Download für alle Dateitypen; scheitert der Abruf, über einen direkten Link. */
export function ladeDokumentHerunter(doc: ProjektDokument) {
    // Fetch als Blob für korrekten Download
    // download=true sorgt dafür, dass der Server immer die Binärdatei liefert
    const downloadUrl = doc.url + (doc.url.includes('?') ? '&' : '?') + 'download=true';
    fetch(downloadUrl)
        .then(res => res.blob())
        .then(blob => {
            const url = window.URL.createObjectURL(blob);
            const link = document.createElement('a');
            link.href = url;
            link.download = doc.originalDateiname;
            document.body.appendChild(link);
            link.click();
            document.body.removeChild(link);
            window.URL.revokeObjectURL(url);
        })
        .catch(err => {
            console.error('Download fehlgeschlagen:', err);
            // Fallback: Direkter Link
            const link = document.createElement('a');
            link.href = doc.url;
            link.download = doc.originalDateiname;
            document.body.appendChild(link);
            link.click();
            document.body.removeChild(link);
        });
}

/** In neuem Tab öffnen; Excel, HiCAD und Tenado über den Netzwerkpfad, falls bekannt. */
export function oeffneDokumentExtern(doc: ProjektDokument) {
    if (shouldOpenViaNetwork(doc) && openViaNetworkPath(doc)) return;
    window.open(doc.url, '_blank');
}
