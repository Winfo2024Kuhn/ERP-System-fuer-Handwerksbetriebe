/** Anklickbarer Baustein für das Muster-Feld. */
export interface MusterBaustein {
    wert: string;
    text: string;
}

const BAUSTEIN = /\{[A-Z]{2,4}(?::[1-9])?\}/g;
/** Diese Bausteine darf es nur einmal geben: Ein zweiter Klick tauscht die Stellenzahl. */
const EINMALIG = ['NR', 'KJ'];

export function musterBausteine(jahr: number): MusterBaustein[] {
    return [
        { wert: '{JJJJ}', text: `Jahr ${jahr}` },
        { wert: '{JJ}', text: `Jahr ${String(jahr).slice(-2)}` },
        { wert: '{MM}', text: 'Monat' },
        { wert: '{KN}', text: 'Kundennummer' },
        { wert: '{KJ:3}', text: 'Kunde im Jahr' },
        { wert: '{NR}', text: 'Laufende Zahl 1' },
        { wert: '{NR:4}', text: 'Laufende Zahl 0001' },
        ...['-', '/', '.', '_'].map((zeichen) => ({ wert: zeichen, text: zeichen })),
    ];
}

const stellen = (muster: string) =>
    [...muster.matchAll(BAUSTEIN)].map((m) => ({ text: m[0], von: m.index, bis: m.index + m[0].length }));

const artVon = (baustein: string) => baustein.replace(/[{}]/g, '').split(':')[0];

/** Setzt einen Baustein an der Schreibmarke ein, nie mitten in einen anderen. */
export function fuegeBausteinEin(muster: string, baustein: string, start: number, ende: number): { muster: string; marke: number } {
    const vorhandene = stellen(muster);
    const art = artVon(baustein);
    let von = start;
    let bis = ende;
    const gleiche = EINMALIG.includes(art) ? vorhandene.find((s) => artVon(s.text) === art) : undefined;
    if (gleiche) {
        von = gleiche.von;
        bis = gleiche.bis;
    } else {
        const markiert = start !== ende;
        for (const s of vorhandene) {
            if (von > s.von && von < s.bis) von = markiert ? s.von : s.bis;
            if (bis > s.von && bis < s.bis) bis = s.bis;
        }
    }
    return { muster: muster.slice(0, von) + baustein + muster.slice(bis), marke: von + baustein.length };
}

/** Rücktaste direkt hinter einem Baustein löscht ihn ganz. Sonst null: Das Feld arbeitet normal weiter. */
export function loescheBausteinVorMarke(muster: string, marke: number): { muster: string; marke: number } | null {
    const treffer = stellen(muster).find((s) => s.bis === marke);
    return treffer ? { muster: muster.slice(0, treffer.von) + muster.slice(marke), marke: treffer.von } : null;
}
