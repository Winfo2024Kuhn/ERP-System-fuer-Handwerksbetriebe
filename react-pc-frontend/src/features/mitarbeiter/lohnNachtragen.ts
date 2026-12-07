/**
 * Reine Regeln für „Lohnabrechnung nachtragen“ und „bearbeiten“: Vorbelegung, wählbare Monate,
 * Prüfung von Bruttolohn und PDF. Ohne React, einzeln getestet.
 */
import { formatBetrag, parseDecimal } from '../../lib/dezimalZahl';
import { MONATSNAMEN } from '../../lib/datum';

/** Sammel-PDF aller Mitarbeiter vom Steuerberater: höchstens 20 MB (gleiche Grenze wie der Server). */
export const MAX_PDF_BYTES = 20 * 1024 * 1024;
const VORJAHRE = 5;

/** Grund für den gesperrten Speichern-Knopf, solange die KI die PDF liest. */
export const KI_LIEST_NOCH = 'Die KI liest die PDF noch. Bitte kurz warten.';

export interface NachtragFelder {
    mitarbeiterId: string;
    jahr: string;
    monat: string;
    bruttolohn: string;
}

export interface MonatJahr {
    jahr: number;
    monat: number;
}

export function vormonat(heute: Date): MonatJahr {
    const monat = heute.getMonth(); // 0-basiert = Vormonat 1-basiert
    return monat === 0 ? { jahr: heute.getFullYear() - 1, monat: 12 } : { jahr: heute.getFullYear(), monat };
}

/** Alle zwölf Monate; künftige sind gesperrt, damit niemand einen Lohn im Voraus einträgt. */
export function monatOptionenNachtrag(jahr: number, heute: Date): { value: string; label: string; disabled?: boolean }[] {
    const letzter = jahr < heute.getFullYear() ? 12 : jahr > heute.getFullYear() ? 0 : heute.getMonth() + 1;
    return MONATSNAMEN.map((label, i) => (i + 1 > letzter
        ? { value: String(i + 1), label, disabled: true }
        : { value: String(i + 1), label }));
}

export function jahrOptionenNachtrag(heute: Date): { value: string; label: string }[] {
    const jahr = heute.getFullYear();
    return Array.from({ length: VORJAHRE + 1 }, (_, i) => String(jahr - i)).map(j => ({ value: j, label: j }));
}

/** Bruttolohn aus der Eingabe, z. B. „2.879,80“. */
export function pruefeBruttolohn(entwurf: string): { ok: true; wert: number } | { ok: false; meldung: string } {
    if (!entwurf.trim()) return { ok: false, meldung: 'Bitte den Bruttolohn eintragen.' };
    const wert = parseDecimal(entwurf);
    if (wert === null) return { ok: false, meldung: 'Bitte den Bruttolohn als Betrag eingeben, z. B. 2.879,80.' };
    if (wert <= 0) return { ok: false, meldung: 'Der Bruttolohn muss über 0 € liegen.' };
    if (!Number.isInteger(Number((wert * 100).toFixed(6)))) {
        return { ok: false, meldung: 'Bitte den Bruttolohn mit höchstens zwei Nachkommastellen eingeben.' };
    }
    return { ok: true, wert };
}

/** Für die Schnittstelle: Punkt als Dezimalzeichen, zwei Nachkommastellen („2879.80“). */
export const bruttolohnFuerApi = (wert: number) => wert.toFixed(2);

/** Gespeicherter Betrag als Eingabe zum Bearbeiten („2.879,80“); ohne Betrag leer. */
export const bruttolohnEntwurf = (wert: number | null) => (wert == null ? '' : formatBetrag(wert));

/** Fehlermeldung zur gewählten Datei oder `null`, wenn sie passt. */
export function pruefePdf(datei: File): string | null {
    const istPdf = datei.type === 'application/pdf' || datei.name.toLowerCase().endsWith('.pdf');
    if (!istPdf) return 'Bitte eine PDF-Datei auswählen.';
    if (datei.size > MAX_PDF_BYTES) return 'Die Datei ist zu groß (höchstens 20 MB).';
    return null;
}

/** Pflichtfelder gefüllt? Erst dann lässt sich speichern. */
export const nachtragVollstaendig = (f: NachtragFelder) =>
    !!f.mitarbeiterId && !!f.jahr && !!f.monat && !!f.bruttolohn.trim();
