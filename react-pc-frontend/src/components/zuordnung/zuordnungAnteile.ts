/**
 * Aufteilung einer Lieferantenrechnung oder Gutschrift auf Projekte und Kostenstellen (prozentual
 * oder mit festen Beträgen). Gemeinsame Regeln für `ZuordnungModal` und den
 * Abschnitt „Zuordnung“ im Dialog „Dokument bearbeiten“. Der letzte Eintrag
 * bekommt immer den Rest auf 100 % bzw. auf das Netto.
 *
 * Eine Gutschrift speichert der Server mit Minus. Hier läuft sie ohne: beim Laden
 * einmal über `ohneMinus` und den Betrag des Nettos, das Minus setzt der Server beim Speichern.
 */

import { rundeAufCent } from '../../lib/dezimalZahl';
import { projektAnzeige } from '../../lib/projektAnzeige';

export type VerteilModus = 'prozent' | 'absolut';

/** Projekt oder Kostenstelle, auf das ein Anteil geht. Nummer und Kunde sind nur Anzeige. */
export interface ZuordnungsZiel {
    projektId?: number;
    /** Bauvorhaben */
    projektName?: string;
    projektAuftragsnummer?: string | null;
    projektKunde?: string | null;
    kostenstelleId?: number;
    kostenstelleName?: string;
}

export interface ProjektAnteil extends ZuordnungsZiel {
    betrag: number;
    prozentanteil: number | null;
    beschreibung: string;
    /** Über wie viele Jahre die Kosten verteilt werden (nur Kostenstellen). 1 = keine Aufteilung. */
    streckungJahre?: number;
    /** Fest vergebene Kennfarbe im Modus „Nach Positionen“ (siehe zielFarben.ts). */
    farbIndex?: number;
}

/** Zuordnung, wie sie `GET /api/bestellungen-uebersicht/zuordnungen/{id}` liefert. */
export interface GespeicherteZuordnung extends ZuordnungsZiel {
    betrag?: number;
    prozentanteil?: number | null;
    beschreibung?: string;
    streckungJahre?: number;
}

/** Beschriftung eines Ziels: Projekte als „Nummer – Bauvorhaben (Kunde)“, Kostenstellen mit Namen. */
export function zielAnzeige(ziel: ZuordnungsZiel): string {
    if (ziel.projektId != null) {
        return projektAnzeige({ auftragsnummer: ziel.projektAuftragsnummer, bauvorhaben: ziel.projektName, kunde: ziel.projektKunde })
            || `Projekt ${ziel.projektId}`;
    }
    return ziel.kostenstelleName || '–';
}

const cent = rundeAufCent;

/** Zuordnungen einer Gutschrift ohne Minus. Ältere sind schon positiv gespeichert und bleiben so. */
export function ohneMinus(zuordnungen: GespeicherteZuordnung[]): GespeicherteZuordnung[] {
    if (zuordnungen.reduce((summe, z) => summe + (z.betrag ?? 0), 0) >= 0) return zuordnungen;
    return zuordnungen.map(z => (z.betrag ? { ...z, betrag: -z.betrag } : z));
}

/** Gespeicherte Zuordnungen als Einträge; prozentuale Altdaten werden aus dem Netto neu gerechnet. */
export function anteileAusZuordnungen(zuordnungen: GespeicherteZuordnung[], netto: number): { anteile: ProjektAnteil[]; absolut: boolean } {
    const absolut = zuordnungen.some(z => z.prozentanteil == null);
    const anteile = zuordnungen.map(z => {
        const hatProzent = z.prozentanteil != null;
        const prozent: number | null = hatProzent
            ? (z.prozentanteil ?? 0)
            : (netto > 0 ? cent(((z.betrag || 0) / netto) * 100) : null);
        const betrag = hatProzent && netto > 0 ? cent(netto * (prozent ?? 0) / 100) : (z.betrag || 0);
        return {
            projektId: z.projektId,
            projektName: z.projektName,
            projektAuftragsnummer: z.projektAuftragsnummer,
            projektKunde: z.projektKunde,
            kostenstelleId: z.kostenstelleId,
            kostenstelleName: z.kostenstelleName,
            betrag,
            prozentanteil: prozent,
            beschreibung: z.beschreibung || '',
            streckungJahre: z.streckungJahre && z.streckungJahre > 1 ? z.streckungJahre : 1,
        };
    });
    return { anteile, absolut };
}

/** Rest für den letzten Eintrag (ab zwei Einträgen). */
export function restAnteil(anteile: ProjektAnteil[], netto: number): { restProzent: number; restBetrag: number } | null {
    if (anteile.length < 2) return null;
    const davor = anteile.slice(0, -1);
    return {
        restProzent: cent(100 - davor.reduce((s, a) => s + (a.prozentanteil || 0), 0)),
        restBetrag: cent(netto - davor.reduce((s, a) => s + a.betrag, 0)),
    };
}

/** Einträge mit berechnetem Rest im letzten – so werden sie angezeigt und gespeichert. */
export function mitRest(anteile: ProjektAnteil[], netto: number): ProjektAnteil[] {
    const rest = restAnteil(anteile, netto);
    if (!rest) return anteile;
    return anteile.map((a, i) => (i === anteile.length - 1 ? { ...a, prozentanteil: rest.restProzent, betrag: rest.restBetrag } : a));
}

/** Summe der (bereits mit Rest versehenen) Einträge und was zum Netto noch fehlt. */
export function zuordnungsSumme(anteile: ProjektAnteil[], netto: number): { betrag: number; prozent: number; rest: number } {
    const betrag = anteile.reduce((s, a) => s + a.betrag, 0);
    const prozent = anteile.reduce((s, a) => s + (a.prozentanteil || 0), 0);
    return { betrag: cent(betrag), prozent: cent(prozent), rest: cent(netto - betrag) };
}

/** Netto hat sich geändert: Prozente behalten ihren Anteil, feste Beträge ihren Betrag. */
export function aufNettoAnpassen(anteile: ProjektAnteil[], modus: VerteilModus, netto: number): ProjektAnteil[] {
    return anteile.map(a => (modus === 'prozent'
        ? { ...a, betrag: cent(netto * (a.prozentanteil || 0) / 100) }
        : { ...a, prozentanteil: netto > 0 ? cent((a.betrag / netto) * 100) : 0 }));
}

/** Neues Ziel anhängen: das erste bekommt 100 %, weitere 0 %. `null`, wenn es schon da ist. */
export function neuesZiel(anteile: ProjektAnteil[], ziel: ZuordnungsZiel, modus: VerteilModus, netto: number): ProjektAnteil[] | null {
    const schonDa = anteile.some(a => (ziel.projektId != null && a.projektId === ziel.projektId)
        || (ziel.kostenstelleId != null && a.kostenstelleId === ziel.kostenstelleId));
    if (schonDa) return null;
    const prozent = anteile.length === 0 ? 100 : 0;
    return [...anteile, {
        ...ziel,
        prozentanteil: prozent,
        betrag: modus === 'prozent' ? netto * prozent / 100 : 0,
        beschreibung: '',
        ...(ziel.kostenstelleId != null ? { streckungJahre: 1 } : {}),
    }];
}

/** Ein Feld eines Eintrags ändern; im jeweiligen Modus wird der andere Wert mitgerechnet. */
export function aktualisiereAnteil(a: ProjektAnteil, feld: keyof ProjektAnteil, wert: number | string, modus: VerteilModus, netto: number): ProjektAnteil {
    const neu = { ...a, [feld]: wert };
    if (modus === 'prozent' && feld === 'prozentanteil') neu.betrag = cent((netto * Number(wert)) / 100);
    if (modus === 'absolut' && feld === 'betrag') neu.prozentanteil = netto > 0 ? cent((Number(wert) / netto) * 100) : 0;
    return neu;
}

/** Daten für `POST /api/bestellungen-uebersicht/zuordnen` (bzw. `beleg-zuordnen`). */
export function anteileFuerSpeichern(anteile: ProjektAnteil[], modus: VerteilModus, netto: number) {
    return mitRest(anteile, netto).map(a => ({
        projektId: a.projektId,
        kostenstelleId: a.kostenstelleId,
        betrag: modus === 'absolut' ? a.betrag : null,
        prozentanteil: modus === 'absolut' ? null : a.prozentanteil,
        beschreibung: a.beschreibung,
        // Streckung nur bei Kostenstellen mitschicken (Projekte bleiben einmalig)
        streckungJahre: a.kostenstelleId != null ? (a.streckungJahre && a.streckungJahre > 1 ? a.streckungJahre : 1) : undefined,
    }));
}
