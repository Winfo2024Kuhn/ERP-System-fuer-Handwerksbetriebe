import { parseHtmlInert } from '../../../lib/htmlSanitizer';
import { entferneStammtextMarken, hatText, istBlock, istGesperrterStammtext } from '../stammtext';

/**
 * Trennt eigenen Text von festen Stücken (Text aus der Vorlage, Tabellen, Bilder).
 * Die KI sieht statt der festen Stücke leere Platzhalter `<div data-fest="N"></div>`.
 * Beim Einsetzen bleiben die festen Stücke unberührt an ihrem Platz im Dokument, nur der
 * eigene Text dazwischen wird ausgetauscht. So kann ihre Gestaltung nicht leiden.
 */
export interface FesteTeile {
    /** HTML für die KI; `null`, wenn kein eigener Text da ist. */
    anfrage: string | null;
    /** Setzt die Antwort ein; `null`, wenn Platzhalter fehlen, doppelt, vertauscht oder verschoben sind. */
    einsetzen: (antwort: string) => string | null;
}

/** Zusammenhängendes Stück eigener Text: benachbarte Knoten im selben Elternteil. */
type Abschnitt = ChildNode[];
/** Eigener Text zwischen zwei festen Stücken; leer nur ganz am Anfang oder Ende. */
type Luecke = Abschnitt[];

const NIE_ZUR_KI = 'table, img, hr';

function istFest(node: Node): boolean {
    if (!(node instanceof Element)) return false;
    return node.matches(NIE_ZUR_KI) || istGesperrterStammtext(node) || (!hatText(node) && !!node.querySelector(NIE_ZUR_KI));
}

function enthaeltFestes(element: Element): boolean {
    return [...element.querySelectorAll('table, [data-stammtext]')].some(istFest);
}

/** Läuft das Dokument der Reihe nach ab und sammelt je Lücke die Abschnitte mit eigenem Text. */
function sammleLuecken(wurzel: Element): Luecke[] {
    const luecken: Luecke[] = [[]];
    const besuche = (eltern: Element) => {
        let abschnitt: Abschnitt = [];
        const abschliessen = () => {
            while (abschnitt.length && !hatText(abschnitt[abschnitt.length - 1])) abschnitt.pop();
            if (abschnitt.length) luecken[luecken.length - 1].push(abschnitt);
            abschnitt = [];
        };
        for (const node of [...eltern.childNodes]) {
            if (istFest(node)) {
                abschliessen();
                // Benachbarte feste Stücke teilen sich einen Platzhalter.
                if (luecken.length === 1 || luecken[luecken.length - 1].length) luecken.push([]);
            } else if (node instanceof Element && hatText(node) && (enthaeltFestes(node) || node.nodeName === 'LI')) {
                abschliessen();
                besuche(node);
            } else if (abschnitt.length || hatText(node)) {
                abschnitt.push(node);
            }
        }
        abschliessen();
    };
    besuche(wurzel);
    return luecken;
}

function alsHtml(nodes: Node[]): string {
    const huelle = parseHtmlInert('');
    huelle.append(...nodes.map(n => n.cloneNode(true)));
    entferneStammtextMarken(huelle);
    return huelle.innerHTML.trim();
}

const alsAbsatz = (a: Abschnitt) => (a.some(istBlock) ? alsHtml(a) : `<p>${alsHtml(a)}</p>`);

/** Macht aus Absätzen Zeilen, damit die Antwort in einen bestehenden Absatz passt. */
function alsZeilen(nodes: ChildNode[]): ChildNode[] {
    const ergebnis: ChildNode[] = [];
    const umbruch = (anzahl: number) => {
        for (let i = 0; ergebnis.length && i < anzahl; i++) ergebnis.push(document.createElement('br'));
    };
    nodes.filter(hatText).forEach((node, i) => {
        if (!istBlock(node)) { ergebnis.push(node); return; }
        if (i > 0) umbruch(node.matches('ul, ol') ? 1 : 2);
        if (!node.matches('ul, ol')) { ergebnis.push(...node.childNodes); return; }
        [...node.children].filter(hatText).forEach((punkt, nr) => {
            if (nr > 0) umbruch(1);
            ergebnis.push(document.createTextNode('- '), ...punkt.childNodes);
        });
    });
    return ergebnis;
}

/** Leerraum am Rand gehört zum Satz drumherum und bleibt stehen. */
function randLeerraum(abschnitt: Abschnitt): [string, string] {
    const text = (node: Node) => (node.nodeType === Node.TEXT_NODE ? node.textContent ?? '' : '');
    return [/^\s*/.exec(text(abschnitt[0]))![0], /\s*$/.exec(text(abschnitt[abschnitt.length - 1]))![0]];
}

function ersetze(abschnitt: Abschnitt, neu: ChildNode[]): void {
    if (abschnitt.some(istBlock)) { abschnitt[0].before(...neu); } else {
        const [vor, nach] = randLeerraum(abschnitt);
        abschnitt[0].before(vor, ...alsZeilen(neu), nach);
    }
    abschnitt.forEach(n => n.remove());
}

/** Entfernt einen Abschnitt samt überzähligem Umbruch am Rand und leer gewordenen Hüllen. */
function entferne(abschnitt: Abschnitt, wurzel: Node): void {
    let eltern = abschnitt[0].parentElement;
    abschnitt.forEach(n => n.remove());
    while (eltern && eltern !== wurzel) {
        if (eltern.firstChild?.nodeName === 'BR') eltern.firstChild.remove();
        if (eltern.lastChild?.nodeName === 'BR') eltern.lastChild.remove();
        if (hatText(eltern) || eltern.querySelector(NIE_ZUR_KI)) return;
        const leer = eltern;
        eltern = eltern.parentElement;
        leer.remove();
    }
}

function fuelleLuecke(luecke: Luecke, neu: ChildNode[], wurzel: Element): void {
    const ziel = luecke.length === 1 ? luecke[0] : luecke.find(a => a.some(istBlock));
    if (ziel) {
        ersetze(ziel, neu);
    } else {
        // Nur Zeilen in verschiedenen Absätzen: die Antwort kommt als eigener Absatz dazwischen.
        const letzte = luecke[luecke.length - 1][0];
        let anker: ChildNode = luecke[0][0];
        while (anker.parentElement && !anker.parentElement.contains(letzte)) anker = anker.parentElement;
        if (anker.parentElement?.matches('ul, ol')) {
            const punkt = document.createElement('li');
            punkt.append(...alsZeilen(neu));
            anker.after(punkt);
        } else {
            anker.after(...neu);
        }
    }
    luecke.filter(a => a !== ziel).forEach(a => entferne(a, wurzel));
}

/** Teilt die Antwort an den Platzhaltern; `null`, wenn sie nicht genau einmal in Reihenfolge dastehen. */
function teileAntwort(antwort: string, anzahl: number): ChildNode[][] | null {
    const wurzel = parseHtmlInert(antwort);
    wurzel.querySelectorAll('[data-stammtext]').forEach(e => e.removeAttribute('data-stammtext'));
    const teile: ChildNode[][] = [[]];
    for (const node of [...wurzel.childNodes]) {
        if (!(node instanceof Element) || !node.hasAttribute('data-fest')) { teile[teile.length - 1].push(node); continue; }
        if (node.getAttribute('data-fest') !== String(teile.length) || hatText(node)) return null;
        teile.push([]);
    }
    if (teile.length !== anzahl + 1 || wurzel.querySelectorAll('[data-fest]').length !== anzahl) return null;
    return teile;
}

export function trenneFesteTeile(html: string): FesteTeile {
    const wurzel = parseHtmlInert(html);
    const luecken = sammleLuecken(wurzel);
    if (!luecken.some(l => l.length)) return { anfrage: null, einsetzen: () => null };
    if (luecken.length === 1) return { anfrage: alsHtml([...wurzel.childNodes]), einsetzen: antwort => alsHtml([...parseHtmlInert(antwort).childNodes]) };

    const anfrage = luecken
        .map((luecke, i) => (i ? `<div data-fest="${i}"></div>` : '') + luecke.map(alsAbsatz).join(''))
        .join('');
    return {
        anfrage,
        einsetzen: (antwort) => {
            const teile = teileAntwort(antwort, luecken.length - 1);
            if (!teile || teile.some((t, i) => t.some(hatText) !== luecken[i].length > 0)) return null;
            const kopie = parseHtmlInert(html);
            sammleLuecken(kopie).forEach((luecke, i) => { if (luecke.length) fuelleLuecke(luecke, teile[i], kopie); });
            return kopie.innerHTML;
        },
    };
}

/**
 * Tauscht den ganzen eigenen Text gegen `neu` aus, feste Stücke bleiben. Der neue Text kommt
 * dorthin, wo der erste eigene stand, sonst an den Anfang.
 */
export function ersetzeEigenenText(html: string, neu: string): string {
    const wurzel = parseHtmlInert(html);
    const luecken = sammleLuecken(wurzel);
    const knoten = [...parseHtmlInert(neu).childNodes];
    if (luecken.length === 1) return neu;
    const ziel = luecken.find(l => l.length);
    luecken.filter(l => l !== ziel).forEach(l => l.forEach(a => entferne(a, wurzel)));
    if (ziel) fuelleLuecke(ziel, knoten, wurzel);
    else wurzel.prepend(...knoten);
    return wurzel.innerHTML;
}
