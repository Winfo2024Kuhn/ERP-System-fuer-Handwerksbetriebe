/**
 * Welche Belege einer Bestellung gelten und was sie zusammen wert ist. Eine Bestellung kann von jeder
 * Art mehrere Belege haben: Teillieferungen, Teilrechnungen, mehrere Auftragsbestätigungen.
 */
import { neuesteZuerst } from './belegReihenfolge';
import type { KettenDokumentTyp } from './bestellungenListe';
import type { KetteDokument } from './ketteTypen';
import type { KettenVerbindung } from './kettenLinieLogik';

export interface Fassung {
    beleg: KetteDokument;
    /** Ältere Fassungen desselben Belegs, neueste zuerst. Sie zählen nirgends mit. */
    alteVersionen: KetteDokument[];
    /** Neuere Fassungen, die einzeln abgelegt sind, während diese hier noch offen ist. */
    neuereAbgelegt: KetteDokument[];
}

export interface Fassungen {
    /** Was zählt, neueste zuerst. */
    geltend: Fassung[];
    /** Alle Fassungen abgelegt, während andere Belege dieser Art noch offen sind. Zählen nicht. */
    abgelegt: Fassung[];
}

/** Davon schickt der Lieferant geänderte Fassungen. Jeder Lieferschein und jede Rechnung steht für sich. */
const MIT_FASSUNGEN: ReadonlySet<KettenDokumentTyp> = new Set(['ANGEBOT', 'AUFTRAGSBESTAETIGUNG']);

const nummerOhneSchreibweise = (dok: KetteDokument) => (dok.dokumentNummer ?? '').replace(/\s/g, '').toLocaleLowerCase('de-DE');

/**
 * Die einzige Stelle, die entscheidet, welche Fassung welche ersetzt: Gleiche Nummer heißt geänderte
 * Fassung, nur die neueste gilt. Verschiedene Nummern gelten nebeneinander. Erst nach Nummer
 * zusammenfassen, dann nach Ablage schauen: Die alte Fassung ist oft schon abgelegt, wenn die neue kommt.
 *
 * Zwei Belege mit gleicher Nummer gibt es bisher selten: E-Mail-Eingang und Import überspringen
 * den zweiten noch als Doppel (#640).
 */
export function fassungen(dokumente: readonly KetteDokument[], typ: KettenDokumentTyp): Fassungen {
    const sortiert = neuesteZuerst(dokumente.filter(d => d.typ === typ));
    if (!MIT_FASSUNGEN.has(typ)) return { geltend: sortiert.map(beleg => ({ beleg, alteVersionen: [], neuereAbgelegt: [] })), abgelegt: [] };

    const gruppen = new Map<string, KetteDokument[]>();
    for (const beleg of sortiert) {
        const schluessel = nummerOhneSchreibweise(beleg) || `ohne Nummer ${beleg.id}`;
        gruppen.set(schluessel, [...(gruppen.get(schluessel) ?? []), beleg]);
    }
    const ungeordnet = [...gruppen.values()].map((gruppe): Fassung => {
        const stelle = Math.max(0, gruppe.findIndex(d => !d.ausgeblendet));
        return { beleg: gruppe[stelle], alteVersionen: gruppe.slice(stelle + 1), neuereAbgelegt: gruppe.slice(0, stelle) };
    });
    // Neu ordnen: Eine abgelegte neuere Fassung macht ihre Gruppe nicht zur neuesten
    const reihenfolge = neuesteZuerst(ungeordnet.map(f => f.beleg));
    const alle = reihenfolge.map(beleg => ungeordnet.find(f => f.beleg === beleg)!);
    const offen = alle.filter(f => !f.beleg.ausgeblendet);
    return offen.length > 0 ? { geltend: offen, abgelegt: alle.filter(f => f.beleg.ausgeblendet) } : { geltend: alle, abgelegt: [] };
}

/** Alle Fassungen eines Belegs, die geltende zuerst. */
export const alleFassungen = (f: Fassung): KetteDokument[] => [f.beleg, ...f.neuereAbgelegt, ...f.alteVersionen];

/** Nur die geltenden Belege einer Art, neueste zuerst. */
export const geltendeBelege = (dokumente: readonly KetteDokument[], typ: KettenDokumentTyp): KetteDokument[] =>
    fassungen(dokumente, typ).geltend.map(f => f.beleg);

/** Alle Belege, die mit `id` direkt verbunden sind; in welche Richtung, ist egal. */
export function nachbarIds(id: number, verbindungen: readonly KettenVerbindung[] | null | undefined): Set<number> {
    return new Set((verbindungen ?? []).flatMap(v => (v.vonId === id ? [v.zuId] : v.zuId === id ? [v.vonId] : [])));
}

/** Die Rechnung, zu der eine Gutschrift gehört, soweit eine Verbindung das sagt. */
export function rechnungZuGutschrift(gutschrift: KetteDokument, dokumente: readonly KetteDokument[], verbindungen: readonly KettenVerbindung[] | null | undefined): KetteDokument | undefined {
    const nachbarn = nachbarIds(gutschrift.id, verbindungen);
    return dokumente.find(d => d.typ === 'RECHNUNG' && nachbarn.has(d.id));
}

export interface Bestellwert {
    betrag: number;
    /** „laut 2 Rechnungen, 1 Gutschrift“ */
    herkunft: string;
    /** So viele der genannten Belege haben keinen Betrag. Über 0 ist die Summe unvollständig. */
    fehlend: number;
}

/** Bruttobetrag in Cent, null ohne lesbaren Betrag. */
const cent = (dok: KetteDokument): number | null =>
    (dok.betragBrutto != null && Number.isFinite(dok.betragBrutto) ? Math.round(dok.betragBrutto * 100) : null);
const zaehle = (belege: readonly KetteDokument[]) => {
    const betraege = belege.map(cent);
    return { summe: betraege.reduce<number>((s, c) => s + (c ?? 0), 0), bekannt: betraege.some(c => c !== null), fehlend: betraege.filter(c => c === null).length };
};

/**
 * Was die Bestellung kostet: alle Rechnungen zusammen minus Gutschriften, sonst die geltenden
 * Auftragsbestätigungen, sonst das neueste Angebot (mehrere sind meist Alternativen), sonst die Lieferscheine.
 */
export function bestellwert(dokumente: readonly KetteDokument[]): Bestellwert | null {
    const rechnungen = geltendeBelege(dokumente, 'RECHNUNG');
    const rechnung = zaehle(rechnungen);
    if (rechnung.bekannt) {
        // Der Server speichert Gutschriften negativ, ältere stehen noch positiv da: Beide mindern
        const gutschriften = geltendeBelege(dokumente, 'GUTSCHRIFT');
        const minderung = gutschriften.reduce((s, d) => s + Math.abs(cent(d) ?? 0), 0);
        const anzahl = gutschriften.length;
        const herkunft = anzahl === 0
            ? (rechnungen.length === 1 ? 'laut Rechnung' : `laut ${rechnungen.length} Rechnungen`)
            : `laut ${rechnungen.length === 1 ? '1 Rechnung' : `${rechnungen.length} Rechnungen`}, ${anzahl === 1 ? '1 Gutschrift' : `${anzahl} Gutschriften`}`;
        return { betrag: (rechnung.summe - minderung) / 100, herkunft, fehlend: rechnung.fehlend + zaehle(gutschriften).fehlend };
    }

    const abs = geltendeBelege(dokumente, 'AUFTRAGSBESTAETIGUNG');
    const ab = zaehle(abs);
    if (ab.bekannt) return { betrag: ab.summe / 100, herkunft: abs.length === 1 ? 'laut AB' : `laut ${abs.length} ABs`, fehlend: ab.fehlend };

    const angebote = geltendeBelege(dokumente, 'ANGEBOT');
    const stelle = angebote.findIndex(d => cent(d) !== null);
    if (stelle >= 0) {
        // Kennt das neueste keinen Betrag, gehört der gezeigte zu einem älteren Angebot: nicht als neuesten ausgeben
        const herkunft = stelle > 0 ? 'laut älterem Angebot' : angebote.length === 1 ? 'laut Angebot' : 'laut neuestem Angebot';
        return { betrag: cent(angebote[stelle])! / 100, herkunft, fehlend: stelle };
    }

    const lieferscheine = geltendeBelege(dokumente, 'LIEFERSCHEIN');
    const lieferung = zaehle(lieferscheine);
    if (!lieferung.bekannt) return null;
    return { betrag: lieferung.summe / 100, herkunft: lieferscheine.length === 1 ? 'laut Lieferschein' : `laut ${lieferscheine.length} Lieferscheinen`, fehlend: lieferung.fehlend };
}
