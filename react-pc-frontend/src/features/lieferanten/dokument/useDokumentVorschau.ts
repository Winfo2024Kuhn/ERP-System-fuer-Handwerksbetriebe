import { useEffect, useState } from 'react';

/**
 * PDF-Vorschau im Dialog „Dokument bearbeiten“: lädt die Datei als Blob (externe
 * Adressen verbieten oft das Einbetten) und zeigt bei Fehlern einen Text statt
 * eines endlosen Spinners. Nur an der ID festgemacht: Ein neu geladenes Objekt
 * desselben Dokuments lädt die Vorschau nicht erneut.
 */
export function useDokumentVorschau(isOpen: boolean, dokumentId: number | undefined, lieferantId: number | string) {
    const [showPdf, setShowPdf] = useState(true);
    const [pdfBlobUrl, setPdfBlobUrl] = useState<string | null>(null);
    const [pdfFehler, setPdfFehler] = useState<string | null>(null);

    // Beim Öffnen bzw. bei einem anderen Dokument die Vorschau wieder einblenden.
    const geoeffnetFuer = `${isOpen}|${dokumentId}`;
    const [zuletztGeoeffnet, setZuletztGeoeffnet] = useState(geoeffnetFuer);
    if (zuletztGeoeffnet !== geoeffnetFuer) {
        setZuletztGeoeffnet(geoeffnetFuer);
        setShowPdf(true);
    }

    // Neue Vorschau (anderes Dokument, geöffnet/geschlossen, ein-/ausgeblendet): Altes sofort verwerfen.
    const vorschauFuer = `${isOpen}|${dokumentId}|${lieferantId}|${showPdf}`;
    const [vorschauGeladenFuer, setVorschauGeladenFuer] = useState(vorschauFuer);
    if (vorschauGeladenFuer !== vorschauFuer) {
        setVorschauGeladenFuer(vorschauFuer);
        setPdfBlobUrl(null);
        setPdfFehler(null);
    }

    useEffect(() => {
        if (!isOpen || dokumentId == null || !showPdf) return;
        const controller = new AbortController();
        let currentUrl: string | null = null;

        fetch(`/api/lieferanten/${lieferantId}/dokumente/${dokumentId}/download`, { signal: controller.signal })
            .then(res => {
                if (res.status === 404) throw new Error('Die Datei wurde nicht gefunden.');
                if (!res.ok) throw new Error('Vorschau konnte nicht geladen werden.');
                return res.blob();
            })
            .then(blob => {
                currentUrl = URL.createObjectURL(blob);
                setPdfBlobUrl(currentUrl);
            })
            .catch((err: unknown) => {
                // Abbruch beim Schließen/Wechseln ist kein Fehler.
                if (controller.signal.aborted) return;
                setPdfFehler(err instanceof Error && err.message === 'Die Datei wurde nicht gefunden.'
                    ? err.message
                    : 'Vorschau konnte nicht geladen werden.');
            });

        return () => {
            controller.abort();
            if (currentUrl) URL.revokeObjectURL(currentUrl);
            setPdfBlobUrl(null);
        };
    }, [dokumentId, lieferantId, isOpen, showPdf]);

    return { showPdf, setShowPdf, pdfBlobUrl, pdfFehler };
}
