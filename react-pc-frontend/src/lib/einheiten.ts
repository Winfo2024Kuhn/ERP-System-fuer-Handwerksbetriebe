/**
 * Einheiten für Leistungen: die eine Liste mit Vorschlägen und die Prüfung,
 * die zur Grenze des Servers passt (`LeistungDto.unit`, höchstens 20 Zeichen).
 *
 * Die Einheit einer Leistung ist freier Text („km“, „Sack“). Die Vorschläge
 * sind nur Abkürzungen für die häufigen Fälle. Ordner (Produktkategorien) und
 * Artikel zählen weiter in den festen `VERRECHNUNGSEINHEITEN` aus `types.ts`.
 */

import type { VerrechnungseinheitName } from '../types';

/** Gleiche Grenze wie im Backend. */
export const MAX_EINHEIT_LAENGE = 20;

/**
 * Kurzform jeder Ordner-Einheit, wie das Backend sie als Einheit einer Leistung
 * vorbelegt (`Verrechnungseinheit.kurzform()`); neue Leistungen starten damit.
 */
export const KURZFORM_DER_ORDNER_EINHEIT: Readonly<Record<VerrechnungseinheitName, string>> = {
    LAUFENDE_METER: 'm', QUADRATMETER: 'm²', KILOGRAMM: 'kg', STUECK: 'Stk',
};

// Je eine Regex mit einer einfachen Wiederholung (kein Rückverfolgen, kein ReDoS).
const LEERRAUM = /[\s\p{Z}]+/gu;
const STEUERZEICHEN = /[\p{Cc}\p{Cf}]+/gu;
const MEHRERE_LEERZEICHEN = / {2,}/g;

/**
 * Bereinigt eine Einheit wie das Backend (`LeistungEinheit.bereinige`): Leerraum
 * (Tab, Zeilenumbruch, geschütztes Leerzeichen …) wird ein Leerzeichen,
 * Steuerzeichen und unsichtbare Zeichen fallen weg, am Rand wird getrimmt, alte
 * Enum-Namen („LAUFENDE_METER“) werden zur Kurzform. Bleibt nichts übrig: `''`.
 */
export function bereinigeEinheit(eingabe: string | null | undefined): string {
    if (!eingabe) return '';
    const text = eingabe
        .replace(LEERRAUM, ' ')
        .replace(STEUERZEICHEN, '')
        .replace(MEHRERE_LEERZEICHEN, ' ')
        .trim();
    const alt = text.toUpperCase();
    return Object.hasOwn(KURZFORM_DER_ORDNER_EINHEIT, alt) ? KURZFORM_DER_ORDNER_EINHEIT[alt as VerrechnungseinheitName] : text;
}

/** Zeichen gezählt wie der Server (PostgreSQL), also ein Emoji = ein Zeichen. */
function zeichenAnzahl(text: string): number {
    return [...text].length;
}

/**
 * Schreibweisen, die dieselbe Einheit meinen. Schlüssel wie im Backend
 * (`EinheitenCode.unEceCode`): klein, ohne Punkte und Leerzeichen.
 */
const GLEICHE_EINHEITEN: readonly (readonly string[])[] = [
    ['lfm', 'lfdm', 'm', 'mtr', 'meter'],
    ['m²', 'm2', 'qm'],
    ['m³', 'm3', 'cbm'],
    ['stk', 'st', 'stck', 'stück', 'stueck'],
    ['std', 'h', 'stunde', 'stunden'],
    ['psch', 'pschl', 'pausch', 'pauschal'],
    ['l', 'ltr', 'liter'],
    ['tag', 'tage'],
    ['satz', 'set'],
];
const GRUPPE_ZUM_SCHLUESSEL = new Map(GLEICHE_EINHEITEN.flatMap((gruppe, index) => gruppe.map((s) => [s, index] as const)));

function einheitSchluessel(einheit: string): string {
    return bereinigeEinheit(einheit).toLocaleLowerCase('de').replaceAll('.', '').replaceAll(' ', '');
}

/**
 * Meinen zwei Einheiten dasselbe? „lfm“ = „m“ (ältere Positionen), „Std.“ = „h“,
 * „Sack“ = „sack“. Ohne Groß-/Kleinschreibung, Punkte und Leerzeichen.
 */
export function gleicheEinheit(a: string, b: string): boolean {
    const schluesselA = einheitSchluessel(a);
    const schluesselB = einheitSchluessel(b);
    if (schluesselA === schluesselB) return true;
    const gruppeA = GRUPPE_ZUM_SCHLUESSEL.get(schluesselA);
    return gruppeA !== undefined && gruppeA === GRUPPE_ZUM_SCHLUESSEL.get(schluesselB);
}

export interface EinheitVorschlag {
    /** So steht die Einheit in Leistung, Angebot und Rechnung, z. B. „m²“. */
    kurz: string;
    /** Ausgeschrieben, nur zur Erklärung in der Vorschlagsliste. */
    name?: string;
}

export const EINHEIT_VORSCHLAEGE: readonly EinheitVorschlag[] = [
    { kurz: 'm', name: 'Laufende Meter' },
    { kurz: 'm²', name: 'Quadratmeter' },
    { kurz: 'm³', name: 'Kubikmeter' },
    { kurz: 'kg', name: 'Kilogramm' },
    { kurz: 't', name: 'Tonne' },
    { kurz: 'Stk', name: 'Stück' },
    { kurz: 'Std', name: 'Stunde' },
    { kurz: 'Tag' },
    { kurz: 'km', name: 'Kilometer' },
    { kurz: 'l', name: 'Liter' },
    { kurz: 'psch', name: 'Pauschal' },
    { kurz: 'Satz' },
    { kurz: 'Paar' },
];

/** Text eines Vorschlags, z. B. „m – Laufende Meter“. */
export function einheitVorschlagText(vorschlag: EinheitVorschlag): string {
    return vorschlag.name ? `${vorschlag.kurz} – ${vorschlag.name}` : vorschlag.kurz;
}

/**
 * Passende Vorschläge zur Eingabe: zuerst die, deren Kurzform so anfängt,
 * ab zwei Zeichen auch die, deren Beschreibung den Text enthält.
 * Leere Eingabe = alle Vorschläge.
 */
export function einheitVorschlaege(eingabe: string): EinheitVorschlag[] {
    const suche = eingabe.trim().toLocaleLowerCase('de');
    if (!suche) return [...EINHEIT_VORSCHLAEGE];
    const ueberKurz = EINHEIT_VORSCHLAEGE.filter((v) => v.kurz.toLocaleLowerCase('de').startsWith(suche));
    if (suche.length < 2) return ueberKurz;
    const ueberName = EINHEIT_VORSCHLAEGE.filter(
        (v) => !ueberKurz.includes(v) && (v.name ?? '').toLocaleLowerCase('de').includes(suche),
    );
    return [...ueberKurz, ...ueberName];
}

/** Fehlermeldung zur Eingabe oder `null`, wenn sie gespeichert werden kann. */
export function einheitPruefen(eingabe: string): string | null {
    const einheit = bereinigeEinheit(eingabe);
    if (!einheit) return 'Bitte geben Sie eine Einheit an, z. B. m, Std oder km.';
    if (zeichenAnzahl(einheit) > MAX_EINHEIT_LAENGE) return `Die Einheit darf höchstens ${MAX_EINHEIT_LAENGE} Zeichen lang sein.`;
    return null;
}
