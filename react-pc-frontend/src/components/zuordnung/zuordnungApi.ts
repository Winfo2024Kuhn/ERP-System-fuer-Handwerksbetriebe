/** Laden und Speichern der Zuordnung eines Lieferanten-Dokuments oder Kassenbelegs. */
import { apiAnfrage, leseFehlermeldung } from '../../lib/apiFehler';
import type { BelegVorschlag } from '../../types';
import { zieleAusPositionen, zielSchluessel, type DokumentPosition, type PositionsUebersicht } from './positionen';
import { freierFarbIndex } from './zielFarben';
import { anteileAusZuordnungen, anteileFuerSpeichern, ohneMinus, type ProjektAnteil, type VerteilModus } from './zuordnungAnteile';

const BASIS = '/api/bestellungen-uebersicht';

export interface Geschaeftsdaten {
    id: number;
    /** Fehlt bei Kassenbelegen. */
    dokumentTyp?: string | null;
    dokumentNummer: string | null;
    dokumentDatum: string | null;
    betragNetto: number | null;
    betragBrutto: number | null;
    lieferantName: string | null;
    /** Nur bei gescannten Belegen: Kostenstelle, die die KI vorschlägt. */
    vorschlagKostenstelle?: BelegVorschlag | null;
}

/** Was zugeordnet wird: ein Kassenbeleg oder ein Lieferanten-Dokument. */
export interface ZuordnungsGegenstand {
    id: number;
    istBeleg: boolean;
}

export interface GeladeneZuordnung {
    daten: Geschaeftsdaten | null;
    anteile: ProjektAnteil[];
    /** `null` = beim voreingestellten Modus bleiben. */
    modus: VerteilModus | 'positionen' | null;
    fehler: string[];
}

const ohneVorzeichen = (betrag: number | null) => (betrag == null ? null : Math.abs(betrag));

/** Eine Gutschrift kommt mit Minus vom Server. Ab hier rechnet der Dialog ohne. */
function alsAnzeige(daten: Geschaeftsdaten): Geschaeftsdaten {
    if (daten.dokumentTyp !== 'GUTSCHRIFT') return daten;
    return { ...daten, betragNetto: ohneVorzeichen(daten.betragNetto), betragBrutto: ohneVorzeichen(daten.betragBrutto) };
}

/** Nimmt Projekte und Kostenstellen dazu, die nur an den Positionen hängen. */
export function mitZielenDerPositionen(anteile: ProjektAnteil[], positionen: DokumentPosition[]): ProjektAnteil[] {
    const ergebnis = [...anteile];
    const vorhanden = new Set(anteile.map(zielSchluessel));
    for (const ziel of zieleAusPositionen(positionen)) {
        if (vorhanden.has(zielSchluessel(ziel))) continue;
        ergebnis.push({
            ...ziel, betrag: 0, prozentanteil: null, beschreibung: '', streckungJahre: ziel.kostenstelleId != null ? 1 : undefined,
            farbIndex: freierFarbIndex(ergebnis.map(a => a.farbIndex)),
        });
    }
    return ergebnis;
}

/** Wirft nur ohne Verbindung; was der Server ablehnt, steht in `fehler`. */
export async function ladeZuordnung({ id, istBeleg }: ZuordnungsGegenstand, positionen: Promise<PositionsUebersicht | null>): Promise<GeladeneZuordnung> {
    const [datenRes, zuordnungRes, uebersicht] = await Promise.all([
        fetch(`${BASIS}/${istBeleg ? 'belegdaten' : 'geschaeftsdaten'}/${id}`),
        fetch(`${BASIS}/${istBeleg ? 'beleg-zuordnungen' : 'zuordnungen'}/${id}`),
        positionen,
    ]);
    const ergebnis: GeladeneZuordnung = { daten: null, anteile: [], modus: null, fehler: [] };
    if (datenRes.ok) ergebnis.daten = alsAnzeige(await datenRes.json());
    else ergebnis.fehler.push(await leseFehlermeldung(datenRes, 'Die Daten konnten nicht geladen werden.'));

    if (zuordnungRes.ok) {
        const gespeichert = await zuordnungRes.json();
        const mindert = ergebnis.daten?.dokumentTyp === 'GUTSCHRIFT';
        const geladen = anteileAusZuordnungen(mindert ? ohneMinus(gespeichert) : gespeichert, ergebnis.daten?.betragNetto ?? 0);
        if (geladen.absolut) ergebnis.modus = 'absolut';
        ergebnis.anteile = geladen.anteile;
    } else if (datenRes.ok) {
        ergebnis.fehler.push(await leseFehlermeldung(zuordnungRes, 'Die gespeicherte Zuordnung konnte nicht geladen werden.'));
    }

    // Gespeicherte Aufteilung nach Positionen: gleich in diesem Modus starten und jedes Ziel
    // der Positionen auch als Ziel in der Liste zeigen. Nach dem erneuten Auslesen ebenso,
    // auch wenn keine Position ihr Ziel behalten hat.
    if (uebersicht && (uebersicht.nachPositionenAufgeteilt || (uebersicht.neuAufteilenHinweis && uebersicht.positionen.length > 0))) {
        ergebnis.modus = 'positionen';
        ergebnis.anteile = mitZielenDerPositionen(ergebnis.anteile, uebersicht.positionen);
    }
    // Kennfarben in Listenreihenfolge fest vergeben
    ergebnis.anteile = ergebnis.anteile.map((a, idx) => ({ ...a, farbIndex: idx }));
    return ergebnis;
}

export async function speichereZuordnung({ id, istBeleg }: ZuordnungsGegenstand, anteile: ProjektAnteil[], modus: VerteilModus, netto: number): Promise<void> {
    await apiAnfrage(`${BASIS}/${istBeleg ? 'beleg-zuordnen' : 'zuordnen'}`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
            ...(istBeleg ? { belegId: id } : { geschaeftsdokumentId: id }),
            projektAnteile: anteileFuerSpeichern(anteile, modus, netto),
        }),
    }, 'Die Zuordnung konnte nicht gespeichert werden.');
}
