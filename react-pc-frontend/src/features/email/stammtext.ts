import { parseHtmlInert } from '../../lib/htmlSanitizer';

/**
 * Stammtext = Text aus einer Vorlage (Angebots-Mail, Reklamation). Der Nutzer darf ihn
 * ändern, die KI bekommt ihn nie zu sehen. Jede Zeile trägt `data-stammtext` mit einer
 * Kennung ihres Textes: Passt sie nicht mehr zum Text, ist die Zeile eigener Text.
 * Darum stört es nicht, wenn der Browser das Attribut beim Enter mitkopiert.
 */
const MARKE = 'data-stammtext';
const PLATZHALTER = 'data-fest';

const BLOCK_ELEMENTE = 'p, div, h1, h2, h3, h4, h5, h6, ul, ol, li, blockquote, section, article, center, pre, table, hr';
/** Bleibt als Ganzes gesperrt: Tabellen, Mail-Knöpfe (auch Tabellen), Kasten zum Online-Annehmen. */
const GANZE_BLOECKE = 'table, div[style*="border-left"]';
const NICHT_VORLAGE = '.email-signature, .email-quote, style';

export const istBlock = (node: Node): node is HTMLElement => node instanceof Element && node.matches(BLOCK_ELEMENTE);
export const hatText = (node: Node): boolean => node.nodeName !== 'STYLE' && !!(node.textContent ?? '').trim();

const normalisiert = (node: Node) => (node.textContent ?? '').replace(/\s+/g, ' ').trim();

/** Kurze, stabile Kennung eines Textes (zweimal FNV-1a mit 32 Bit, als Ziffern und Kleinbuchstaben). */
function kennung(text: string): string {
    const hash = (start: number) => {
        let wert = start;
        for (let i = 0; i < text.length; i++) wert = Math.imul(wert ^ text.charCodeAt(i), 0x01000193);
        return (wert >>> 0).toString(36);
    };
    return hash(0x811c9dc5) + hash(0x1b873593);
}

/** Gehört das Element noch unverändert zur Vorlage? */
export function istGesperrterStammtext(element: Element): boolean {
    return element.getAttribute(MARKE) === kennung(normalisiert(element));
}

/** Nach einer Änderung durchs Programm (Anrede getauscht): Das Element gilt weiter als Vorlage. */
export function erneuereStammtextMarke(element: Element): void {
    element.setAttribute(MARKE, kennung(normalisiert(element)));
}

function huelleZeile(zeile: ChildNode[]): void {
    while (zeile.length && !hatText(zeile[0])) zeile.shift();
    while (zeile.length && !hatText(zeile[zeile.length - 1])) zeile.pop();
    if (!zeile.length) return;
    const huelle = zeile[0].ownerDocument!.createElement('span');
    zeile[0].before(huelle);
    huelle.append(...zeile);
    huelle.setAttribute(MARKE, kennung(normalisiert(huelle)));
}

function markiereIn(container: Element): void {
    let zeile: ChildNode[] = [];
    const abschliessen = () => { huelleZeile(zeile); zeile = []; };
    for (const node of [...container.childNodes]) {
        const element = node instanceof Element ? node : null;
        const trennt = element && (element.nodeName === 'BR' || istBlock(element)
            || element.matches(NICHT_VORLAGE) || element.querySelector(BLOCK_ELEMENTE));
        if (!element || !trennt) { zeile.push(node); continue; }
        abschliessen();
        if (element.nodeName === 'BR' || element.matches(NICHT_VORLAGE)) continue;
        if (element.matches(GANZE_BLOECKE)) element.setAttribute(MARKE, kennung(normalisiert(element)));
        else markiereIn(element);
    }
    abschliessen();
}

/** Markiert den Text einer Vorlage Zeile für Zeile; Signatur und zitierte Mail bleiben außen vor. */
export function markiereStammtext(html: string): string {
    const container = parseHtmlInert(html);
    markiereIn(container);
    return container.innerHTML;
}

/** Entfernt Marken, Platzhalter-Angaben und reine Hüllen: danach steht die Vorlage wieder da wie vorher. */
export function entferneStammtextMarken(wurzel: Element): void {
    wurzel.querySelectorAll(`[${PLATZHALTER}]`).forEach(e => e.removeAttribute(PLATZHALTER));
    wurzel.querySelectorAll(`[${MARKE}]`).forEach(e => {
        e.removeAttribute(MARKE);
        if (e.nodeName === 'SPAN' && e.attributes.length === 0) e.replaceWith(...e.childNodes);
    });
    wurzel.normalize();
}
