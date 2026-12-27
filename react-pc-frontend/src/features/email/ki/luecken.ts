import { htmlToText } from '../../../lib/htmlSanitizer';
import { zerlegeEditorHtml } from '../mailEditorHtml';
import { trenneFesteTeile } from './festeTeile';

/** Was die KI nicht weiß, lässt sie als Lücke stehen: „[Termin eintragen]“. */
const LUECKE = /\[[^[\]]{1,40} eintragen\]/g;

/** Noch nicht ausgefüllte Lücken im eigenen Text (ohne Vorlage, Signatur und zitierte Mail), jede einmal. */
export function offeneLuecken(editorHtml: string): string[] {
    const eigener = trenneFesteTeile(zerlegeEditorHtml(editorHtml).eigenerHtml).anfrage;
    return [...new Set(htmlToText(eigener).match(LUECKE) ?? [])];
}

/** Setzt den Cursor ins Feld und markiert die erste Lücke, damit man direkt losschreiben kann. */
export function waehleErsteLuecke(editor: HTMLElement | null): void {
    if (!editor) return;
    editor.focus();
    const [luecke] = offeneLuecken(editor.innerHTML);
    if (!luecke) return;
    const texte = document.createTreeWalker(editor, NodeFilter.SHOW_TEXT);
    while (texte.nextNode()) {
        const node = texte.currentNode as Text;
        const start = node.data.indexOf(luecke);
        if (start < 0) continue;
        const bereich = document.createRange();
        bereich.setStart(node, start);
        bereich.setEnd(node, start + luecke.length);
        const auswahl = window.getSelection();
        auswahl?.removeAllRanges();
        auswahl?.addRange(bereich);
        node.parentElement?.scrollIntoView?.({ block: 'nearest' });
        return;
    }
}
