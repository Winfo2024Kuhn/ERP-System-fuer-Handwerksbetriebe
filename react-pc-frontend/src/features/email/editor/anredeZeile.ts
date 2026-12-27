import { parseHtmlInert } from '../../../lib/htmlSanitizer';
import { findeZitat } from '../mailEditorHtml';
import { erneuereStammtextMarke, istBlock, istGesperrterStammtext } from '../stammtext';

/** Nach der Anrede darf nur die Zeile enden oder ein Satzzeichen kommen. */
const SATZZEICHEN = /^[,;:.!]/;

const normal = (text: string) => text.replace(/\u00a0/g, ' ');

/** Zeilen des eigenen Textes (getrennt durch Absätze und `<br>`), ohne Signatur und zitierte Mail. */
function eigeneZeilen(editor: HTMLElement): Text[][] {
    const zitat = findeZitat(editor);
    const zeilen: Text[][] = [];
    let offen: Text[] | null = null;
    const gehe = (eltern: Node) => {
        for (const node of eltern.childNodes) {
            if (node instanceof Text) {
                if (!offen) { offen = []; zeilen.push(offen); }
                offen.push(node);
            } else if (node instanceof Element) {
                if (node === zitat || node.matches('.email-signature, .email-quote, style')) { offen = null; continue; }
                const trennt = node.nodeName === 'BR' || istBlock(node);
                if (trennt) offen = null;
                gehe(node);
                if (trennt) offen = null;
            }
        }
    };
    gehe(editor);
    return zeilen;
}

/** Stelle der Anrede in der Zeile; `null`, wenn die Zeile nicht mit genau dieser Anrede beginnt. */
function anfangInZeile(zeile: Text[], anrede: string): number | null {
    const text = normal(zeile.map(n => n.data).join(''));
    const start = text.length - text.trimStart().length;
    if (!text.startsWith(anrede, start)) return null;
    const rest = text.slice(start + anrede.length).trim();
    return !rest || SATZZEICHEN.test(rest) || SATZZEICHEN.test(anrede.slice(-1)) ? start : null;
}

function findeAnrede(editor: HTMLElement, anrede: string): { zeile: Text[]; start: number } | null {
    if (!anrede) return null;
    for (const zeile of eigeneZeilen(editor)) {
        const start = anfangInZeile(zeile, anrede);
        if (start !== null) return { zeile, start };
    }
    return null;
}

/** Welche der möglichen Anreden steht am Anfang einer Zeile? `null`, wenn keine genau passt. */
export function erkenneAnrede(editor: HTMLElement | null | undefined, moegliche: readonly string[]): string | null {
    if (!editor) return null;
    return [...moegliche].sort((a, b) => b.length - a.length).find(anrede => findeAnrede(editor, normal(anrede).trim())) ?? null;
}

/** Anredezeile, wie `briefanrede` sie schreibt. */
const PROGRAMM_ANREDE = /^Sehr geehrte(?:r Herr | Frau | Familie | Damen und Herren)/;

/** Anrede (ohne Satzzeichen) aus einem mitgegebenen Text; `null`, wenn er keine vom Programm hat. */
export function vorlagenAnrede(html: string): string | null {
    if (!html) return null;
    for (const zeile of eigeneZeilen(parseHtmlInert(html))) {
        const text = normal(zeile.map(n => n.data).join('')).trim();
        if (PROGRAMM_ANREDE.test(text)) return text.split(',')[0].replace(/[;:!.]$/, '').trim();
    }
    return null;
}

/**
 * Tauscht im Mail-Textfeld nur die Anrede aus, der übrige Text bleibt.
 *
 * Gesucht wird die erste Zeile (Absatz oder Teil bis zum Umbruch), die mit genau
 * der zuletzt gesetzten Anrede `alt` beginnt; Satzzeichen und Text dahinter bleiben
 * stehen. Signatur und zitierte Mail sind tabu. Hat der Nutzer die Zeile gelöscht
 * oder selbst umgeschrieben, passt nichts und es wird nichts erzwungen. Der neue
 * Text geht als Text hinein (nie als HTML). Danach löst das Feld wie bei den
 * übrigen Editor-Hilfen ein `input`-Ereignis aus.
 *
 * @returns `true`, wenn die Anrede getauscht wurde.
 */
export function ersetzeAnredeZeile(editor: HTMLElement | null | undefined, alt: string, neu: string): boolean {
    if (!editor || alt === neu) return false;
    const gesucht = normal(alt).trim();
    const fund = findeAnrede(editor, gesucht);
    if (!fund) return false;
    const marke = fund.zeile[0].parentElement?.closest('[data-stammtext]');
    const warVorlage = !!marke && istGesperrterStammtext(marke);

    let vor = fund.start;
    let rest = gesucht.length;
    let eingesetzt = false;
    for (const node of fund.zeile) {
        if (vor >= node.length) { vor -= node.length; continue; }
        const anzahl = Math.min(rest, node.length - vor);
        node.replaceData(vor, anzahl, eingesetzt ? '' : neu);
        eingesetzt = true;
        vor = 0;
        rest -= anzahl;
        if (rest === 0) break;
    }
    // Vorlagentext bleibt Vorlagentext: Sonst bekäme die KI die Zeile mit dem Namen zu sehen.
    if (marke && warVorlage) erneuereStammtextMarke(marke);
    editor.dispatchEvent(new Event('input', { bubbles: true }));
    return true;
}
