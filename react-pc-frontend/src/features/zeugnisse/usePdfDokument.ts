import { useEffect, useState } from 'react';
import type { PDFDocumentProxy } from 'pdfjs-dist';
import { ladePdfjs, oeffnePdf } from '../../lib/pdfjs';

interface Stand {
    url: string;
    dokument: PDFDocumentProxy | null;
    fehler: boolean;
}

/** Öffnet eine PDF des eigenen Servers mit PDF.js, um einzelne Seiten zu zeichnen. */
export function usePdfDokument(url: string): { dokument: PDFDocumentProxy | null; fehler: boolean } {
    const [stand, setStand] = useState<Stand>({ url, dokument: null, fehler: false });
    useEffect(() => {
        let abgeloest = false;
        let aufraeumen = () => { };
        Promise.all([ladePdfjs(), fetch(url)])
            .then(async ([lib, res]) => {
                if (!lib || !res.ok) throw new Error('PDF nicht verfügbar');
                const daten = await res.arrayBuffer();
                if (abgeloest) return;
                const auftrag = oeffnePdf(lib, daten);
                aufraeumen = () => void auftrag.destroy();
                const dokument = await auftrag.promise;
                if (!abgeloest) setStand({ url, dokument, fehler: false });
            })
            .catch(() => { if (!abgeloest) setStand({ url, dokument: null, fehler: true }); });
        return () => { abgeloest = true; aufraeumen(); };
    }, [url]);
    return stand.url === url ? stand : { dokument: null, fehler: false };
}
