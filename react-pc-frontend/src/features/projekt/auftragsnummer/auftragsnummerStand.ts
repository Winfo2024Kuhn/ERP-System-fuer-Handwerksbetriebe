import { baueAuftragsnummerHinweis, type NaechsteAuftragsnummerResponse } from './auftragsnummerHinweis';

/** Bisheriges Format JJJJ/MM/NNNNN; nur diese Nummern lassen sich in Jahr, Monat und Zahl zerlegt bearbeiten. */
const BISHERIGES_FORMAT = /^(\d{4}\/\d{2}\/)(\d{5})$/;

/** Eingaben und Vorschlag des Feldes „Auftragsnummer“. */
export interface AuftragsnummerStand {
    /**
     * `bisher`: Jahr/Monat fest, Zahl änderbar (Format JJJJ/MM/NNNNN).
     * `ganz`: die Nummer steht als Ganzes da (eigenes Muster oder bestehende Nummer in anderem Format).
     */
    art: 'bisher' | 'ganz';
    manuell: boolean;
    prefix: string;
    zaehler: string;
    /** Weicht der Zähler davon ab, passt der Hinweis nicht mehr. */
    vorgeschlagenerZaehler: string | null;
    jahr: string;
    monat: string;
    /** Bei `ganz`: bestehende bzw. voraussichtliche Nummer. */
    ganzeNummer: string;
    /** Bei `ganz` und manueller Vergabe: was im Textfeld steht. */
    eingabe: string;
    hinweis: string | null;
}

const LEER: AuftragsnummerStand = {
    art: 'bisher', manuell: false, prefix: '', zaehler: '', vorgeschlagenerZaehler: null,
    jahr: '', monat: '', ganzeNummer: '', eingabe: '', hinweis: null,
};

/** Stand beim Öffnen: ohne bestehende Nummer leer, sonst genau diese Nummer. */
export function startStand(bestehend: string): AuftragsnummerStand {
    if (!bestehend) return LEER;
    const teile = BISHERIGES_FORMAT.exec(bestehend);
    return teile
        ? { ...LEER, prefix: teile[1], zaehler: teile[2] }
        : { ...LEER, art: 'ganz', ganzeNummer: bestehend };
}

/** Übernimmt den Vorschlag des Servers. Bei manueller Vergabe gilt nur, was der Nutzer einträgt. */
export function mitVorschlag(stand: AuftragsnummerStand, daten: NaechsteAuftragsnummerResponse, kundeName?: string): AuftragsnummerStand {
    if (stand.manuell) return stand;
    if (daten.eigenesMuster) {
        return { ...stand, art: 'ganz', ganzeNummer: daten.auftragsnummer, hinweis: daten.hinweis ?? null };
    }
    const zaehler = String(daten.zaehler).padStart(5, '0');
    return {
        ...stand, art: 'bisher', prefix: daten.prefix, zaehler, vorgeschlagenerZaehler: zaehler,
        hinweis: baueAuftragsnummerHinweis(daten, kundeName),
    };
}

/** Schaltet auf manuelle Vergabe; die Felder beginnen mit der bisher gezeigten Nummer. */
export function aufManuell(stand: AuftragsnummerStand): AuftragsnummerStand {
    if (stand.art === 'ganz') return { ...stand, manuell: true, eingabe: stand.ganzeNummer };
    const jetzt = new Date();
    const [jahr, monat] = stand.prefix
        ? stand.prefix.split('/')
        : [String(jetzt.getFullYear()), String(jetzt.getMonth() + 1).padStart(2, '0')];
    return { ...stand, manuell: true, jahr, monat };
}

/** Die ganze Nummer, wie sie gerade im Feld steht (leer, solange etwas fehlt). */
export function nummerAus(stand: AuftragsnummerStand): string {
    if (stand.art === 'ganz') return stand.manuell ? stand.eingabe.trim() : stand.ganzeNummer;
    const prefix = stand.manuell ? `${stand.jahr}/${stand.monat.padStart(2, '0')}/` : stand.prefix;
    return prefix && stand.zaehler ? `${prefix}${stand.zaehler.padStart(5, '0')}` : '';
}
