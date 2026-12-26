/**
 * Formular „Dokument bearbeiten“ einer Lieferantenrechnung: jede Angabe genau einmal.
 * Netto/Brutto/MwSt kommen aus einem Betrag und dem Satz, Zahlungsziel und
 * Skonto-Datum aus Tagen ab Rechnungsdatum, der gezahlte Betrag aus Brutto und Skonto.
 * Reine Funktionen ohne React.
 */
import type { LieferantDokument, LieferantDokumentTyp } from '../../../types';
import { formatDecimalInput, validateDecimalInput } from '../../../lib/numberInput';
import { betraegeAusEingabe, erkenneMwst, type BetragArt, type MwstAuswahl } from './betragRechnung';
import { rundeAufCent } from '../../../lib/dezimalZahl';
import { plusTage } from '../../../lib/datum';
import { gezahlterBetrag, skontoBetrag, tageZwischen } from './zahlungRechnung';

export interface DokumentFormular {
    typ: LieferantDokumentTyp;
    dokumentNummer: string;
    dokumentDatum: string;
    liefertermin: string;
    bestellnummer: string;
    referenzNummer: string;
    mwst: MwstAuswahl;
    /** Bei festem Satz: Welcher Betrag wird eingegeben? */
    betragArt: BetragArt;
    /** Bei festem Satz der eine eingegebene Betrag. */
    betrag: string;
    /** Nur bei „gemischt“. */
    netto: string;
    brutto: string;
    zahlbarTage: string;
    skontoProzent: string;
    skontoTage: string;
    bezahlt: boolean;
    bezahltAm: string;
    zahlungsart: string;
    mitSkonto: boolean;
    gezahltAbweichend: boolean;
    gezahltBetrag: string;
    /** Stand beim Öffnen: Was der Nutzer nicht anfasst, geht unverändert zurück. */
    ausgang: Ausgang;
}

/** Felder, an denen „angefasst“ gemessen wird. */
type AusgangFeld = 'mwst' | 'betragArt' | 'betrag' | 'netto' | 'brutto' | 'zahlbarTage' | 'dokumentDatum' | 'skontoProzent' | 'skontoTage';

interface Ausgang {
    werte: Pick<DokumentFormular, AusgangFeld>;
    netto: number | null;
    brutto: number | null;
    zahlungsziel: string | null;
    nettoTage: number | null;
}

export type FormularFeld = Exclude<keyof DokumentFormular, 'ausgang'>;

/** Hat der Nutzer eines dieser Felder seit dem Öffnen geändert? */
export function angefasst(f: DokumentFormular, ...felder: AusgangFeld[]): boolean {
    return felder.some(feld => f[feld] !== f.ausgang.werte[feld]);
}

/** Welche Abschnitte der Dialog zeigt – nur deren Felder werden geprüft und gesendet. */
export interface FormularSicht {
    betraege: boolean;
    zahlung: boolean;
}

export interface Berechnet {
    netto: number | null;
    brutto: number | null;
    mwst: number | null;
    zahlungsziel: string | null;
    skonto: { betrag: number; bis: string | null } | null;
    gezahlt: number | null;
}

export const alsEntwurf = (wert: number | null | undefined) => (wert == null ? '' : formatDecimalInput(wert));

/** Getippter Wert als Zahl, `null` bei leer oder (noch) unvollständig. */
export function zahl(entwurf: string): number | null {
    const ergebnis = validateDecimalInput(entwurf, { label: 'Wert' });
    return ergebnis.valid ? ergebnis.value : null;
}

export function formularAusDokument(dokument: LieferantDokument): DokumentFormular {
    const gd = dokument.geschaeftsdaten;
    const netto = gd?.betragNetto ?? null;
    const brutto = gd?.betragBrutto ?? null;
    const mwst = erkenneMwst(netto, brutto, gd?.mwstSatz);
    const betragArt: BetragArt = brutto == null && netto != null ? 'netto' : 'brutto';
    const dokumentDatum = gd?.dokumentDatum ?? '';
    const abgeleiteteTage = dokumentDatum && gd?.zahlungsziel ? tageZwischen(dokumentDatum, gd.zahlungsziel) : null;
    // Abgeleitete Tage nur, wenn sie ins Feld passen (0–365); sonst bleibt das gespeicherte Datum stehen.
    const zahlbarTage = gd?.nettoTage ?? (abgeleiteteTage != null && abgeleiteteTage >= 0 && abgeleiteteTage <= 365 ? abgeleiteteTage : null);
    const mitSkonto = gd?.mitSkonto ?? false;
    const erwartet = gezahlterBetrag(brutto, gd?.skontoProzent ?? null, mitSkonto);
    const gezahlt = gd?.tatsaechlichGezahlt ?? null;
    const gezahltAbweichend = gezahlt != null && erwartet != null && Math.abs(gezahlt - erwartet) > 0.005;
    const formular: Omit<DokumentFormular, 'ausgang'> = {
        typ: dokument.typ ?? 'RECHNUNG',
        dokumentNummer: gd?.dokumentNummer ?? '',
        dokumentDatum,
        liefertermin: gd?.liefertermin ?? '',
        bestellnummer: gd?.bestellnummer ?? '',
        referenzNummer: gd?.referenzNummer ?? '',
        mwst,
        betragArt,
        betrag: mwst === 'gemischt' ? '' : alsEntwurf(betragArt === 'brutto' ? brutto : netto),
        netto: mwst === 'gemischt' ? alsEntwurf(netto) : '',
        brutto: mwst === 'gemischt' ? alsEntwurf(brutto) : '',
        zahlbarTage: alsEntwurf(zahlbarTage),
        skontoProzent: alsEntwurf(gd?.skontoProzent),
        skontoTage: alsEntwurf(gd?.skontoTage),
        bezahlt: gd?.bezahlt ?? false,
        bezahltAm: gd?.bezahltAm ?? '',
        zahlungsart: gd?.zahlungsart ?? '',
        mitSkonto,
        gezahltAbweichend,
        gezahltBetrag: gezahltAbweichend ? alsEntwurf(gezahlt) : '',
    };
    const { mwst: m, betragArt: a, betrag: b, netto: n, brutto: br, zahlbarTage: t, skontoProzent: sp, skontoTage: st } = formular;
    return {
        ...formular,
        ausgang: {
            werte: { mwst: m, betragArt: a, betrag: b, netto: n, brutto: br, zahlbarTage: t, dokumentDatum, skontoProzent: sp, skontoTage: st },
            netto,
            brutto,
            zahlungsziel: gd?.zahlungsziel ?? null,
            nettoTage: gd?.nettoTage ?? null,
        },
    };
}

function betraege(f: DokumentFormular): { netto: number | null; brutto: number | null; mwst: number | null } {
    // Unberührt: gespeicherte Beträge 1:1 (eine Rechnung mit 100,00 / 119,01 bleibt so).
    if (!angefasst(f, 'mwst', 'betragArt', 'betrag', 'netto', 'brutto')) {
        const { netto, brutto } = f.ausgang;
        return { netto, brutto, mwst: netto != null && brutto != null ? rundeAufCent(brutto - netto) : null };
    }
    if (f.mwst === 'gemischt') {
        const netto = zahl(f.netto);
        const brutto = zahl(f.brutto);
        return { netto, brutto, mwst: netto != null && brutto != null ? rundeAufCent(brutto - netto) : null };
    }
    const betrag = zahl(f.betrag);
    if (betrag == null) return { netto: null, brutto: null, mwst: null };
    return betraegeAusEingabe(Number(f.mwst), f.betragArt, betrag);
}

/** Wechsel des MwSt-Satzes; die Rechnung bleibt dieselbe. */
export function wechsleMwst(f: DokumentFormular, neu: MwstAuswahl): DokumentFormular {
    if (neu === f.mwst) return f;
    if (neu === 'gemischt') {
        const b = betraege(f);
        return { ...f, mwst: neu, netto: alsEntwurf(b.netto), brutto: alsEntwurf(b.brutto) };
    }
    if (f.mwst === 'gemischt') {
        const brutto = zahl(f.brutto);
        const netto = zahl(f.netto);
        if (brutto == null && netto != null) return { ...f, mwst: neu, betragArt: 'netto', betrag: f.netto };
        return { ...f, mwst: neu, betragArt: 'brutto', betrag: f.brutto };
    }
    return { ...f, mwst: neu };
}

/** Umschalten „Netto | Brutto eingeben“; der Betrag wird umgerechnet. */
export function wechsleBetragArt(f: DokumentFormular, neu: BetragArt): DokumentFormular {
    if (neu === f.betragArt) return f;
    const b = betraege(f);
    const wert = neu === 'netto' ? b.netto : b.brutto;
    return { ...f, betragArt: neu, betrag: wert == null ? f.betrag : alsEntwurf(wert) };
}

/** Haken „Bereits bezahlt“; ein leeres „Bezahlt am“ wird mit heute vorbelegt. */
export function setzeBezahlt(f: DokumentFormular, bezahlt: boolean, heute: string): DokumentFormular {
    return { ...f, bezahlt, bezahltAm: bezahlt && !f.bezahltAm ? heute : f.bezahltAm };
}

export const ganzeTage = (entwurf: string) => {
    const wert = zahl(entwurf);
    return wert != null && Number.isInteger(wert) ? wert : null;
};

/** Anzeigewerte aus dem aktuellen Stand; halbfertige Eingaben ergeben `null`. */
export function berechne(f: DokumentFormular): Berechnet {
    const b = betraege(f);
    const tage = ganzeTage(f.zahlbarTage);
    const prozent = zahl(f.skontoProzent);
    const skontoTage = ganzeTage(f.skontoTage);
    const skonto = prozent != null && b.brutto != null
        ? { betrag: skontoBetrag(b.brutto, prozent), bis: skontoTage != null && f.dokumentDatum ? plusTage(f.dokumentDatum, skontoTage) : null }
        : null;
    const gezahlt = f.gezahltAbweichend
        ? zahl(f.gezahltBetrag)
        : gezahlterBetrag(b.brutto, prozent, f.mitSkonto && prozent != null);
    return { ...b, zahlungsziel: zahlungsziel(f, tage), skonto, gezahlt };
}

/**
 * Zahlungsziel: unberührt bleibt das gespeicherte Datum (auch ohne Rechnungsdatum,
 * vor dem Rechnungsdatum oder unpassend zu den Tagen). Erst wenn Tage oder Rechnungsdatum
 * geändert werden, rechnet das Programm neu; geleerte Tage heißen „kein Zahlungsziel“.
 * Lässt es sich nicht rechnen (Tage ohne Rechnungsdatum), bleibt das gespeicherte Datum.
 */
function zahlungsziel(f: DokumentFormular, tage: number | null): string | null {
    if (!angefasst(f, 'zahlbarTage', 'dokumentDatum')) return f.ausgang.zahlungsziel;
    // Leer: nur löschen, wenn das Tagesfeld selbst geleert wurde, nicht beim Nachtragen des Rechnungsdatums.
    if (!f.zahlbarTage.trim()) return angefasst(f, 'zahlbarTage') ? null : f.ausgang.zahlungsziel;
    if (tage != null && f.dokumentDatum) return plusTage(f.dokumentDatum, tage);
    return f.ausgang.zahlungsziel;
}

/** Gespeichert ist nur eine Hälfte des Skontos (Altdaten): sofort sichtbar machen, Speichern nicht blockieren. */
export function skontoHinweis(f: DokumentFormular): string | null {
    const prozent = f.skontoProzent.trim() !== '';
    const tage = f.skontoTage.trim() !== '';
    if (prozent && !tage) return 'Skonto-Tage fehlen. Bitte ergänzen oder das Skonto leeren.';
    if (!prozent && tage) return 'Skonto-Prozent fehlt. Bitte ergänzen oder das Skonto leeren.';
    return null;
}
