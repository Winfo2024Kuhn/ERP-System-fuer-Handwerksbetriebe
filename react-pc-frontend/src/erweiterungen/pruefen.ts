import { seiteFuer } from './seitenSuche';
import type { Erweiterung, ErweiterungsFund, ErweiterungsMenuepunkt, ErweiterungsSeite } from './typen';

const NAME = /^[a-z][a-z0-9]{0,29}$/;
const FESTER_TEIL = /^[A-Za-z0-9_-]+$/;
const PARAMETER = /^:[A-Za-z][A-Za-z0-9]*$/;

/** Was ein fremdes `index.tsx` wirklich liefert, ist offen: Jedes Feld kann fehlen. */
type Ungeprueft<T> = { [K in keyof T]?: unknown } | null | undefined;

const istText = (wert: unknown): wert is string => typeof wert === 'string' && wert.trim() !== '';
/** Funktion oder Objekt, das React als Komponente kennt (`lazy`, `memo`, `forwardRef`). */
const istKomponente = (wert: unknown) => typeof wert === 'function' || (typeof wert === 'object' && wert !== null && '$$typeof' in wert);

function nameFehler(name: unknown, ordner: string, funde: ErweiterungsFund[]): string[] {
    if (!istText(name) || !NAME.test(name)) return ['Der Name darf nur kleine Buchstaben und Ziffern haben, muss mit einem Buchstaben beginnen und höchstens 30 Zeichen lang sein.'];
    const fehler: string[] = [];
    if (name !== ordner) fehler.push(`Die Erweiterung heißt „${name}“, der Ordner aber „${ordner}“.`);
    if (funde.filter((fund) => (fund.erweiterung as Ungeprueft<Erweiterung>)?.name === name).length > 1) fehler.push(`Der Name „${name}“ kommt mehrfach vor.`);
    return fehler;
}

function seitenFehler(seite: Ungeprueft<ErweiterungsSeite>, bereich: string): string[] {
    const pfad = seite?.pfad;
    if (!istText(pfad)) return ['Eine Seite hat keinen Pfad.'];
    const fehler: string[] = [];
    if (!pfad.startsWith(bereich)) fehler.push(`Die Seite „${pfad}“ muss mit ${bereich} beginnen.`);
    else if (!pfad.slice(bereich.length).split('/').every((teil) => FESTER_TEIL.test(teil) || PARAMETER.test(teil))) {
        fehler.push(`Der Seitenpfad „${pfad}“ ist ungültig. Erlaubt sind Teile aus Buchstaben, Ziffern, „-“ und „_“ sowie Parameter wie :id, ohne Schrägstrich am Ende.`);
    }
    if (!istKomponente(seite?.seite)) fehler.push(`Die Seite „${pfad}“ hat keine Komponente.`);
    return fehler;
}

/** `/a/:id` und `/a/:nr` sind für den Router dieselbe Seite. */
function doppelteSeiten(seiten: ErweiterungsSeite[]): string[] {
    const gesehen = new Set<string>();
    return seiten.flatMap(({ pfad }) => {
        const muster = pfad.split('/').map((teil) => (teil.startsWith(':') ? ':' : teil)).join('/');
        if (gesehen.has(muster)) return [`Der Seitenpfad „${pfad}“ ist doppelt.`];
        gesehen.add(muster);
        return [];
    });
}

function menueFehler(punkt: Ungeprueft<ErweiterungsMenuepunkt>, seiten: ErweiterungsSeite[]): string[] {
    const eintrag = punkt?.eintrag as Ungeprueft<ErweiterungsMenuepunkt['eintrag']>;
    if (!istText(punkt?.kategorie) || !istText(punkt?.gruppe) || !istText(eintrag?.name) || !istText(eintrag?.href) || !istKomponente(eintrag?.icon)) {
        return ['Ein Menüpunkt ist unvollständig. Nötig sind Kategorie, Gruppe, Name, Ziel und Symbol.'];
    }
    // Der Bereichsschutz vergleicht das Ziel Zeichen für Zeichen: nur die reine Adresse ohne „?“, „#“ oder „/“ am Ende.
    const reineAdresse = eintrag.href.startsWith('/') && eintrag.href.slice(1).split('/').every((teil) => FESTER_TEIL.test(teil));
    return reineAdresse && seiteFuer(seiten, eintrag.href) ? [] : [`Zum Menüpunkt „${eintrag.name}“ (${eintrag.href}) gibt es keine Seite in dieser Erweiterung.`];
}

/** Ein Ziel hat genau einen Platz im Menü, sonst wären zwei Punkte zugleich markiert. */
function doppelteZiele(menue: ErweiterungsMenuepunkt[]): string[] {
    return menue
        .filter(({ eintrag }, index) => menue.findIndex((anderer) => anderer.eintrag.href === eintrag.href) < index)
        .map(({ eintrag }) => `Der Menüpunkt „${eintrag.name}“ (${eintrag.href}) hat dasselbe Ziel wie ein anderer.`);
}

function fehlerVon({ ordner, erweiterung }: ErweiterungsFund, funde: ErweiterungsFund[]): string[] {
    const angaben = erweiterung as Ungeprueft<Erweiterung>;
    if (!Array.isArray(angaben?.seiten) || !Array.isArray(angaben.menue)) return ['index.tsx braucht einen Default-Export mit name, seiten und menue.'];
    const fehler = [
        ...nameFehler(angaben.name, ordner, funde),
        ...angaben.seiten.flatMap((seite) => seitenFehler(seite, `/erweiterungen/${ordner}/`)),
    ];
    // Erst mit brauchbaren Seiten lässt sich sagen, ob ein Menüpunkt ins Leere führt.
    if (fehler.length > 0) return fehler;
    const { seiten, menue } = angaben as Erweiterung;
    const unstimmig = [...doppelteSeiten(seiten), ...menue.flatMap((punkt) => menueFehler(punkt, seiten))];
    return unstimmig.length > 0 ? unstimmig : doppelteZiele(menue);
}

/** Alle Verstöße gegen den Vertrag als lesbare Sätze; leer heißt in Ordnung. */
export function pruefeErweiterungen(funde: ErweiterungsFund[]): string[] {
    return funde.flatMap((fund) => fehlerVon(fund, funde).map((fehler) => `Erweiterung im Ordner „${fund.ordner}“: ${fehler}`));
}

/** Nur die Erweiterungen ohne Fehler. So fällt eine kaputte weg, ohne das Programm mitzureißen. */
export function gueltigeErweiterungen(funde: ErweiterungsFund[]): Erweiterung[] {
    return funde.filter((fund) => fehlerVon(fund, funde).length === 0).map((fund) => fund.erweiterung as Erweiterung);
}
