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

/** Von Hand geschriebenes „Skonto“ im sichtbaren Text, ohne Platzhalter. */
export const hatHandgeschriebenesSkonto = (texte: readonly (string | undefined)[]): boolean =>
    !hatSkontoPlatzhalter(texte) && texte.some(html => !!html && /skonto/i.test(html) && /\bskonto/i.test(htmlToText(html)));

interface HinweisLage {
    texte: readonly (string | undefined)[];
    an: boolean;
    istRechnung: boolean;
}

/** Ein Satz, wenn Text und Skonto nicht zusammenpassen; blockiert nichts. */
export function skontoHinweis({ texte, an, istRechnung }: HinweisLage): string | null {
    const bleibtLeer = !an ? EINZELN : istRechnung ? null : NUR_RECHNUNG;
    if (bleibtLeer && texte.some(text => !!text && bleibtLeer.test(text))) {
        return 'Im Text steht ein Skonto-Platzhalter, der hier leer bleibt. Nimm {{SKONTO}}, dann fällt der ganze Satz weg.';
    }
    if (!hatHandgeschriebenesSkonto(texte)) return null;
    return an
        ? 'Im Text steht von Hand geschriebenes Skonto. Das Programm ändert es nicht mit. Lösch den Satz, das Skonto steht schon automatisch unter der Summe.'
        : 'Im Text steht noch Skonto, obwohl es hier ausgeschaltet ist. Lösch den Satz, wenn kein Skonto gelten soll.';
}
