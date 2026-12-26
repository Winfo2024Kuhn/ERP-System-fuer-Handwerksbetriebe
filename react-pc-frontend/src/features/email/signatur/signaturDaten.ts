/**
 * Angaben, aus denen der Server eine E-Mail-Signatur baut (`SignaturDaten` im
 * API-Vertrag), dazu die Auswahlwerte für Aufbau und Schrift. Das HTML entsteht
 * nur im Backend, damit Vorschau und verschickte E-Mail gleich aussehen.
 */

export const SIGNATUR_DATEN_VERSION = 1;
export const STANDARD_AKZENTFARBE = '#500010';

/** Grenzen wie im Backend. */
export const MAX_TEXT = 300;
export const MAX_ZUSATZ = 2000;

export const EIGENES_HTML = 'eigenes-html';
export type AufbauId = 'klassisch-foto' | 'modern-balken' | 'kompakt' | 'banner' | 'schlicht' | typeof EIGENES_HTML;

export const SCHRIFTARTEN = ['Arial', 'Helvetica', 'Georgia', 'Verdana', 'Tahoma', 'Trebuchet MS'] as const;
export type Schriftart = typeof SCHRIFTARTEN[number];

export interface SozialeNetzwerke {
    facebook: string;
    instagram: string;
    linkedin: string;
    whatsapp: string;
}

export interface SignaturDaten {
    version: number;
    /** Aufbau der Signatur; heißt im Vertrag `vorlage`. */
    vorlage: AufbauId;
    name: string;
    position: string;
    abteilung: string;
    firma: string;
    telefon: string;
    mobil: string;
    fax: string;
    email: string;
    website: string;
    adresse: string;
    slogan: string;
    /** Kleingedrucktes, z. B. Handelsregister und Geschäftsführer. */
    zusatz: string;
    fotoUrl: string;
    logoUrl: string;
    bannerUrl: string;
    bannerLink: string;
    social: SozialeNetzwerke;
    akzentfarbe: string;
    schriftart: Schriftart;
    /** HTML mit Platzhaltern, gilt nur beim Aufbau `eigenes-html`; bleibt beim Wechsel erhalten. */
    eigenesHtml: string;
}

export interface AufbauInfo {
    id: AufbauId;
    titel: string;
    beschreibung: string;
    /** Welche Bilder dieser Aufbau zeigt; nur dafür gibt es Felder. */
    bilder: { foto: boolean; logo: boolean; banner: boolean };
}

/** Die fertigen Aufbauten; dazu kommt {@link EIGENES_HTML}. */
export const AUFBAUTEN: AufbauInfo[] = [
    { id: 'klassisch-foto', titel: 'Klassisch mit Foto', beschreibung: 'Foto und Logo links, Kontakt rechts', bilder: { foto: true, logo: true, banner: false } },
    { id: 'modern-balken', titel: 'Modern mit Farbbalken', beschreibung: 'Farbiger Balken, rundes Foto', bilder: { foto: true, logo: true, banner: false } },
    { id: 'kompakt', titel: 'Kompakt', beschreibung: 'Wenige Zeilen, wenig Platz', bilder: { foto: false, logo: true, banner: false } },
    { id: 'banner', titel: 'Mit Banner', beschreibung: 'Werbebanner unter dem Kontakt', bilder: { foto: false, logo: true, banner: true } },
    { id: 'schlicht', titel: 'Schlicht', beschreibung: 'Nur Text und Logo', bilder: { foto: false, logo: true, banner: false } },
];

export function aufbauInfo(id: AufbauId): AufbauInfo {
    return AUFBAUTEN.find((a) => a.id === id) ?? AUFBAUTEN[0];
}

export const nutztEigenesHtml = (daten: SignaturDaten): boolean => daten.vorlage === EIGENES_HTML;

/** Zeigt die Signatur dieses Bild? Bei eigenem HTML entscheidet der Platzhalter. */
export function bildGenutzt(daten: SignaturDaten, bild: keyof AufbauInfo['bilder']): boolean {
    return nutztEigenesHtml(daten) ? daten.eigenesHtml.includes(`{{${bild.toUpperCase()}}}`) : aufbauInfo(daten.vorlage).bilder[bild];
}

type Angabe = 'telefon' | 'fax' | 'email' | 'firma' | 'adresse' | 'website' | 'slogan' | 'zusatz';

/** Platzhalter ausgefüllter Angaben, die im eigenen HTML nicht vorkommen und deshalb nirgends erscheinen. */
export function fehlendePlatzhalter(daten: SignaturDaten, angaben: Angabe[]): string[] {
    if (!nutztEigenesHtml(daten)) return [];
    return angaben
        .filter((angabe) => daten[angabe].trim() && !daten.eigenesHtml.includes(`{{${angabe.toUpperCase()}`))
        .map((angabe) => `{{${angabe.toUpperCase()}}}`);
}

export function leereSignaturDaten(): SignaturDaten {
    return {
        version: SIGNATUR_DATEN_VERSION,
        vorlage: 'klassisch-foto',
        name: '', position: '', abteilung: '', firma: '',
        telefon: '', mobil: '', fax: '', email: '', website: '', adresse: '',
        slogan: '', zusatz: '',
        fotoUrl: '', logoUrl: '', bannerUrl: '', bannerLink: '',
        social: { facebook: '', instagram: '', linkedin: '', whatsapp: '' },
        akzentfarbe: STANDARD_AKZENTFARBE,
        schriftart: 'Arial',
        eigenesHtml: '',
    };
}

const istObjekt = (wert: unknown): wert is Record<string, unknown> => !!wert && typeof wert === 'object' && !Array.isArray(wert);

/** Übernimmt aus `quelle` jeden Text, den es in `grund` auch gibt; alles andere behält den Grundwert. */
function mitTexten<T extends object>(grund: T, quelle: unknown): T {
    if (!istObjekt(quelle)) return grund;
    const texte = Object.entries(grund)
        .filter(([feld, wert]) => typeof wert === 'string' && typeof quelle[feld] === 'string')
        .map(([feld]) => [feld, quelle[feld]]);
    return { ...grund, ...Object.fromEntries(texte) };
}

/** Bringt die Antwort des Servers auf den Vertrag; fehlende oder fremde Werte fallen auf den Grundwert zurück. */
export function normalisiereDaten(roh: unknown): SignaturDaten {
    const grund = leereSignaturDaten();
    const daten = mitTexten(grund, roh);
    return {
        ...daten,
        vorlage: AUFBAUTEN.some((a) => a.id === daten.vorlage) || daten.vorlage === EIGENES_HTML ? daten.vorlage : grund.vorlage,
        schriftart: SCHRIFTARTEN.includes(daten.schriftart) ? daten.schriftart : grund.schriftart,
        social: mitTexten(grund.social, istObjekt(roh) ? roh.social : null),
    };
}

export function gleicheDaten(a: SignaturDaten, b: SignaturDaten): boolean {
    const { social: socialA, ...restA } = a;
    const { social: socialB, ...restB } = b;
    const gleich = <T extends object>(x: T, y: T) => (Object.keys(x) as (keyof T)[]).every((feld) => x[feld] === y[feld]);
    return gleich(restA, restB) && gleich(socialA, socialB);
}
