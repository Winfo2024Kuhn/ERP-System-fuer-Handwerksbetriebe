import { normalisiereAlternativGruppen, validateRootReorder } from './blockOps';
import type { DocBlock } from './types';

/**
 * Verschieben per Ziehen und Ablegen (Maus oder Tastatur) als reine Funktion.
 *
 * Ein Block landet vor oder hinter dem Block, über dem er losgelassen wird –
 * auf der obersten Ebene, im selben oder in einem anderen Bauabschnitt. Lässt
 * man ihn auf der freien Fläche eines Bauabschnitts los, kommt er ans Ende.
 *
 * Regeln:
 *  - In einen Bauabschnitt dürfen nur Leistungen und Textbausteine. Standardtexte
 *    (Vor-/Nachtext der Vorlage) bleiben auf der obersten Ebene, weil sie beim
 *    Wechsel der Dokumentart dort ersetzt werden.
 *  - Leistungen und Bauabschnitte bleiben vor dem Abschluss (`validateRootReorder`).
 *  - Entweder-Oder-Gruppen werden nie zerrissen: Wechselt eine Variante den
 *    Bereich, wandert die ganze Gruppe mit. Im selben Bereich rücken die
 *    Varianten danach wieder zusammen (`normalisiereAlternativGruppen`).
 */

const ABWURF_PRAEFIX = 'section-drop-';

/** Id der freien Ablagefläche eines Bauabschnitts (dnd-kit `useDroppable`). */
export function abschnittsAbwurfId(abschnittId: string): string {
    return `${ABWURF_PRAEFIX}${abschnittId}`;
}

/** Bauabschnitt hinter einer Ablagefläche-Id, sonst `null`. */
export function abschnittAusAbwurfId(id: string): string | null {
    return id.startsWith(ABWURF_PRAEFIX) ? id.slice(ABWURF_PRAEFIX.length) : null;
}

/** `'root'`, die Id des Bauabschnitts oder `null`, wenn es die Id nicht gibt. */
export function zielBehaelterVon(blocks: readonly DocBlock[], id: string): string | null {
    const abschnitt = abschnittAusAbwurfId(id);
    if (abschnitt !== null) return blocks.some(b => b.id === abschnitt) ? abschnitt : null;
    for (const b of blocks) {
        if (b.id === id) return 'root';
        if (b.type === 'SECTION_HEADER' && b.children?.some(c => c.id === id)) return b.id;
    }
    return null;
}

/** Sucht einen Block auf oberster Ebene oder in einem Bauabschnitt. */
export function findeBlockTief(blocks: readonly DocBlock[], id: string): DocBlock | undefined {
    for (const b of blocks) {
        if (b.id === id) return b;
        const kind = b.type === 'SECTION_HEADER' ? b.children?.find(c => c.id === id) : undefined;
        if (kind) return kind;
    }
    return undefined;
}

/** Anzeigename fuer den Verlauf: "Position/Textbaustein/Bauabschnitt/Trennlinie/Abschluss". */
export function blockName(block: DocBlock | undefined): string {
    switch (block?.type) {
        case 'TEXT': return 'Textbaustein';
        case 'SECTION_HEADER': return 'Bauabschnitt';
        case 'SEPARATOR': return 'Trennlinie';
        case 'CLOSURE': return 'Abschluss';
        case 'SERVICE':
        default:
            return 'Position';
    }
}

/** Darf der Block in einen Bauabschnitt? */
export function darfInBauabschnitt(block: DocBlock): boolean {
    if (block.type === 'SERVICE') return true;
    return block.type === 'TEXT' && block.textbausteinRolle == null;
}

/** Warum eine Karte an einer Stelle nicht liegen darf. */
export type VerbotsGrund = 'NICHT_IM_BAUABSCHNITT' | 'SERVICE_AFTER_CLOSURE' | 'CLOSURE_BEFORE_LAST_SERVICE';

/** Meldung je Grund: als Toast beim Ablegen und in der Ansage beim Verschieben per Tastatur. */
export const VERBOTS_MELDUNGEN: Record<VerbotsGrund, string> = {
    NICHT_IM_BAUABSCHNITT: 'In einen Bauabschnitt passen nur Leistungen und eigene Textbausteine.',
    SERVICE_AFTER_CLOSURE: 'Leistungen und Bauabschnitte müssen vor dem Abschluss bleiben.',
    CLOSURE_BEFORE_LAST_SERVICE: 'Der Abschluss muss nach allen Leistungen und Bauabschnitten stehen.',
};

export type VerschiebeErgebnis =
    | { ok: true; blocks: DocBlock[] }
    | { ok: false; grund: 'UNVERAENDERT' | VerbotsGrund };

function listeVon(blocks: readonly DocBlock[], behaelter: string): readonly DocBlock[] {
    if (behaelter === 'root') return blocks;
    return blocks.find(b => b.id === behaelter)?.children ?? [];
}

function mitListe(blocks: readonly DocBlock[], behaelter: string, liste: DocBlock[]): DocBlock[] {
    if (behaelter === 'root') return liste;
    return blocks.map(b => b.id === behaelter ? { ...b, children: liste } : b);
}

/** Was mitwandert: beim Wechsel des Bereichs die ganze Entweder-Oder-Gruppe. */
function wanderndeBloecke(quelle: readonly DocBlock[], aktiv: DocBlock, bereichWechsel: boolean): DocBlock[] {
    const gruppe = aktiv.type === 'SERVICE' && aktiv.optional ? aktiv.alternativGruppe : undefined;
    if (!bereichWechsel || !gruppe) return [aktiv];
    return quelle.filter(b => b.type === 'SERVICE' && b.optional && b.alternativGruppe === gruppe);
}

/** Reihenfolge aller Karten als Text, um zwei Stände zu vergleichen. */
export function reihenfolgeSchluessel(blocks: readonly DocBlock[]): string {
    return blocks.map(b => b.type === 'SECTION_HEADER' ? `${b.id}[${(b.children ?? []).map(c => c.id).join(',')}]` : b.id).join('|');
}

/**
 * Verschiebt `aktivId` vor (`danach = false`) bzw. hinter (`danach = true`) den
 * Block `ueberId`. `ueberId` darf auch die Ablagefläche eines Bauabschnitts sein.
 */
export function verschiebeBlock(
    blocks: readonly DocBlock[],
    aktivId: string,
    ueberId: string,
    danach: boolean,
): VerschiebeErgebnis {
    const unveraendert: VerschiebeErgebnis = { ok: false, grund: 'UNVERAENDERT' };
    if (aktivId === ueberId) return unveraendert;
    const quelleId = zielBehaelterVon(blocks, aktivId);
    const zielId = zielBehaelterVon(blocks, ueberId);
    const aktiv = findeBlockTief(blocks, aktivId);
    if (quelleId === null || zielId === null || !aktiv || abschnittAusAbwurfId(aktivId) !== null) return unveraendert;
    if (zielId === aktivId) return { ok: false, grund: 'NICHT_IM_BAUABSCHNITT' };

    const quelle = listeVon(blocks, quelleId);
    const wandernd = wanderndeBloecke(quelle, aktiv, quelleId !== zielId);
    if (zielId !== 'root' && !wandernd.every(darfInBauabschnitt)) return { ok: false, grund: 'NICHT_IM_BAUABSCHNITT' };
    const wanderndIds = new Set(wandernd.map(b => b.id));
    if (wanderndIds.has(ueberId)) return unveraendert;

    // 1. Aus der Quelle nehmen.
    let neu = mitListe(blocks, quelleId, quelle.filter(b => !wanderndIds.has(b.id)));
    // 2. Im Ziel vor bzw. hinter `ueberId` einsetzen (freie Fläche: ans Ende).
    const zielListe = [...listeVon(neu, zielId)];
    const ueberIndex = zielListe.findIndex(b => b.id === ueberId);
    const einfuegen = ueberIndex === -1 ? zielListe.length : ueberIndex + (danach ? 1 : 0);
    zielListe.splice(einfuegen, 0, ...wandernd);
    neu = mitListe(neu, zielId, zielListe);

    if (zielId === 'root') {
        const pruefung = validateRootReorder(neu, aktivId);
        if (!pruefung.ok) return { ok: false, grund: pruefung.reason };
    }
    const normalisiert = normalisiereAlternativGruppen(neu);
    if (reihenfolgeSchluessel(normalisiert) === reihenfolgeSchluessel(blocks)) return unveraendert;
    return { ok: true, blocks: normalisiert };
}

/**
 * „Aus Bauabschnitt entfernen“: die Karte kommt direkt hinter ihren
 * Bauabschnitt – mit denselben Regeln wie beim Ziehen (Gruppe wandert mit).
 */
export function ausBauabschnittHolen(blocks: readonly DocBlock[], kindId: string): VerschiebeErgebnis {
    const abschnitt = zielBehaelterVon(blocks, kindId);
    if (abschnitt === null || abschnitt === 'root') return { ok: false, grund: 'UNVERAENDERT' };
    return verschiebeBlock(blocks, kindId, abschnitt, true);
}
