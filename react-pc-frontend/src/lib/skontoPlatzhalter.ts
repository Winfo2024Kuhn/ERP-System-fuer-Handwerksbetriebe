import { formatDatum } from './datum';
import { formatEur, formatProzent } from './dezimalZahl';
import { htmlToText, stripHtmlTags } from './htmlSanitizer';
import { betragMitSkonto, istSkontoDokument, istSkontoRechnung, skontoBetrag, skontoFrist, type SkontoWerte } from './skonto';

/** Platzhalter für Skonto in Textbausteinen und Briefvorlagen. */
export type SkontoPlatzhalter = 'SKONTO' | 'SKONTO_PROZENT' | 'SKONTO_TAGE' | 'SKONTO_DATUM' | 'SKONTO_BETRAG' | 'SKONTO_ZAHLBETRAG';
export type SkontoTexte = Record<SkontoPlatzhalter, string>;

interface SkontoQuelle {
    werte: SkontoWerte | null;
    dokumentTyp: string;
    datumIso: string | undefined;
    /** Zahlbetrag mit Umsatzsteuer; `null`, solange er nicht feststeht. */
    brutto: number | null;
}

/** Ohne Skonto. */
export const SKONTO_TEXTE_LEER: SkontoTexte = { SKONTO: '', SKONTO_PROZENT: '', SKONTO_TAGE: '', SKONTO_DATUM: '', SKONTO_BETRAG: '', SKONTO_ZAHLBETRAG: '' };
/** Einfache Leerzeichen wie im PDF vom Server; der Editor gleicht den Chip-Text außerdem zeichengenau ab. */
const einfach = (text: string) => text.replace(/\u00a0/g, ' ');

/** Werte der Platzhalter. Ohne Skonto leer; Datum und Beträge gibt es nur auf Rechnungen. Wortlaut wie auf dem Server. */
export function skontoTexte({ werte, dokumentTyp, datumIso, brutto }: SkontoQuelle): SkontoTexte {
    if (!werte || !istSkontoDokument(dokumentTyp)) return SKONTO_TEXTE_LEER;
    const prozent = einfach(formatProzent(werte.prozent));
    const grund = { SKONTO_PROZENT: String(werte.prozent).replace('.', ','), SKONTO_TAGE: String(werte.tage) };
    if (!istSkontoRechnung(dokumentTyp)) {
        return { ...SKONTO_TEXTE_LEER, ...grund, SKONTO: `${prozent} Skonto bei Zahlung innerhalb von ${werte.tage} ${werte.tage === 1 ? 'Tag' : 'Tagen'} nach Rechnungsdatum` };
    }
    const frist = datumIso ? skontoFrist(datumIso, werte.tage) : null;
    if (!frist || brutto === null || brutto <= 0) return SKONTO_TEXTE_LEER;
    const datum = formatDatum(frist);
    const betrag = einfach(formatEur(skontoBetrag(brutto, werte.prozent)));
    const zahlbetrag = einfach(formatEur(betragMitSkonto(brutto, werte.prozent)));
    return {
        ...grund, SKONTO_DATUM: datum, SKONTO_BETRAG: betrag, SKONTO_ZAHLBETRAG: zahlbetrag,
        SKONTO: `Bei Zahlung bis ${datum} ${prozent} Skonto (${betrag}): ${zahlbetrag}`,
    };
}

/** Was im Chip steht, wenn der Platzhalter keinen Wert hat. Im PDF bleibt die Stelle leer. */
export function skontoChipTexte(texte: SkontoTexte, an: boolean): SkontoTexte {
    const ersatz = an ? 'bleibt leer' : 'kein Skonto';
    return Object.fromEntries(Object.entries(texte).map(([schluessel, text]) => [schluessel, text || ersatz])) as SkontoTexte;
}

const JEDER = /\{\{\s*skonto(?:_(?:prozent|tage|datum|betrag|zahlbetrag))?\s*\}\}/i;
const EINZELN = /\{\{\s*skonto_(?:prozent|tage|datum|betrag|zahlbetrag)\s*\}\}/i;
const NUR_RECHNUNG = /\{\{\s*skonto_(?:datum|betrag|zahlbetrag)\s*\}\}/i;
const NUR_SATZ = /^\{\{\s*skonto\s*\}\}$/i;

/** Steht in den Rohtexten (vor dem Auflösen) ein Skonto-Platzhalter? Dann entfällt der automatische Satz. */
export const hatSkontoPlatzhalter = (texte: readonly (string | undefined)[]): boolean => texte.some(text => !!text && JEDER.test(text));

/** Merkt beim Entfernen die Stelle; kommt in Texten nicht vor (privater Unicode-Bereich). */
const LUECKE = '\ue000';

/** Absätze, in denen nur {{SKONTO}} steht, ganz entfernen, damit ohne Skonto weder Leerzeile noch leerer Punkt bleibt. */
export function entferneSkontoAbsaetze(html: string): string {
    if (!JEDER.test(html)) return html;
    return html
        .replace(/<p(?:\s[^>]*)?>([\s\S]*?)<\/p>/gi, (absatz, inhalt: string) =>
            !/<img/i.test(inhalt) && NUR_SATZ.test(stripHtmlTags(inhalt).replace(/&nbsp;/g, ' ').trim()) ? LUECKE : absatz)
        .replace(new RegExp(`<li(?:\\s[^>]*)?>${LUECKE}</li>`, 'gi'), LUECKE)
        .replace(new RegExp(`<(ul|ol)(?:\\s[^>]*)?>${LUECKE}+</\\1>`, 'gi'), '')
        .replaceAll(LUECKE, '');
}

/** Ein Textblock, der erst durch das fehlende Skonto leer wurde, kommt nicht ins PDF. */
export const bliebOhneSkontoLeer = (roh: string, fertig: string): boolean =>
    hatSkontoPlatzhalter([roh]) && !/<img/i.test(fertig) && !stripHtmlTags(fertig).replace(/&nbsp;/g, ' ').trim();

const VON_HAND = /\bskonto/i;
const OHNE_ABZUG = /\bohne (?:jeden |weiteren )?abzug\b/i;
const glatt = (text: string) => text.replace(/\s+/g, ' ');

/**
 * Was jemand selbst geschrieben hat, absatzweise und ohne HTML. Absätze mit Skonto-Platzhalter zählen nicht: Dort
 * gehört „Skonto“ zum eigenen Satz. Eingesetzte Werte (etwa der Name des Bauvorhabens) stehen nach dem Bearbeiten als
 * normaler Text im Dokument und werden deshalb herausgenommen.
 */
function geschriebeneAbsaetze(texte: readonly (string | undefined)[], eingesetzt: readonly string[]): string[] {
    const werte = eingesetzt.flatMap(wert => wert.split('\n')).map(wert => glatt(wert).trim())
        .filter(wert => VON_HAND.test(wert) || OHNE_ABZUG.test(wert)).sort((a, b) => b.length - a.length);
    return texte.flatMap(html => (html ?? '').split(/<\/(?:p|li|div|h[1-6])>/i))
        .filter(html => /skonto|abzug/i.test(html) && !JEDER.test(html))
        .map(html => werte.reduce((text, wert) => text.replaceAll(wert, ' '), glatt(htmlToText(html))));
}

/** Steht von Hand geschriebenes „Skonto“ im Textbaustein? */
export const hatHandgeschriebenesSkonto = (texte: readonly (string | undefined)[]): boolean =>
    geschriebeneAbsaetze(texte, []).some(text => VON_HAND.test(text));

interface HinweisLage {
    texte: readonly (string | undefined)[];
    /** `null` = hier gibt es kein Skonto. */
    skonto: SkontoWerte | null;
    istRechnung: boolean;
    /** Werte, die das Programm für Platzhalter eingesetzt hat. */
    eingesetzt: readonly string[];
}

/** Je ein Satz, wo Text und Skonto nicht zusammenpassen; blockiert nichts. */
export function skontoHinweise({ texte, skonto, istRechnung, eingesetzt }: HinweisLage): string[] {
    const bleibtLeer = !skonto ? EINZELN : istRechnung ? null : NUR_RECHNUNG;
    const absaetze = geschriebeneAbsaetze(texte, eingesetzt);
    const hinweise: string[] = [];
    if (bleibtLeer && texte.some(text => !!text && bleibtLeer.test(text))) {
        hinweise.push('Im Text steht ein Skonto-Platzhalter, der hier leer bleibt. Nimm {{SKONTO}}, dann fällt der ganze Satz weg.');
    }
    if (absaetze.some(text => VON_HAND.test(text))) {
        hinweise.push(skonto
            ? `Im Text steht von Hand geschriebenes Skonto. Das Programm ändert es nicht mit. Lösch den Satz, das Skonto steht schon ${hatSkontoPlatzhalter(texte) ? 'über den Platzhalter im Text' : 'automatisch unter der Summe'}.`
            : 'Im Text steht noch Skonto, obwohl es hier ausgeschaltet ist. Lösch den Satz, wenn kein Skonto gelten soll.');
    }
    if (skonto && absaetze.some(text => OHNE_ABZUG.test(text))) {
        hinweise.push(`Im Text steht „ohne Abzug“, hier gibt es aber ${einfach(formatProzent(skonto.prozent))} Skonto. Änder den Satz, sonst widerspricht sich das Dokument.`);
    }
    return hinweise;
}
