import type { AnalyzeResponse, GelesenerEintrag } from './dokumentFormular';

/** Dummy-Lesung für die Tests rund ums Hochladen (nur erfundene Werte). */
export function gelesen(teil: Partial<AnalyzeResponse> = {}): AnalyzeResponse {
    return {
        dokumentTyp: 'RECHNUNG', dokumentNummer: 'RE-4711', dokumentDatum: '2026-11-01', betragNetto: 100, betragBrutto: 119, mwstSatz: 0.19,
        liefertermin: null, zahlungsziel: null, bestellnummer: null, referenzNummer: null, skontoTage: null, skontoProzent: null, nettoTage: null,
        bereitsGezahlt: null, zahlungsart: null, aiConfidence: 0.95, analyseQuelle: 'KI', bankkonto: null, ...teil,
    };
}

/** Antwort des Servers, wenn auf der Datei nichts zu erkennen war. */
export const NICHTS_GELESEN = gelesen({ dokumentNummer: null, dokumentDatum: null, betragNetto: null, betragBrutto: null, mwstSatz: null, aiConfidence: 0, analyseQuelle: 'KEINE' });

export const eintrag = (teil: Partial<AnalyzeResponse> = {}, splitPdfBase64: string | null = null, pageRange = 'alle'): GelesenerEintrag =>
    ({ pageRange, splitPdfBase64, analyzeResponse: gelesen(teil) });

/** jsdom kennt `Blob.text()` nicht. */
export const liesBlob = (blob: Blob) => new Promise<string>((resolve) => {
    const leser = new FileReader();
    leser.onload = () => resolve(String(leser.result));
    leser.readAsText(blob);
});
