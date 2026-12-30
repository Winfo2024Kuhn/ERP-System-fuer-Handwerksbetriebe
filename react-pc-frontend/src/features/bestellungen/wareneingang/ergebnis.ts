import { rundeMenge } from './menge';
import { hinweisText, KLAERUNG_TEXT, mengeText } from './stand';
import type { Nachweis, NachweisDokument, NachweisPosition } from './wareneingangTypen';

/** Was bei einer Lieferung herauskam, in Sätzen. Reine Funktionen, ohne Oberfläche. */

/**
 * Wie viel es hätte sein sollen und wie viel da ist. Zuerst zählt der Lieferschein. Stimmt er mit der Ware
 * überein, zählt die Bestellung, aber nur, wenn die Einheit gleich und bekannt ist, was früher schon kam.
 */
function vergleich(p: NachweisPosition): { soll: number; ist: number } | null {
    if (p.angekommen === null) return null;
    if (p.lautLieferschein !== null && p.lautLieferschein !== p.angekommen) return { soll: p.lautLieferschein, ist: p.angekommen };
    if (p.bestellt === null || p.schonGeliefert === null || p.bestelltEinheit !== p.einheit) return null;
    const ist = rundeMenge(p.schonGeliefert + p.angekommen);
    return ist === p.bestellt ? null : { soll: p.bestellt, ist };
}

function mengenSatz(p: NachweisPosition, vorbei: boolean): string {
    const v = vergleich(p);
    if (!v) return `Bei ${p.bezeichnung} ${vorbei ? 'stimmte' : 'stimmt'} die Menge nicht.`;
    const unterschied = rundeMenge(Math.abs(v.soll - v.ist));
    if (v.ist > v.soll) return `${mengeText(unterschied, p.einheit).replace('\u00a0', ' ')} ${p.bezeichnung} zu viel.`;
    const soll = mengeText(v.soll, p.einheit).replace('\u00a0', ' ');
    if (v.ist === 0) return `${p.bezeichnung} ${vorbei ? 'fehlte' : 'fehlt'} ganz (${soll}).`;
    const fehlt = unterschied === 1 ? (vorbei ? 'fehlte' : 'fehlt') : (vorbei ? 'fehlten' : 'fehlen');
    return `${mengeText(unterschied, null)} von ${soll} ${p.bezeichnung} ${fehlt}.`;
}

function mangelSatz(p: NachweisPosition, vorbei: boolean): string {
    if (p.mangel === 'BESCHAEDIGT') return `${p.bezeichnung} ${vorbei ? 'war' : 'ist'} beschädigt.`;
    if (p.mangel === 'FALSCHE_WARE') return `Falsche Ware bei ${p.bezeichnung}.`;
    return mengenSatz(p, vorbei);
}

function wasNichtStimmt({ kontrolle, positionen, nurTeil }: Nachweis, vorbei: boolean): string {
    // Die Reklamation hat ihren eigenen Stand: Sie kann offen sein, obwohl die Kontrolle inzwischen passt
    if (kontrolle?.ergebnis === 'PASST') return 'Nach der Berichtigung ist kein Mangel mehr eingetragen.';
    // Ein geklärter Mangel kann neben einem offenen stehen. Solange etwas offen ist, zählt nur das
    const maengel = positionen.filter(p => (vorbei ? p.mangel !== null : p.mangelOffen));
    if (maengel.length === 1) return mangelSatz(maengel[0], vorbei);
    if (maengel.length > 1) {
        const wo = maengel.length === positionen.length ? `allen ${positionen.length}` : `${maengel.length} von ${positionen.length}`;
        return `Bei ${wo} Positionen ${vorbei ? 'stimmte' : 'stimmt'} etwas nicht.`;
    }
    if (positionen.some(p => p.mangel !== null)) return nurTeil ? 'Der offene Mangel betrifft andere Positionen.' : 'Nach der Berichtigung ist kein offener Mangel mehr eingetragen.';
    if (nurTeil && vorbei) return 'Die Positionen dieses Projekts passten, der Mangel betraf andere.';
    return nurTeil ? 'Die Positionen dieses Projekts passen, der Mangel betrifft andere.' : 'Die Werkstatt hat einen Mangel gemeldet.';
}

const zurueckgestellte = (dokumente: NachweisDokument[]) => dokumente.filter(d => d.typ === 'RECHNUNG' && d.zurueckgestellt === true);

function ohneMangel({ lieferung, positionen, bestellung, dokumente }: Nachweis): string {
    if (lieferung.stand === 'TEILLIEFERUNG') return 'Kein Mangel gemeldet. Ein Teil der Bestellung kommt noch.';
    const hinweise = positionen.filter(p => hinweisText(p.hinweis)?.wichtig).length;
    if (hinweise > 0) return `Kein Mangel gemeldet. Bei ${hinweise === 1 ? '1 Position' : `${hinweise} Positionen`} gibt es einen Hinweis.`;
    // Solange die Rechnung wartet, klänge „Alles passt“, als wäre alles erledigt
    if (zurueckgestellte(dokumente).length > 0) return 'Bei dieser Lieferung ist kein Mangel gemeldet.';
    return `Alles passt laut ${bestellung ? 'Bestellung' : 'Lieferschein'}.`;
}

/** Wie es ausging. */
function endeSatz({ kontrolle, positionen, verlauf }: Nachweis): string {
    const mehrere = positionen.filter(p => p.mangel !== null).length > 1;
    if (kontrolle?.klaerung) {
        // Bei mehreren Klärungen gilt der Ausgang nur für die letzte
        const oefter = mehrere && verlauf.filter(e => e.art === 'GEKLAERT').length > 1;
        return `${oefter ? 'Zuletzt geklärt' : 'Geklärt'}: ${KLAERUNG_TEXT[kontrolle.klaerung.ergebnis]}.`;
    }
    if (!kontrolle?.reklamation) return 'Die Reklamation wurde gelöscht.';
    // Storniert wird, wenn der letzte offene Mangel wegfällt. Was jetzt noch dasteht, war schon vorher geklärt
    if (kontrolle.reklamation.status === 'STORNIERT') return `${mehrere ? 'Die Mängel sind' : 'Der Mangel ist'} geklärt, mehr steht im Verlauf.`;
    return 'Die Reklamation ist abgeschlossen.';
}

/** Das Ergebnis der Lieferung in einem Satz, z. B. „2 von 10 Stk Rohr 60,3 fehlen. Reklamation offen.“ */
export function ergebnisSatz(nachweis: Nachweis): string {
    const { kontrolle, lieferung } = nachweis;
    if (!kontrolle) return lieferung.stand === null ? 'Nicht kontrolliert.' : 'Noch nicht kontrolliert.';
    if (lieferung.stand === 'REKLAMATION_OFFEN') return `${wasNichtStimmt(nachweis, false)} Reklamation offen.`;
    if (lieferung.stand !== 'GEKLAERT') return ohneMangel(nachweis);
    return `${wasNichtStimmt(nachweis, true)} ${endeSatz(nachweis)}`;
}

/** Zuerst offene Mängel, dann geklärte, dann Hinweise, dann was noch kommt. Der Rest passt und wird zusammengefasst. */
export function teilePositionen(positionen: NachweisPosition[]): { auffaellig: NachweisPosition[]; passend: NachweisPosition[] } {
    const rang = (p: NachweisPosition) => {
        if (p.mangel) return p.mangelOffen ? 0 : 1;
        const hinweis = hinweisText(p.hinweis);
        if (!hinweis) return 4;
        return hinweis.wichtig ? 2 : 3;
    };
    const auffaellig = positionen.filter(p => rang(p) < 4).sort((a, b) => rang(a) - rang(b));
    return { auffaellig, passend: positionen.filter(p => rang(p) === 4) };
}

/** „8 weitere Positionen passen“. Ohne Kontrolle weiß noch niemand, ob sie passen. */
export function passtText(anzahl: number, weitere: boolean, kontrolliert: boolean): string {
    const eine = anzahl === 1;
    return [anzahl, weitere && 'weitere', eine ? 'Position' : 'Positionen', kontrolliert && (eine ? 'passt' : 'passen')].filter(Boolean).join(' ');
}

const LISTE = new Intl.ListFormat('de-DE', { type: 'conjunction' });
const nennung = (rechnungen: NachweisDokument[]) => rechnungen.length === 1
    ? `Die Rechnung ${rechnungen[0].nummer || 'ohne Nummer'}`
    : `Die Rechnungen ${LISTE.format(rechnungen.map(r => r.nummer || 'ohne Nummer'))}`;

/** Was mit den Rechnungen dieser Lieferung ist und was das Klären daran ändert. Freie Rechnungen bleiben unerwähnt. */
export function rechnungsFolge(dokumente: NachweisDokument[]): { jetzt: string | null; danach: string[] } {
    const gestellt = zurueckgestellte(dokumente);
    const frei = gestellt.filter(d => d.freiNachKlaerung === true);
    const bleibt = gestellt.filter(d => d.freiNachKlaerung !== true);
    const danach: string[] = [];
    if (frei.length > 0) danach.push(`${nennung(frei)} ${frei.length === 1 ? 'wird' : 'werden'} wieder freigegeben.`);
    if (bleibt.length > 0) danach.push(`${nennung(bleibt)} ${bleibt.length === 1 ? 'bleibt' : 'bleiben'} zurückgestellt, weil noch etwas anderes offen ist.`);
    return { jetzt: gestellt.length > 0 ? `${nennung(gestellt)} ${gestellt.length === 1 ? 'ist' : 'sind'} zurückgestellt.` : null, danach };
}

/** Ob es den Knopf „Kontrolle berichtigen“ gibt. */
export const kannBerichtigen = ({ darfBearbeiten, kontrolle, positionen }: Nachweis) => darfBearbeiten && kontrolle !== null && positionen.some(p => p.id !== null);

export interface WarteGrund {
    text: string;
    /** Hängt es an einer anderen Lieferung, führt ein Link dorthin. */
    andereLieferung: number | null;
    /** Was hier zu tun ist. */
    ausweg: string | null;
}

/**
 * Warum die Rechnungen dieser Lieferung zurückgestellt sind. Ist hier selbst eine Reklamation offen, steht das schon
 * im Ergebnis, dann bleiben nur Gründe an anderen Lieferungen.
 */
export function warteGruende(nachweis: Nachweis): WarteGrund[] {
    const { lieferung, dokumente } = nachweis;
    const offen = lieferung.stand === 'REKLAMATION_OFFEN';
    const gruende = zurueckgestellte(dokumente).flatMap(d => (d.zurueckgestelltGrund ? [{ ...d.zurueckgestelltGrund, nummer: d.nummer }] : []))
        .filter(g => !offen || g.lieferungId !== lieferung.id);
    const einzeln = gruende.filter((g, i) => gruende.findIndex(a => a.text === g.text && a.lieferungId === g.lieferungId) === i);
    return einzeln.map(({ text, lieferungId, grund, nummer }) => {
        const wareFehltHier = grund === 'WARE_FEHLT' && lieferungId === lieferung.id;
        const warten = 'Kommt der Rest noch, wird die Rechnung danach von selbst frei.';
        return {
            text: einzeln.length > 1 ? `${nummer || 'Rechnung ohne Nummer'}: ${text}` : text,
            andereLieferung: lieferungId === lieferung.id ? null : lieferungId,
            ausweg: !wareFehltHier ? null : kannBerichtigen(nachweis) ? `${warten} Kommt nichts mehr, trag über „Kontrolle berichtigen“ den Mangel ein und klär ihn.` : warten,
        };
    });
}

/** Bei „Gutschrift“ wird die Rechnung ungekürzt frei. Den Betrag zieht das Programm nicht ab. */
export function gutschriftHinweis(dokumente: NachweisDokument[]): string | null {
    const frei = zurueckgestellte(dokumente).filter(d => d.freiNachKlaerung === true).length;
    if (frei === 0) return null;
    return `${frei === 1 ? 'Die Rechnung wird' : 'Die Rechnungen werden'} in voller Höhe frei. Zieh die Gutschrift beim Bezahlen selbst ab.`;
}

/** Welche Rechnungen durch eine Änderung wieder frei sind, für die Meldung danach. */
export function freigegeben(vorher: NachweisDokument[], nachher: NachweisDokument[]): string | null {
    const frei = nachher.filter(d => d.typ === 'RECHNUNG' && d.zurueckgestellt === false && vorher.some(v => v.id === d.id && v.zurueckgestellt === true));
    return frei.length === 0 ? null : `${nennung(frei)} ${frei.length === 1 ? 'ist' : 'sind'} wieder frei.`;
}
