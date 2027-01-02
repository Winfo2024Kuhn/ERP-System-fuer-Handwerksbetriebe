/** Welche Dateien ein Fenster annimmt: Endungen und Typen, dazu der Satz an der Ablagefläche. */
export interface DateiRegel {
    accept: string;
    /** „PDF, XML, JPG oder PNG“ */
    arten: string;
    maxMb?: number;
    passt: (datei: File) => boolean;
}

const TYP_JE_ENDUNG: Record<string, string> = {
    pdf: 'application/pdf', xml: 'text/xml', jpg: 'image/jpeg', jpeg: 'image/jpeg', png: 'image/png',
};
const DOKUMENT_TYPEN = ['application/pdf', 'text/xml', 'application/xml', 'image/jpeg', 'image/png'];

const endung = (name: string) => name.toLocaleLowerCase('de-DE').split('.').pop() ?? '';

/** Typ der Datei: der des Browsers, sonst nach der Endung (Windows kennt nicht jede). */
export const dateiArt = (datei: File): string => datei.type || TYP_JE_ENDUNG[endung(datei.name)] || '';

/** Dokumente eines Lieferanten: PDF, E-Rechnung als XML oder ein Foto. */
export const DOKUMENT_DATEI: DateiRegel = {
    accept: ['.pdf', '.xml', '.jpg', '.jpeg', '.png'].join(','),
    arten: 'PDF, XML, JPG oder PNG',
    passt: (datei) => endung(datei.name) in TYP_JE_ENDUNG && (datei.type === '' || DOKUMENT_TYPEN.includes(datei.type)),
};

/** Rechnung zu einer Bestellung: gleiche Arten, der Server nimmt höchstens 25 MB. */
export const RECHNUNG_DATEI: DateiRegel = { ...DOKUMENT_DATEI, maxMb: 25 };

/** Beleg der Buchhaltung: Foto oder PDF, keine XML. */
export const BELEG_DATEI: DateiRegel = {
    accept: 'image/*,application/pdf',
    arten: 'PDF oder Foto',
    passt: (datei) => { const art = dateiArt(datei); return art === 'application/pdf' || art.startsWith('image/'); },
};

/** Warum die Datei nicht geht, sonst `null`. */
export function dateiFehler(datei: File, { arten, maxMb, passt }: DateiRegel): string | null {
    if (!passt(datei)) return `Diese Datei geht hier nicht. Nimm ${arten}.`;
    if (datei.size === 0) return 'Die Datei ist leer.';
    if (maxMb && datei.size > maxMb * 1024 * 1024) return `Die Datei ist zu groß. Erlaubt sind ${maxMb} MB.`;
    return null;
}
