/** Hilfen für selbst geschriebenes Signatur-HTML: Platzhalter einsetzen und Dateien lesen. */

export interface Platzhalter {
    name: string;
    text: string;
}

/** Alle Platzhalter, die der Server kennt (API-Vertrag). */
export const PLATZHALTER_GRUPPEN: { titel: string; platzhalter: Platzhalter[] }[] = [
    {
        titel: 'Person',
        platzhalter: [
            { name: 'NAME', text: 'Name' }, { name: 'POSITION', text: 'Position' }, { name: 'ABTEILUNG', text: 'Abteilung' },
            { name: 'TELEFON', text: 'Telefon' }, { name: 'MOBIL', text: 'Handy' }, { name: 'EMAIL', text: 'E-Mail' },
        ],
    },
    {
        titel: 'Firma',
        platzhalter: [
            { name: 'FIRMA', text: 'Firma' }, { name: 'ADRESSE', text: 'Adresse' }, { name: 'WEBSITE', text: 'Website' }, { name: 'FAX', text: 'Fax' },
            { name: 'SLOGAN', text: 'Slogan' }, { name: 'ZUSATZ', text: 'Kleingedrucktes' }, { name: 'FARBE', text: 'Farbe' },
        ],
    },
    { titel: 'Bilder', platzhalter: [{ name: 'LOGO', text: 'Logo' }, { name: 'FOTO', text: 'Foto' }, { name: 'BANNER', text: 'Banner' }] },
    {
        titel: 'Links (für href)',
        platzhalter: [
            { name: 'TELEFON_LINK', text: 'Telefon anrufen' }, { name: 'MOBIL_LINK', text: 'Handy anrufen' },
            { name: 'EMAIL_LINK', text: 'E-Mail schreiben' }, { name: 'WEBSITE_LINK', text: 'Website öffnen' },
        ],
    },
];

const BILDER: Record<string, string> = {
    LOGO: '<img src="{{LOGO}}" alt="Logo" width="150">',
    FOTO: '<img src="{{FOTO}}" alt="Foto" width="100">',
    BANNER: '<img src="{{BANNER}}" alt="Banner" width="500">',
};

/** Setzt einen Platzhalter an der Schreibmarke ein; `marke` ist die neue Stelle dahinter. */
export function fuegePlatzhalterEin(html: string, start: number, ende: number, name: string): { html: string; marke: number } {
    const imAttribut = /["']$/.test(html.slice(0, start));
    const text = (!imAttribut && BILDER[name]) || `{{${name}}}`;
    return { html: html.slice(0, start) + text + html.slice(ende), marke: start + text.length };
}

/** Obergrenze des Servers für das ganze HTML samt eingebetteter Bilder. */
const MAX_ZEICHEN = 3_000_000;

/** Liest eine HTML-Datei als Text. Ältere Outlook-Dateien sind oft in Windows-1252 statt UTF-8 gespeichert. */
export async function leseHtmlDatei(datei: File): Promise<string> {
    if (!/\.html?$/i.test(datei.name)) throw new Error('Nur HTML-Dateien (.html oder .htm) sind möglich.');
    if (datei.size > MAX_ZEICHEN) throw new Error('Die Datei ist zu groß. Höchstens 3 MB sind möglich.');
    const bytes = await datei.arrayBuffer();
    let text: string;
    try {
        text = new TextDecoder('utf-8', { fatal: true }).decode(bytes);
    } catch {
        text = new TextDecoder('windows-1252').decode(bytes);
    }
    if (!text.trim()) throw new Error('Die Datei ist leer.');
    return text;
}
