/** Was Karte und Liste über die Belege einer Bestellung sagen. Reine Funktionen, beide lesen dasselbe. */
import { formatEur } from '../../lib/dezimalZahl';
import { neuesteZuerst } from './belegReihenfolge';
import type { KettenDokumentTyp } from './bestellungenListe';
import { alleFassungen, fassungen, geltendeBelege } from './geltendeBelege';
import type { KetteDokument } from './ketteTypen';
import { alsKettenTyp } from './kettenLinieLogik';

/** „1.200,00 €“. Eine Gutschrift mindert immer, auch wenn sie noch positiv gespeichert ist. */
export function belegBetrag({ typ, betragBrutto }: Pick<KetteDokument, 'typ' | 'betragBrutto'>): string | null {
    if (betragBrutto == null || !Number.isFinite(betragBrutto)) return null;
    return formatEur(typ === 'GUTSCHRIFT' ? -Math.abs(betragBrutto) : betragBrutto);
}

const SCHRITTE: { name: string; typ: KettenDokumentTyp }[] = [
    { name: 'Angebot', typ: 'ANGEBOT' },
    { name: 'Bestellt', typ: 'AUFTRAGSBESTAETIGUNG' },
    { name: 'Geliefert', typ: 'LIEFERSCHEIN' },
    { name: 'Rechnung', typ: 'RECHNUNG' },
];

export interface StufenZeile {
    dokument: KetteDokument;
    /** „+2“: so viele geltende Belege dieser Art stehen erst im aufgeklappten Teil. */
    weitere: number;
}

export interface Stufe {
    name: string;
    typ: KettenDokumentTyp;
    /** Ein Lieferschein ohne Auftragsbestätigung lässt „Bestellt“ offen, eine Gutschrift lässt „Rechnung“ offen. */
    erreicht: boolean;
    /** Höchstens zwei, damit jede Karte und Zeile gleich hoch bleibt. */
    zeilen: StufenZeile[];
}

/** Ein oder zwei Belege stehen einzeln da, ab drei nur der neueste mit der Anzahl der übrigen. */
function zeilenFuer(belege: KetteDokument[], platz: number): StufenZeile[] {
    if (belege.length === 0) return [];
    if (belege.length <= platz) return belege.map(dokument => ({ dokument, weitere: 0 }));
    return [{ dokument: belege[0], weitere: belege.length - 1 }];
}

/** Die vier Schritte einer Bestellung. Zeugnis und Sonstiges sind kein Schritt. */
export function stufen(dokumente: readonly KetteDokument[]): Stufe[] {
    return SCHRITTE.map(({ name, typ }) => {
        const belege = geltendeBelege(dokumente, typ);
        const gutschriften = typ === 'RECHNUNG' ? geltendeBelege(dokumente, 'GUTSCHRIFT') : [];
        const zeilen = gutschriften.length > 0 ? [...zeilenFuer(belege, 1), ...zeilenFuer(gutschriften, 1)] : zeilenFuer(belege, 2);
        return { name, typ, erreicht: belege.length > 0, zeilen };
    });
}

const GRUPPEN: { typen: KettenDokumentTyp[]; titel: string }[] = [
    { typen: ['ANGEBOT'], titel: 'Angebote' },
    { typen: ['AUFTRAGSBESTAETIGUNG'], titel: 'Auftragsbestätigungen' },
    { typen: ['LIEFERSCHEIN'], titel: 'Lieferscheine' },
    { typen: ['RECHNUNG'], titel: 'Rechnungen' },
    { typen: ['GUTSCHRIFT'], titel: 'Gutschriften' },
    { typen: ['WERKSTOFFZEUGNIS', 'SONSTIG'], titel: 'Sonstige Belege' },
];

/** Beschriftung des Knopfs „+2“, der die ganze Bestellung auf- und zuklappt. Eine einzelne kommt nur bei Rechnung und Gutschrift vor. */
export function weitereText(typ: KettenDokumentTyp, anzahl: number, offen = false): string {
    if (offen) return 'Bestellung zuklappen';
    if (anzahl === 1) return `1 weitere ${typ === 'GUTSCHRIFT' ? 'Gutschrift' : 'Rechnung'} anzeigen`;
    return `${anzahl} weitere ${GRUPPEN.find(g => g.typen.includes(typ))?.titel ?? 'Belege'} anzeigen`;
}

export interface BelegGruppe {
    titel: string;
    zeilen: { dokument: KetteDokument; alteVersion: boolean }[];
}

/** Alle Belege nach Art, neueste oben. Eine alte Version steht direkt unter der Fassung, die gilt. */
export function beleggruppen(dokumente: readonly KetteDokument[]): BelegGruppe[] {
    return GRUPPEN.map(({ typen, titel }) => {
        if (typen.length > 1) {
            const belege = neuesteZuerst(dokumente.filter(d => typen.includes(alsKettenTyp(d.typ))));
            return { titel, zeilen: belege.map(dokument => ({ dokument, alteVersion: false })) };
        }
        const { geltend, abgelegt } = fassungen(dokumente, typen[0]);
        return {
            titel,
            zeilen: [...geltend, ...abgelegt].flatMap(f => alleFassungen(f).map(dokument => ({ dokument, alteVersion: f.alteVersionen.includes(dokument) }))),
        };
    }).filter(g => g.zeilen.length > 0);
}

/** Wessen Artikel am meisten über die Bestellung sagen. */
const ARTIKEL_VORRANG: KettenDokumentTyp[] = ['RECHNUNG', 'AUFTRAGSBESTAETIGUNG', 'LIEFERSCHEIN', 'ANGEBOT', 'GUTSCHRIFT', 'WERKSTOFFZEUGNIS', 'SONSTIG'];

/** Der Beleg, dessen Artikel beim Aufklappen gleich dastehen. */
export function hauptBeleg(dokumente: readonly KetteDokument[]): KetteDokument | undefined {
    return ARTIKEL_VORRANG.flatMap(typ => geltendeBelege(dokumente, typ)).find(d => (d.positionenAnzahl ?? 0) > 0);
}

/**
 * So viele Artikel hat die Bestellung. Angebot, AB, Lieferscheine und Rechnungen nennen dieselben, deshalb
 * zählt die Art mit den meisten: Eine Teilrechnung nennt nur einen Teil. Angebote sind Alternativen.
 */
function artikelAnzahl(dokumente: readonly KetteDokument[]): number {
    const zaehle = (typ: KettenDokumentTyp) => {
        const belege = geltendeBelege(dokumente, typ);
        return (typ === 'ANGEBOT' ? belege.slice(0, 1) : belege).reduce((summe, d) => summe + (d.positionenAnzahl ?? 0), 0);
    };
    // Eine Gutschrift nennt dieselben Artikel noch einmal, sie zählt nur, wenn sonst nichts da ist
    return Math.max(...SCHRITTE.map(({ typ }) => zaehle(typ))) || zaehle('GUTSCHRIFT');
}

/** „2 Belege, 4 Artikel“ auf dem Aufklapp-Knopf. Gezählt sind alle Belege, auch alte Versionen. */
export function aufklappText(dokumente: readonly KetteDokument[]): string {
    const belege = dokumente.length === 1 ? '1 Beleg' : `${dokumente.length} Belege`;
    const artikel = artikelAnzahl(dokumente);
    if (artikel > 0) return `${belege}, ${artikel} Artikel`;
    return dokumente.some(d => d.positionenAnzahl == null) ? 'Mehr anzeigen' : belege;
}
