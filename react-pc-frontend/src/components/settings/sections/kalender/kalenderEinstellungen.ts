/**
 * Einstellungen → Kalender: Typen, Prüfung und Texte ohne React.
 * Schnittstelle: `GET/PUT /api/kalender/einstellungen` und
 * `GET /api/kalender/anfrage-frist/vorschau?bisWerktage=n` (nur Admin).
 */

import type { ThemenGruppe } from '../../../themen/themen';

/** Arten, für die man festlegt, wer sie im Kalender sieht (feste Reihenfolge wie der Server). */
export type SichtArt = 'URLAUB' | 'KRANKHEIT' | 'FORTBILDUNG_ZEITAUSGLEICH' | 'GEBURTSTAG_MITARBEITER' | 'GEBURTSTAG_KONTAKTE';

export const SICHT_ARTEN: readonly { art: SichtArt; text: string }[] = [
    { art: 'URLAUB', text: 'Urlaub' },
    { art: 'KRANKHEIT', text: 'Krankheit' },
    { art: 'FORTBILDUNG_ZEITAUSGLEICH', text: 'Fortbildung und Zeitausgleich' },
    { art: 'GEBURTSTAG_MITARBEITER', text: 'Geburtstage der Mitarbeiter' },
    { art: 'GEBURTSTAG_KONTAKTE', text: 'Geburtstage von Kunden und Lieferanten' },
];

export interface AnfrageFrist {
    aktiv: boolean;
    vonWerktage: number;
    bisWerktage: number;
}

export interface Sichtregel {
    art: SichtArt;
    nurAbteilungen: boolean;
    abteilungIds: number[];
}

export interface KalenderEinstellungen {
    anfrageFrist: AnfrageFrist;
    sichtregeln: Sichtregel[];
}

export const MIN_WERKTAGE = 1;
export const MAX_WERKTAGE = 30;
const STANDARD_FRIST: AnfrageFrist = { aktiv: true, vonWerktage: 3, bisWerktage: 4 };

/** Ganze Zahl aus dem Feld, sonst `null`. */
function ganzeZahl(text: string): number | null {
    return /^\d+$/.test(text.trim()) ? Number(text.trim()) : null;
}

/** Prüft die Frist wie der Server. Liefert die Meldung oder `null`. */
export function pruefeFrist(von: string, bis: string): string | null {
    const a = ganzeZahl(von);
    const b = ganzeZahl(bis);
    const imBereich = (n: number | null) => n !== null && n >= MIN_WERKTAGE && n <= MAX_WERKTAGE;
    if (!imBereich(a) || !imBereich(b)) return `Die Frist muss zwischen ${MIN_WERKTAGE} und ${MAX_WERKTAGE} Werktagen liegen.`;
    if ((a as number) > (b as number)) return '‚Von‘ darf nicht größer als ‚Bis‘ sein.';
    return null;
}

/** „3–4 Werktage“, „3 Werktage“, „1 Werktag“, wie der Platzhalter `{{ANTWORTFRIST}}`. */
export function fristText(von: number, bis: number): string {
    if (von === bis) return `${bis} ${bis === 1 ? 'Werktag' : 'Werktage'}`;
    return `${von}–${bis} Werktage`;
}

/** Themen des Reiters „Kalender“ mit ihrem Stand; ohne geladene Einstellungen nur die Namen. */
export function kalenderThemen(stand: KalenderEinstellungen | null): ThemenGruppe[] {
    const eingeschraenkt = stand?.sichtregeln.filter(r => r.nurAbteilungen).length ?? 0;
    const sichtText = eingeschraenkt ? `${eingeschraenkt} von ${SICHT_ARTEN.length} Arten eingeschränkt` : 'nichts eingeschränkt';
    return [{ eintraege: [
        { id: 'anfragen', label: 'Website-Anfragen', stand: stand ? anfragenStand(stand.anfrageFrist) : undefined },
        { id: 'sichtbarkeit', label: 'Wer sieht was', stand: stand ? sichtText : undefined },
    ] }];
}

function anfragenStand({ aktiv, vonWerktage, bisWerktage }: AnfrageFrist): string {
    if (!aktiv) return 'kein Termin im Kalender';
    const einTag = vonWerktage === 1 && bisWerktage === 1;
    return `Antwort in ${fristText(vonWerktage, bisWerktage)}${einTag ? '' : 'n'}`;
}

/** „Kommt heute eine Anfrage, steht der Termin am Freitag, 18.12.“ */
export function beispielText(datum: string): string {
    const [jahr, monat, tag] = datum.split('-').map(Number);
    const wochentag = new Date(jahr, monat - 1, tag).toLocaleDateString('de-DE', { weekday: 'long' });
    return `Kommt heute eine Anfrage, steht der Termin am ${wochentag}, ${String(tag).padStart(2, '0')}.${String(monat).padStart(2, '0')}.`;
}

const istSichtArt = (art: unknown): art is SichtArt => SICHT_ARTEN.some(a => a.art === art);

/** Unvollständige Antworten werden ergänzt: alle fünf Arten, fehlende als „Alle“. */
export function bereinigeEinstellungen(daten: Partial<KalenderEinstellungen> | null | undefined): KalenderEinstellungen {
    const frist = daten?.anfrageFrist;
    const regeln = Array.isArray(daten?.sichtregeln) ? daten.sichtregeln.filter(r => r && istSichtArt(r.art)) : [];
    return {
        anfrageFrist: frist && Number.isInteger(frist.vonWerktage) && Number.isInteger(frist.bisWerktage)
            ? { aktiv: frist.aktiv !== false, vonWerktage: frist.vonWerktage, bisWerktage: frist.bisWerktage }
            : STANDARD_FRIST,
        sichtregeln: SICHT_ARTEN.map(({ art }) => {
            const regel = regeln.find(r => r.art === art);
            return {
                art,
                nurAbteilungen: !!regel?.nurAbteilungen,
                abteilungIds: regel?.nurAbteilungen && Array.isArray(regel.abteilungIds) ? [...regel.abteilungIds] : [],
            };
        }),
    };
}
