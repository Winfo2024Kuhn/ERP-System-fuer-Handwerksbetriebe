import { useState } from 'react';
import type { PreviewDoc } from '../../components/DocumentPreviewModal';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { ladePdf } from './api';
import type { BerichtAbschlussProps } from './berichtTypen';

/**
 * Erzeugt das PDF eines Berichts unter `url`, meldet es für „Zuletzt erstellt“ und
 * öffnet es im PDF-Betrachter (`vorschau`, Titel = Dateiname, damit „Herunterladen“
 * dort den richtigen Namen nimmt). Fehler erscheinen als Toast.
 * `url = null`: noch nicht bereit (z. B. Vorschau fehlt) – dann passiert nichts.
 */
export function usePdfErstellen({ definition, werte, onPdfErstellt, heute }: BerichtAbschlussProps, url: string | null) {
    const toast = useToast();
    const [laedt, setLaedt] = useState(false);
    const [vorschau, setVorschau] = useState<PreviewDoc | null>(null);

    const erstellen = async () => {
        if (laedt || !url) return;
        setLaedt(true);
        try {
            const pdf = await ladePdf(url, definition.ersatzDateiname(werte, heute));
            const blobUrl = onPdfErstellt(pdf, definition.titel);
            setVorschau({ url: blobUrl, title: pdf.dateiname });
        } catch (err) {
            toast.error(fehlerText(err, 'Das PDF konnte nicht erstellt werden.'));
        } finally {
            setLaedt(false);
        }
    };

    return { erstellen, laedt, vorschau, schliesseVorschau: () => setVorschau(null) };
}
