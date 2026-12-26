import { escapeHtml, parseHtmlInert, sanitizeHtml } from '../../../lib/htmlSanitizer';

/**
 * Platzhalter der automatischen Antwort. Gespeichert wird `{{start}}`, damit das
 * Datum auch nach einer Änderung des Zeitraums stimmt. Vor dem Nutzer steht nie
 * der Code: in der Nachricht ein Chip „Beginn“, im Betreff „[Beginn]“, in der
 * Vorschau das echte Datum.
 */
export type PlatzhalterName = 'start' | 'ende' | 'subject';

export const PLATZHALTER_TEXT: Record<PlatzhalterName, string> = { start: 'Beginn', ende: 'Ende', subject: 'Betreff der Mail' };

type PlatzhalterWerte = Partial<Record<PlatzhalterName, string>>;

const STANDARD_BETREFF = 'Automatische Antwort: {{subject}}';
/** Wie beim Versand ist die Groß- und Kleinschreibung egal. */
const CODE = /\{\{(start|ende|subject)\}\}/gi;
/** Interner Titel alter Einträge. Er kann den Grund verraten: Zu sehen ist er nirgends, dort steht „Abwesenheit“. */
const TITEL_CODE = /\{\{title\}\}/gi;
const CHIP_KLASSE = 'rounded bg-slate-100 px-1.5 py-0.5 text-sm font-medium text-slate-800 ring-1 ring-slate-300';

const ohneTitelCode = (text: string) => text.replace(TITEL_CODE, 'Abwesenheit');

const istName = (wert: string | undefined): wert is PlatzhalterName => !!wert && Object.hasOwn(PLATZHALTER_TEXT, wert);

/** Alte Nachrichten sind reiner Text: daraus wird sicheres HTML mit Zeilenumbrüchen. */
const alsHtml = (nachricht: string) => {
    const text = ohneTitelCode(nachricht);
    return /<\/?[a-z]/i.test(text) ? sanitizeHtml(text) : escapeHtml(text).replace(/\r?\n/g, '<br>');
};

/** Baut einen Chip für das Nachrichtenfeld. Nur fester Text, nie HTML. */
export function baueChip(dokument: Document, name: PlatzhalterName): HTMLSpanElement {
    const chip = dokument.createElement('span');
    chip.dataset.platzhalter = name;
    chip.className = CHIP_KLASSE;
    chip.textContent = PLATZHALTER_TEXT[name];
    return chip;
}

/** Ersetzt Platzhalter in Textknoten, damit ein Wert nie als HTML gelesen wird. */
function ersetzeImText(wurzel: HTMLElement, ersatz: (name: PlatzhalterName) => Node) {
    const dokument = wurzel.ownerDocument;
    const laeufer = dokument.createTreeWalker(wurzel, NodeFilter.SHOW_TEXT);
    const texte: Text[] = [];
    while (laeufer.nextNode()) texte.push(laeufer.currentNode as Text);
    for (const text of texte) {
        // split mit Fanggruppe: ungerade Stellen sind die Namen der Platzhalter.
        const teile = text.data.split(CODE);
        if (teile.length === 1) continue;
        text.replaceWith(...teile.map((teil, i) => {
            const name = teil.toLowerCase();
            return i % 2 && istName(name) ? ersatz(name) : dokument.createTextNode(teil);
        }));
    }
}

/** Gespeicherte Nachricht als HTML für das Nachrichtenfeld, mit Chips statt Code. */
export function zuEditor(nachricht: string): string {
    const wurzel = parseHtmlInert(alsHtml(nachricht));
    ersetzeImText(wurzel, (name) => baueChip(wurzel.ownerDocument, name));
    return wurzel.innerHTML;
}

/** Inhalt des Nachrichtenfelds zum Speichern: Chips werden wieder zu Platzhaltern. */
export function vonEditor(editorHtml: string): string {
    const wurzel = parseHtmlInert(sanitizeHtml(editorHtml));
    wurzel.querySelectorAll<HTMLElement>('[data-platzhalter]').forEach((chip) => {
        const name = chip.dataset.platzhalter;
        chip.replaceWith(istName(name) ? `{{${name}}}` : chip.textContent ?? '');
    });
    return wurzel.innerHTML;
}

/** Chips lassen sich nur als Ganzes löschen. Nötig nach jedem Befüllen und Einfügen, weil die Bereinigung `contenteditable` entfernt. */
export function chipsSchuetzen(feld: HTMLElement) {
    feld.querySelectorAll('[data-platzhalter]:not([contenteditable])').forEach((chip) => chip.setAttribute('contenteditable', 'false'));
}

const wert = (werte: PlatzhalterWerte, name: PlatzhalterName) => werte[name] || '…';

/** Nachricht, wie sie beim Empfänger ankommt. Fehlt ein Datum noch, steht dort „…“. */
export function vorschauHtml(nachricht: string, werte: PlatzhalterWerte): string {
    const wurzel = parseHtmlInert(alsHtml(nachricht));
    ersetzeImText(wurzel, (name) => wurzel.ownerDocument.createTextNode(wert(werte, name)));
    return wurzel.innerHTML;
}

/** Der interne Titel alter Einträge darf in keiner neuen Nachricht stehen. */
export const ohneAltenTitel = (text: string) => text.replace(TITEL_CODE, '');

export const lesbarerPlatzhalter = (name: PlatzhalterName) => `[${PLATZHALTER_TEXT[name]}]`;

const ersetzeImBetreff = (roh: string, ersatz: (name: PlatzhalterName) => string) =>
    ohneTitelCode(roh).replace(CODE, (_, name: string) => ersatz(name.toLowerCase() as PlatzhalterName));

export const betreffLesbar = (roh: string) => ersetzeImBetreff(roh, lesbarerPlatzhalter);

export const betreffRoh = (lesbar: string) =>
    (Object.keys(PLATZHALTER_TEXT) as PlatzhalterName[]).reduce((text, name) => text.replaceAll(lesbarerPlatzhalter(name), `{{${name}}}`), lesbar);

/** Betreff beim Empfänger. `original` ist der Betreff, auf den geantwortet wird. */
export const betreffVorschau = (roh: string, werte: PlatzhalterWerte, original: string) =>
    ersetzeImBetreff(roh.trim() || STANDARD_BETREFF, (name) => wert({ ...werte, subject: original }, name));
