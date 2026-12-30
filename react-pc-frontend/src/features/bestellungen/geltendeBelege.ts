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

/** Folgt `ersetztDurchId` bis zur Fassung ohne Nachfolgerin. Der Zähler hält auch bei einem Kreis an. */
function neuesteFassung(beleg: KetteDokument, nachId: ReadonlyMap<number, KetteDokument>): { id: number; schritte: number } {
    let aktuell = beleg;
    for (let schritte = 0; ; schritte++) {
        const nachfolger = aktuell.ersetztDurchId == null ? undefined : nachId.get(aktuell.ersetztDurchId);
        if (!nachfolger || schritte >= nachId.size) return { id: aktuell.id, schritte };
        aktuell = nachfolger;
    }
}

/**
 * Die einzige Stelle, die Fassungen zusammenfasst. Welche welche ersetzt, sagt der Server in
 * `ersetztDurchId`: von selbst bei gleicher Nummer, sonst nach „Ja, neue Version“. Alles andere gilt
 * nebeneinander. Erst zusammenfassen, dann nach Ablage schauen: Die alte Fassung ist oft schon
 * abgelegt, wenn die neue kommt.
 */
export function fassungen(dokumente: readonly KetteDokument[], typ: KettenDokumentTyp): Fassungen {
    const sortiert = neuesteZuerst(dokumente.filter(d => d.typ === typ));
    if (!MIT_FASSUNGEN.has(typ)) return { geltend: sortiert.map(beleg => ({ beleg, alteVersionen: [], neuereAbgelegt: [] })), abgelegt: [] };

    const nachId = new Map(sortiert.map(d => [d.id, d]));
    const gruppen = new Map<number, { beleg: KetteDokument; schritte: number }[]>();
    for (const beleg of sortiert) {
        const { id, schritte } = neuesteFassung(beleg, nachId);
        gruppen.set(id, [...(gruppen.get(id) ?? []), { beleg, schritte }]);
    }
    const ungeordnet = [...gruppen.values()].map((mitglieder): Fassung => {
        // Die Reihenfolge der Fassungen zählt, nicht das Datum auf dem Beleg
        const gruppe = [...mitglieder].sort((a, b) => a.schritte - b.schritte).map(m => m.beleg);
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

/** Der Server speichert Gutschriften negativ, ältere stehen noch positiv da: Beide mindern. */
function minderung(dokumente: readonly KetteDokument[]) {
    const gutschriften = geltendeBelege(dokumente, 'GUTSCHRIFT');
    return { ...zaehle(gutschriften), summe: gutschriften.reduce((s, d) => s + Math.abs(cent(d) ?? 0), 0), anzahl: gutschriften.length };
}

/**
 * Was die Bestellung kostet: alle Rechnungen zusammen minus Gutschriften, sonst die geltenden
 * Auftragsbestätigungen, sonst das neueste Angebot (mehrere sind meist Alternativen), sonst die Lieferscheine.
 */
export function bestellwert(dokumente: readonly KetteDokument[]): Bestellwert | null {
    const rechnungen = geltendeBelege(dokumente, 'RECHNUNG');
    const rechnung = zaehle(rechnungen);
    if (rechnung.bekannt) {
        const { summe, anzahl, fehlend } = minderung(dokumente);
        const herkunft = anzahl === 0
            ? (rechnungen.length === 1 ? 'laut Rechnung' : `laut ${rechnungen.length} Rechnungen`)
            : `laut ${rechnungen.length === 1 ? '1 Rechnung' : `${rechnungen.length} Rechnungen`}, ${anzahl === 1 ? '1 Gutschrift' : `${anzahl} Gutschriften`}`;
        return { betrag: (rechnung.summe - summe) / 100, herkunft, fehlend: rechnung.fehlend + fehlend };
    }

    const ohneRechnung = bestellwertOhneRechnung(dokumente);
    if (ohneRechnung) return ohneRechnung;
    // Nur Gutschriften: Die Bestellung kostet nichts, es kommt Geld zurück
    const gut = minderung(dokumente);
    return gut.bekannt ? { betrag: -gut.summe / 100, herkunft: gut.anzahl === 1 ? 'laut Gutschrift' : `laut ${gut.anzahl} Gutschriften`, fehlend: gut.fehlend } : null;
}

function bestellwertOhneRechnung(dokumente: readonly KetteDokument[]): Bestellwert | null {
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
