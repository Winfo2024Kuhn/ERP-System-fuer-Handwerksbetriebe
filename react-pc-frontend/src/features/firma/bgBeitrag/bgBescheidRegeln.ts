/**
 * Reine Regeln für „BG-Bescheid eintragen/korrigieren“: Vorbelegung, Satz aus den Eingaben,
 * Prüfung wie der Server und Übernahme des KI-Vorschlags. Ohne React, einzeln getestet.
 */
import { formatBetrag, parseDecimal } from '../../../lib/dezimalZahl';
import type { BgBescheid, BgFeld, BgJahr, BgVorschlag, BgWerte } from './bgBeitragTypen';

// Grenzen und Meldungen wie der Server (BgBescheidEingaben.java); ändert sich dort etwas, hier mitziehen.
const ERSTES_JAHR = 2000;
const MAX_BEITRAG = 9_999_999.99;
const MAX_LOHNSUMME = 999_999_999.99;

export const BEITRAG_FEHLT = 'Bitte den Beitrag laut Bescheid eintragen (größer als 0 €).';
export const LOHNSUMME_FEHLT = 'Bitte die Lohnsumme laut Bescheid eintragen (größer als 0 €).';
export const PDF_FEHLT = 'Bitte den Bescheid als PDF anhängen.';

const betragText = (wert: number) => formatBetrag(wert);

/** Satz in Prozent aus den Eingaben, z. B. 3.786 € / 176.900 € → 2,14; `null`, solange etwas fehlt. */
export function satzAusEingaben(beitrag: string, lohnsumme: string): number | null {
    const b = parseDecimal(beitrag);
    const l = parseDecimal(lohnsumme);
    if (b === null || l === null || b <= 0 || l <= 0) return null;
    return (b / l) * 100;
}

/** Lohnsumme laut Lohnabrechnungen als Vorbelegung, leer ohne Löhne oder solange das Jahr nicht geladen ist. */
export function lohnsummeVorbelegung(zeile: BgJahr | null): string {
    const summe = zeile?.lohnsummeErp ?? 0;
    return summe > 0 ? betragText(summe) : '';
}

/** Startwerte: beim Korrigieren der gespeicherte Stand, sonst das Jahr der Zeile bzw. das Vorjahr. Die Lohnsumme folgt mit dem geladenen Jahr. */
export function startWerte(bescheid: BgBescheid | null, vorgabeJahr: number | null, heute: Date): BgWerte {
    if (bescheid) return { jahr: String(bescheid.jahr), beitrag: betragText(bescheid.beitrag), lohnsumme: betragText(bescheid.lohnsumme) };
    return { jahr: String(vorgabeJahr ?? heute.getFullYear() - 1), beitrag: '', lohnsumme: '' };
}

/** Das Jahr als Zahl, wenn der Server es annimmt (2000 bis nächstes Jahr); sonst `null`. */
export function jahrZulaessig(entwurf: string, heute: Date): number | null {
    const jahr = Number(entwurf.trim());
    if (!entwurf.trim() || !Number.isInteger(jahr) || jahr < ERSTES_JAHR || jahr > heute.getFullYear() + 1) return null;
    return jahr;
}

/** Wählbare Jahre wie beim Server: nächstes Jahr bis 2000, neueste zuerst. */
export function jahrOptionen(heute: Date): { value: string; label: string }[] {
    const letztes = heute.getFullYear() + 1;
    return Array.from({ length: letztes - ERSTES_JAHR + 1 }, (_, i) => String(letztes - i)).map(j => ({ value: j, label: j }));
}

type Betrag = { ok: true; wert: number } | { ok: false; meldung: string };

function pruefeBetrag(entwurf: string, max: number, fehlt: string, name: string): Betrag {
    const wert = parseDecimal(entwurf);
    if (wert === null || wert <= 0 || wert > max) return { ok: false, meldung: fehlt };
    if (!Number.isInteger(Number((wert * 100).toFixed(6)))) {
        return { ok: false, meldung: `Bitte ${name} mit höchstens zwei Nachkommastellen eingeben.` };
    }
    return { ok: true, wert };
}

export type BgFehler = Partial<Record<BgFeld | 'datei', string>>;
export type BgPruefung =
    | { ok: true; werte: { jahr: number; beitrag: number; lohnsumme: number } }
    | { ok: false; fehler: BgFehler };

/** Prüft alles vor dem Speichern, mit denselben Grenzen und Meldungen wie der Server. */
export function pruefeBescheid(werte: BgWerte, datei: File | null, pdfPflicht: boolean, heute: Date): BgPruefung {
    const fehler: BgFehler = {};
    const letztes = heute.getFullYear() + 1;
    const jahr = Number(werte.jahr);
    if (!Number.isInteger(jahr) || jahr < ERSTES_JAHR || jahr > letztes) fehler.jahr = `Bitte ein Jahr zwischen ${ERSTES_JAHR} und ${letztes} angeben.`;
    const beitrag = pruefeBetrag(werte.beitrag, MAX_BEITRAG, BEITRAG_FEHLT, 'den Beitrag');
    if (!beitrag.ok) fehler.beitrag = beitrag.meldung;
    const lohnsumme = pruefeBetrag(werte.lohnsumme, MAX_LOHNSUMME, LOHNSUMME_FEHLT, 'die Lohnsumme');
    if (!lohnsumme.ok) fehler.lohnsumme = lohnsumme.meldung;
    if (pdfPflicht && !datei) fehler.datei = PDF_FEHLT;
    if (!beitrag.ok || !lohnsumme.ok || Object.keys(fehler).length > 0) return { ok: false, fehler };
    return { ok: true, werte: { jahr, beitrag: beitrag.wert, lohnsumme: lohnsumme.wert } };
}

const FELDER: readonly BgFeld[] = ['jahr', 'beitrag', 'lohnsumme'];

/**
 * Übernimmt den KI-Vorschlag: leere und noch nicht selbst geänderte Felder werden gefüllt.
 * Selbst geänderte Felder bleiben; weicht die KI dort ab, steht das Feld in `konflikte` (der Dialog fragt nach).
 */
export function vorschlagAnwenden(werte: BgWerte, beruehrt: readonly BgFeld[], v: BgVorschlag) {
    const neu: BgWerte = { ...werte };
    const gefuellt: BgFeld[] = [];
    const konflikte: BgFeld[] = [];
    for (const feld of FELDER) {
        const roh = v[feld];
        if (roh == null) continue;
        const text = feld === 'jahr' ? String(roh) : betragText(roh);
        if (!werte[feld].trim() || !beruehrt.includes(feld)) {
            neu[feld] = text;
            gefuellt.push(feld);
        } else if (!gleich(feld, werte[feld], text)) {
            konflikte.push(feld);
        }
    }
    return { werte: neu, gefuellt, konflikte };
}

const gleich = (feld: BgFeld, a: string, b: string) => (feld === 'jahr' ? a.trim() === b : parseDecimal(a) === parseDecimal(b));

/** Hat sich beim Korrigieren etwas geändert? Ohne Änderung bleibt „Speichern“ gesperrt. */
export function bescheidGeaendert(b: BgBescheid, werte: BgWerte, datei: File | null): boolean {
    return !!datei || werte.jahr !== String(b.jahr) || parseDecimal(werte.beitrag) !== b.beitrag || parseDecimal(werte.lohnsumme) !== b.lohnsumme;
}

/** Für den Server: Punkt als Dezimalzeichen, zwei Nachkommastellen („3786.00“). */
export const betragFuerApi = (wert: number) => wert.toFixed(2);
