import {
    abschnittsAbwurfId,
    darfInBauabschnitt,
    findeBlockTief,
    reihenfolgeSchluessel,
    verschiebeBlock,
    type VerbotsGrund,
} from './blockVerschieben';
import type { DocBlock } from './types';

/**
 * Verschieben per Tastatur als reine Funktion.
 *
 * Die Pfeiltasten gehen eine feste Liste von Stellen durch, von oben nach unten
 * so, wie die Karten angezeigt werden. Ein Pfeil ist genau eine Stelle. Die
 * Höhe der Karten spielt keine Rolle: Vorher entschied der Abstand der
 * Kartenmitten, und eine niedrige Leistung sprang über zwei hohe Textbausteine.
 */

/** Wo die Karte landet: vor (`danach = false`) oder hinter `ueberId`. */
export interface Ablagestelle {
    ueberId: string;
    danach: boolean;
    /** Gesetzt, wenn die Karte hier nicht liegen darf: Die Ansage nennt den Grund, Ablegen ändert nichts. */
    verboten?: VerbotsGrund;
}

export interface TastaturStellen {
    /** Stellen von oben nach unten; `null` ist der Platz, an dem die Karte gerade steht. */
    stellen: (Ablagestelle | null)[];
    /** Index des eigenen Platzes in `stellen`. */
    start: number;
}

/** Lücke `j` einer Liste ohne die gezogene Karte: oberhalb „vor der nächsten“, unterhalb „hinter der vorigen“. */
function stelleInListe(ohne: readonly DocBlock[], j: number, unterhalb: boolean): Ablagestelle {
    const hinterVoriger = unterhalb ? j > 0 : j >= ohne.length;
    return hinterVoriger ? { ueberId: ohne[j - 1].id, danach: true } : { ueberId: ohne[j].id, danach: false };
}

/**
 * Alle Stellen, die `aktivId` mit den Pfeiltasten erreicht.
 *
 * `sichtbar` sagt, ob eine Karte gerade angezeigt wird: Ein zugeklappter
 * Bauabschnitt zeigt seine Karten nicht und nimmt die Karte nur „am Ende“ an,
 * genauso ein leerer. Stellen, die nichts ändern oder dasselbe ergeben wie die
 * Stelle davor (Entweder-Oder-Gruppen rücken zusammen), fallen weg. Verbotene
 * Stellen bleiben und tragen ihren Grund (`verboten`): So erfährt man schon
 * beim Pfeil, warum es dort nicht geht.
 *
 * In den Bauabschnitt, in dem die Karte steht, geht es immer hinein, auch wenn
 * sie dort nach heutiger Regel nicht hingehört (Altdaten: Standardtext oder
 * Trennlinie im Abschnitt). Sonst fehlte ihr eigener Platz in der Liste.
 */
export function tastaturStellen(
    blocks: readonly DocBlock[],
    aktivId: string,
    sichtbar: (id: string) => boolean,
): TastaturStellen {
    const aktiv = findeBlockTief(blocks, aktivId);
    if (!aktiv) return { stellen: [null], start: 0 };
    const darfHinein = darfInBauabschnitt(aktiv);
    const roh: (Ablagestelle | null)[] = [];
    let unterhalb = false;

    const durchgehen = (liste: readonly DocBlock[], oben: boolean) => {
        const ohne = liste.filter(b => b.id !== aktivId);
        const platz = liste.findIndex(b => b.id === aktivId);
        for (let j = 0; j <= ohne.length; j++) {
            if (j === platz) {
                roh.push(null);
                unterhalb = true;
            } else {
                roh.push(stelleInListe(ohne, j, unterhalb));
            }
            const block = ohne[j];
            if (!oben || block?.type !== 'SECTION_HEADER') continue;
            const kinder = block.children ?? [];
            if (!darfHinein && !kinder.some(k => k.id === aktivId)) continue;
            if (kinder.some(k => sichtbar(k.id))) durchgehen(kinder, false);
            else roh.push({ ueberId: abschnittsAbwurfId(block.id), danach: true });
        }
    };
    durchgehen(blocks, true);

    const stellen: (Ablagestelle | null)[] = [];
    let davor = reihenfolgeSchluessel(blocks);
    for (const stelle of roh) {
        if (stelle === null) {
            stellen.push(null);
            davor = reihenfolgeSchluessel(blocks);
            continue;
        }
        const ergebnis = verschiebeBlock(blocks, aktivId, stelle.ueberId, stelle.danach);
        const verboten = ergebnis.ok || ergebnis.grund === 'UNVERAENDERT' ? undefined : ergebnis.grund;
        if (!ergebnis.ok && !verboten) continue;
        const schluessel = ergebnis.ok ? reihenfolgeSchluessel(ergebnis.blocks) : `${verboten}:${stelle.ueberId}`;
        if (schluessel === davor) continue;
        davor = schluessel;
        stellen.push(verboten ? { ...stelle, verboten } : stelle);
    }
    return { stellen, start: stellen.indexOf(null) };
}

/** Ein Pfeil: eine Stelle weiter, an den Enden bleibt die Karte stehen. */
export function naechsterIndex(stellen: readonly unknown[], index: number, richtung: 'hoch' | 'runter'): number {
    return Math.min(stellen.length - 1, Math.max(0, index + (richtung === 'runter' ? 1 : -1)));
}
