/** Daten der Bestellungen-Seite, wie sie `/api/bestellungen-uebersicht` und `/vergangene` liefern. */
import type { KettenVerbindung } from './kettenLinieLogik';
import type { KettenBeleg, RechnungsVorschlag } from './rechnungsVorschlag';

/** Beleg einer Bestellung. Felder mit `?` fehlen bei älteren Antworten und gelten dann als „nein“. */
export type KetteDokument = KettenBeleg;

/** Womit eine vergangene Bestellung erledigt wurde. Bezahlt und zugeordnet können zusammen auftreten. */
export type Abschluss = 'BEZAHLT' | 'ZUGEORDNET' | 'ABGELEGT';

export const ABSCHLUSS_TEXT: Record<Abschluss, string> = {
    BEZAHLT: 'Bezahlt',
    ZUGEORDNET: 'Zugeordnet',
    ABGELEGT: 'Abgelegt',
};

/** „AB 1201 ist vermutlich die neue Version von AB 1184.“ Steht an der Bestellung mit der neuen AB. */
export interface FassungsVorschlag {
    neu: KetteDokument;
    /** Kann auch in einer anderen Bestellung liegen. */
    alt: KetteDokument;
    /** Was sich in der neuen gegenüber der alten geändert hat: „gleiche Artikel“, „2 % günstiger“ */
    unterschiede: string[];
    /** Woran das Programm es erkennt: „Gleiche Bestellnummer 4711“ */
    gruende: string[];
}

export interface AufteilungsZiel {
    projektId: number | null;
    projektName: string | null;
    projektAuftragsnummer: string | null;
    projektKunde: string | null;
    kostenstelleId: number | null;
    kostenstelleName: string | null;
    /** Immer ohne Minus. */
    betrag: number;
}

export interface GutschriftOption {
    rechnung: KetteDokument;
    /** Gutschrift und Rechnung hängen schon zusammen. */
    verbunden: boolean;
    sicher: boolean;
    gruende: string[];
    art: 'POSITION' | 'GESAMT' | 'UNKLAR';
    /** Leer: Das Programm kann noch nicht aufteilen, `hinweis` sagt warum. */
    aufteilung: AufteilungsZiel[];
    hinweis: string | null;
    /** Kennung des Vorschlags. Hat sich inzwischen etwas geändert, lehnt der Server ihn ab. */
    stand: string;
}

export interface GutschriftVorschlag {
    gutschriftId: number;
    gutschriftNummer: string | null;
    /** Beste zuerst; leer = keine passende Rechnung gefunden. */
    optionen: GutschriftOption[];
}

export interface DokumentenKette {
    /** Bleibt über Aufrufe gleich: kleinste Dokument-ID der Bestellung. */
    id: string;
    lieferantId: number | null;
    lieferantName: string | null;
    dokumente: KetteDokument[];
    /** Kanten innerhalb der Kette (Nachfolger → Vorgänger), z. B. Rechnung → Lieferschein. */
    verbindungen?: KettenVerbindung[];
    /** Nur bei „Bestellt“ gefüllt: die wahrscheinlichste Rechnung. */
    rechnungsVorschlag?: RechnungsVorschlag | null;
    /** Bei „Bestellt“ und „Rechnung zuordnen“: mögliche neue Versionen, höchstens drei. */
    fassungsVorschlaege?: FassungsVorschlag[] | null;
    /** Nur bei „Rechnung zuordnen“: je offener Gutschrift, wozu sie gehören könnte. */
    gutschriftVorschlaege?: GutschriftVorschlag[] | null;
    /** Nur bei „Vergangene“ gefüllt. */
    abschluesse?: Abschluss[];
}

/** Wo eine Karte steht. Davon hängt ab, was als Nächstes zu tun ist. */
export type KartenOrt = 'angebote' | 'bestellt' | 'zuordnen' | 'vergangene';

/**
 * Bringt „Zurückholen“ etwas? Nur, wenn jemand mindestens einen Beleg von Hand abgelegt hat. Sind alle
 * Rechnungen zugeordnet, ordnet der Server die Bestellung ohnehin wieder unter „Vergangene“ ein.
 */
export function istZurueckholbar({ dokumente, abschluesse }: Pick<DokumentenKette, 'dokumente' | 'abschluesse'>): boolean {
    return dokumente.some(d => d.ausgeblendet === true) && !abschluesse?.includes('ZUGEORDNET');
}
