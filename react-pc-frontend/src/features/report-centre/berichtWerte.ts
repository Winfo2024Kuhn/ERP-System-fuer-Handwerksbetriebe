import { formatDatum } from '../../lib/datum';
import type { BerichtMitarbeiter } from './api';
import type { FilterFeld, FilterWerte, MitarbeiterFeld } from './berichtTypen';
import {
    berichtsEnde, jahresZeitraum, letzterTagDesVormonats, monatsname, monatsZeitraum, pruefeZeitraum, tageImZeitraum, vormonat,
    type Zeitraum,
} from './zeitraum';

/** Grundwerte: Vormonat, Zeitraum = dieser Monat, Mitarbeiter-Vorauswahl offen. */
export function grundwerte(heute: Date, schalter: Record<string, boolean>): FilterWerte {
    const { jahr, monat } = vormonat(heute);
    return { jahr, monat, zeitraumArt: 'monat', ...monatsZeitraum(jahr, monat), mitarbeiterIds: null, schalter };
}

export function mitarbeiterFeld(felder: FilterFeld[]): MitarbeiterFeld | undefined {
    return felder.find((feld): feld is MitarbeiterFeld => feld.typ === 'mitarbeiter');
}

/** Gewählte Mitarbeiter-IDs – vor der ersten Änderung die Vorauswahl des Feldes. */
export function gewaehlteIds(feld: MitarbeiterFeld | undefined, werte: FilterWerte, alle: BerichtMitarbeiter[]): number[] {
    if (werte.mitarbeiterIds !== null) return werte.mitarbeiterIds;
    return feld?.alleVorauswaehlen ? alle.map(m => m.id) : [];
}

/** Gewählte Mitarbeiter in Listenreihenfolge (IDs, die es nicht mehr gibt, fallen weg). */
export function gewaehlteMitarbeiter(ids: number[], alle: BerichtMitarbeiter[]): BerichtMitarbeiter[] {
    const gewaehlt = new Set(ids);
    return alle.filter(m => gewaehlt.has(m.id));
}

/** Der Zeitraum, den die Zeitraum-Auswahl gerade meint. */
export function zeitraumAus(werte: FilterWerte): Zeitraum {
    if (werte.zeitraumArt === 'monat') return monatsZeitraum(werte.jahr, werte.monat);
    if (werte.zeitraumArt === 'jahr') return jahresZeitraum(werte.jahr);
    return { von: werte.von, bis: werte.bis };
}

export const MELDUNG_JAHR_OFFEN = 'In diesem Jahr ist noch kein Monat vorbei. Bitte ein früheres Jahr wählen.';
export const MELDUNG_MONAT_OFFEN = 'Dieser Monat ist noch nicht vorbei. Bitte einen vergangenen Monat wählen.';

/**
 * Der Zeitraum, der an den Server geht: Beim ganzen Jahr nur vergangene Monate
 * (Ende höchstens der letzte Tag des Vormonats). Monat und freier Zeitraum wie gewählt;
 * den freien Zeitraum kappt der Server auf gestern.
 */
export function gesendeterZeitraum(werte: FilterWerte, heute: string): Zeitraum {
    const gewaehlt = zeitraumAus(werte);
    if (werte.zeitraumArt !== 'jahr') return gewaehlt;
    const ende = letzterTagDesVormonats(heute);
    return { von: gewaehlt.von, bis: ende < gewaehlt.bis ? ende : gewaehlt.bis };
}

/**
 * Tatsächliches Ende, wenn es vor dem gewählten liegt: beim ganzen Jahr das Ende des
 * Vormonats, beim freien Zeitraum gestern. Sonst `null`.
 */
function gekapptesEnde(werte: FilterWerte, heute: string): string | null {
    if (werte.zeitraumArt === 'monat') return null;
    const { von, bis } = gesendeterZeitraum(werte, heute);
    const tage = tageImZeitraum(von, bis);
    if (tage === null || tage < 1 || von >= heute) return null;
    const ende = berichtsEnde(bis, heute);
    return ende === zeitraumAus(werte).bis ? null : ende;
}

/** Ruhiger Hinweis unter der Zeitraum-Auswahl, wenn der Bericht vor dem gewählten Ende aufhört. */
export function zeitraumHinweis(werte: FilterWerte, heute: string): string | null {
    const ende = gekapptesEnde(werte, heute);
    if (!ende) return null;
    return werte.zeitraumArt === 'jahr'
        ? `Der Bericht endet am ${formatDatum(ende)} (Ende des Vormonats).`
        : `Der Bericht endet am ${formatDatum(ende)}. Tage ab heute sind noch offen und kommen nicht in den Bericht.`;
}

function pruefeZeitraumFeld(werte: FilterWerte, heute: string): string | null {
    if (werte.zeitraumArt === 'monat' && monatsZeitraum(werte.jahr, werte.monat).bis >= heute) return MELDUNG_MONAT_OFFEN;
    const { von, bis } = gesendeterZeitraum(werte, heute);
    if (werte.zeitraumArt === 'jahr' && bis < von) return MELDUNG_JAHR_OFFEN;
    return pruefeZeitraum(von, bis, heute);
}

function pruefeFeld(feld: FilterFeld, werte: FilterWerte, anzahlMitarbeiter: number, gesamt: number, heute: string): string | null {
    switch (feld.typ) {
        case 'monat':
            return werte.monat >= 1 && werte.monat <= 12 ? null : 'Bitte einen Monat wählen.';
        case 'zeitraum':
            return pruefeZeitraumFeld(werte, heute);
        case 'mitarbeiter':
            if (anzahlMitarbeiter < feld.min) return 'Bitte mindestens einen Mitarbeiter wählen.';
            if (anzahlMitarbeiter <= feld.max) return null;
            if (feld.alleErlaubt) {
                return anzahlMitarbeiter === gesamt ? null : `Bitte höchstens ${feld.max} Mitarbeiter auswählen oder alle.`;
            }
            return `Bitte höchstens ${feld.max} Mitarbeiter auf einmal wählen.`;
        case 'schalter':
            return null;
    }
}

/**
 * Erste Meldung für ungültige Filterwerte, sonst `null`. `gesamt` = Zahl der
 * auswählbaren Mitarbeiter, `heute` = ISO-Datum in lokaler Zeit.
 */
export function pruefeWerte(felder: FilterFeld[], werte: FilterWerte, anzahlMitarbeiter: number, gesamt: number, heute: string): string | null {
    for (const feld of felder) {
        const meldung = pruefeFeld(feld, werte, anzahlMitarbeiter, gesamt, heute);
        if (meldung) return meldung;
    }
    return null;
}

/** Name bis drei Mitarbeiter, darüber „Max Mustermann, Erika Musterfrau und 3 weitere“. */
export function mitarbeiterText(mitarbeiter: BerichtMitarbeiter[]): string {
    if (mitarbeiter.length === 0) return 'keiner';
    const namen = mitarbeiter.map(m => m.name);
    if (namen.length <= 3) return namen.join(', ');
    return `${namen.slice(0, 2).join(', ')} und ${namen.length - 2} weitere`;
}

function zeitraumText(werte: FilterWerte, heute: string): string {
    const ende = gekapptesEnde(werte, heute);
    const bisText = ende ? ` (bis ${formatDatum(ende)})` : '';
    if (werte.zeitraumArt === 'monat') return `${monatsname(werte.monat)} ${werte.jahr}`;
    if (werte.zeitraumArt === 'jahr') return `Ganzes Jahr ${werte.jahr}${bisText}`;
    return `${formatDatum(werte.von)} bis ${formatDatum(ende ?? werte.bis)}`;
}

/** Zusammenfassung der Auswahl als Zeilen „Beschriftung – Wert“ für den letzten Schritt. */
export function zusammenfassung(felder: FilterFeld[], werte: FilterWerte, mitarbeiter: BerichtMitarbeiter[], heute: string): [string, string][] {
    return felder.map((feld): [string, string] => {
        switch (feld.typ) {
            case 'monat': return ['Monat', `${monatsname(werte.monat)} ${werte.jahr}`];
            case 'zeitraum': return ['Zeitraum', zeitraumText(werte, heute)];
            case 'mitarbeiter': return [`Mitarbeiter (${mitarbeiter.length})`, mitarbeiterText(mitarbeiter)];
            case 'schalter': return [feld.beschriftung, werte.schalter[feld.schluessel] ? 'ja' : 'nein'];
        }
    });
}
