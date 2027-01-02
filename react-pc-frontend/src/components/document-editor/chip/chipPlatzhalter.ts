/**
 * Geschützte Platzhalter in Textbausteinen: Im Dokument-Editor stehen sie als
 * anklickbare Chips mit dem aktuellen Wert, gespeichert wird immer der
 * Platzhalter. So friert ein Wert nie als Klartext ein.
 */
import type { SkontoPlatzhalter } from '../../../lib/skontoPlatzhalter';

/** Was ein Klick auf den Chip öffnet. */
export type ChipArt = 'zahlungsziel' | 'leistungsdatum' | 'skonto';

/** Platzhalter, die im Editor als Chip erscheinen. */
export type ChipPlatzhalter = 'ZAHLUNGSZIEL' | 'ZAHLUNGSZIEL_TAGE' | 'LEISTUNGSDATUM' | SkontoPlatzhalter;

export interface ChipSorte {
    art: ChipArt;
    /** Attribut am `<span>`; sein Wert nennt die Variante. Das Aussehen steht in index.css. */
    attribut: string;
    /** Name des Tiptap-Nodes. */
    nodeName: string;
    /** Variante → Platzhalter; die erste gilt auch für unbekannte Werte (Altbestand „true“). */
    varianten: Readonly<Record<string, ChipPlatzhalter>>;
}

export const CHIP_SORTEN: readonly ChipSorte[] = [
    {
        art: 'zahlungsziel', attribut: 'data-zahlungsziel-chip', nodeName: 'zahlungszielChip',
        varianten: { datum: 'ZAHLUNGSZIEL', tage: 'ZAHLUNGSZIEL_TAGE' },
    },
    {
        art: 'leistungsdatum', attribut: 'data-leistungsdatum-chip', nodeName: 'leistungsdatumChip',
        varianten: { datum: 'LEISTUNGSDATUM' },
    },
    {
        art: 'skonto', attribut: 'data-skonto-chip', nodeName: 'skontoChip',
        varianten: {
            satz: 'SKONTO', prozent: 'SKONTO_PROZENT', tage: 'SKONTO_TAGE',
            datum: 'SKONTO_DATUM', betrag: 'SKONTO_BETRAG', zahlbetrag: 'SKONTO_ZAHLBETRAG',
        },
    },
];

/** Findet jeden geschützten Chip im DOM. */
export const CHIP_SELEKTOR = CHIP_SORTEN.map(s => `[${s.attribut}]`).join(',');

/** Zu welchem Popover gehört dieses Chip-Element? */
export function chipArtVon(element: Element): ChipArt | null {
    return CHIP_SORTEN.find(s => element.hasAttribute(s.attribut))?.art ?? null;
}

export function chipVariante(sorte: ChipSorte, wert: string | null | undefined): string {
    return wert && Object.hasOwn(sorte.varianten, wert) ? wert : Object.keys(sorte.varianten)[0];
}

/** `{{SCHLUESSEL}}`, Schreibweise egal, Leerraum in den Klammern erlaubt. */
const platzhalterMuster = (schluessel: ChipPlatzhalter) => new RegExp(`\\{\\{\\s*${schluessel}\\s*\\}\\}`, 'gi');

/**
 * Chip-Span, wie der Editor ihn ausgibt; Gruppe 1 = Variante. Der Chip hat keine
 * Kind-Elemente (siehe geschuetzterChip.ts), das erste `</span>` ist also seins.
 */
const chipMuster = (attribut: string) => new RegExp(`<span[^>]*${attribut}(?:="([^"]*)")?[^>]*>[\\s\\S]*?</span>`, 'gi');

/**
 * Platzhalter → Chips. Muss exakt das HTML erzeugen, das `editor.getHTML()` für
 * den Node liefert, sonst gleicht der TiptapEditor endlos ab.
 */
export function platzhalterZuChips(html: string, werte: Readonly<Record<ChipPlatzhalter, string>>): string {
    if (!html) return html;
    return CHIP_SORTEN.reduce((text, { attribut, varianten }) =>
        Object.entries(varianten).reduce((teil, [variante, schluessel]) =>
            teil.replace(platzhalterMuster(schluessel), () => `<span ${attribut}="${variante}">${werte[schluessel]}</span>`),
        text),
    html);
}

/** Chips → Platzhalter, für `block.content` und alles, was gespeichert wird. */
export function chipsZuPlatzhaltern(html: string): string {
    if (!html) return html;
    return CHIP_SORTEN.reduce((text, sorte) =>
        text.replace(chipMuster(sorte.attribut), (_treffer, wert?: string) =>
            `{{${sorte.varianten[chipVariante(sorte, wert)]}}}`),
    html);
}
