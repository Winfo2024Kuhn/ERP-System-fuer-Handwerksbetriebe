import { parseHtmlInert } from './htmlSanitizer';

/** Beginnen und beenden im Text eine eigene Zeile. */
const BLOECKE = new Set(('ADDRESS ARTICLE ASIDE BLOCKQUOTE CAPTION CENTER DD DIV DL DT FIELDSET FIGCAPTION FIGURE FOOTER H1 H2 H3 H4 H5 H6 '
    + 'HEADER HR LI MAIN NAV OL P PRE SECTION TABLE TBODY TFOOT THEAD TR UL').split(' '));
const OHNE_TEXT = new Set(['STYLE', 'SCRIPT', 'TITLE', 'HEAD', 'TEMPLATE']);

interface ZeilenOptionen {
    /** Zellen einer Tabellenzeile nebeneinander (Standard, „Tel. 0931 123456“) oder jede in einer eigenen Zeile. */
    zellen?: 'leerzeichen' | 'zeile';
}

/**
 * Macht aus HTML lesbaren Text, eine Zeile je Absatz, Block und `<br>`. Leere Zeilen fallen weg.
 * Liest das HTML inert aus. Das Ergebnis ist Text, kein HTML: nur als Text anzeigen.
 */
export function htmlAlsZeilen(html?: string | null, { zellen = 'leerzeichen' }: ZeilenOptionen = {}): string {
    let text = '';
    const lies = (eltern: Node, umbruecheZaehlen: boolean) => {
        for (const node of eltern.childNodes) {
            if (node.nodeType === Node.TEXT_NODE) {
                const inhalt = node.textContent ?? '';
                text += umbruecheZaehlen ? inhalt : inhalt.replace(/\s/g, ' ');
            } else if (node.nodeName === 'BR') {
                text += '\n';
            } else if (node.nodeType === Node.ELEMENT_NODE && !OHNE_TEXT.has(node.nodeName)) {
                const zelle = node.nodeName === 'TD' || node.nodeName === 'TH';
                const rand = BLOECKE.has(node.nodeName) || (zelle && zellen === 'zeile') ? '\n' : zelle ? ' ' : '';
                text += rand;
                const stil = (node as Element).getAttribute('style') ?? '';
                lies(node, umbruecheZaehlen || node.nodeName === 'PRE' || /white-space:\s*(?:pre|break-spaces)/i.test(stil));
                text += rand;
            }
        }
    };
    lies(parseHtmlInert(html), false);
    return text.split('\n').map(zeile => zeile.replace(/\s+/g, ' ').trim()).filter(Boolean).join('\n');
}
