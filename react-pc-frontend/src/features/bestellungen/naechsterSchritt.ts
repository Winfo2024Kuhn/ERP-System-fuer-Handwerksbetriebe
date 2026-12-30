/**
 * Was in Karte und Liste neben dem Hauptknopf steht und welcher Knopf dazu gehört.
 * Reine Funktion, damit jeder Fall einzeln geprüft werden kann.
 */
import { neuesteZuerst } from './belegReihenfolge';
import { alterText, istAlt, letzteBewegung } from './bestellungenListe';
import { geltendeBelege } from './geltendeBelege';
import { ABSCHLUSS_TEXT, istZurueckholbar, type DokumentenKette, type KartenOrt, type KetteDokument } from './ketteTypen';
import { istOffenerBeleg } from './belegLeisteLogik';
import { uebereinstimmungen, type RechnungsVorschlag } from './rechnungsVorschlag';

/** Der eine Hauptknopf einer Bestellung. */
export type HauptAktion = 'rechnung-zuordnen' | 'rechnung-suchen' | 'projekt-zuordnen' | 'angebot-ansehen' | 'zurueckholen';

export interface NaechsterSchritt {
    art: 'rechnung-gefunden' | 'warten' | 'ueberfaellig' | 'zuordnen' | 'angebot' | 'abschluss';
    ton: 'neutral' | 'achtung' | 'gut';
    /** Kurz, eine Zeile neben dem Hauptknopf. */
    text: string;
    aktion: HauptAktion | null;
    /** Nur bei „Rechnung gefunden“: was übereinstimmt und was dagegen spricht. */
    gruende?: string;
    /** Nur bei „Rechnung gefunden“: false = passt sicher, true = bitte prüfen. */
    pruefen?: boolean;
}

function rechnungGefunden(vorschlag: RechnungsVorschlag): NaechsterSchritt {
    const pruefen = !vorschlag.sicher || !vorschlag.eindeutig || Boolean(vorschlag.gehoertSchonZu);
    const gleich = uebereinstimmungen(vorschlag.gruende)
        .map((grund, i) => (i === 0 ? grund : grund.charAt(0).toLocaleLowerCase('de-DE') + grund.slice(1)))
        .join(', ');
    const teile = [
        vorschlag.gehoertSchonZu && `Gehört schon zu ${vorschlag.gehoertSchonZu}.`,
        !vorschlag.eindeutig && 'Eine andere Rechnung passt genauso gut.',
        gleich || 'Vergleich Betrag und Artikel, bevor du sie zuordnest.',
    ];
    return {
        art: 'rechnung-gefunden', ton: pruefen ? 'achtung' : 'gut',
        text: 'Rechnung gefunden', gruende: teile.filter(Boolean).join(' '), aktion: 'rechnung-zuordnen', pruefen,
    };
}

function bestellt(kette: DokumentenKette, heute: Date): NaechsterSchritt {
    if (kette.rechnungsVorschlag) return rechnungGefunden(kette.rechnungsVorschlag);
    if (istAlt(kette, heute)) {
        return { art: 'ueberfaellig', ton: 'achtung', text: `Fehlt seit ${alterText(letzteBewegung(kette), heute)}`, aktion: 'rechnung-suchen' };
    }
    return { art: 'warten', ton: 'neutral', text: 'Rechnung fehlt noch', aktion: 'rechnung-suchen' };
}

function angebot(kette: DokumentenKette): NaechsterSchritt {
    return { art: 'angebot', ton: 'neutral', text: 'Noch nicht bestellt', aktion: neuestesAngebot(kette)?.pdfUrl ? 'angebot-ansehen' : null };
}

/** Das Angebot, das der Knopf „Angebot ansehen“ öffnet. */
export function neuestesAngebot(kette: DokumentenKette): KetteDokument | undefined {
    return geltendeBelege(kette.dokumente, 'ANGEBOT')[0] ?? neuesteZuerst(kette.dokumente)[0];
}

function zuordnen(kette: DokumentenKette): NaechsterSchritt {
    return { art: 'zuordnen', ton: 'achtung', text: offenText(kette.dokumente), aktion: 'projekt-zuordnen' };
}

/** „RE-1 ist noch offen“, „1 von 2 Rechnungen, 1 Gutschrift offen“ */
function offenText(dokumente: readonly KetteDokument[]): string {
    const rechnungen = dokumente.filter(d => d.typ === 'RECHNUNG');
    const gutschriften = dokumente.filter(d => d.typ === 'GUTSCHRIFT');
    const offeneRechnungen = rechnungen.filter(istOffenerBeleg);
    const offeneGutschriften = gutschriften.filter(istOffenerBeleg);
    const anzahl = (offen: number, alle: number, einzahl: string, mehrzahl: string) =>
        (alle > 1 ? `${offen} von ${alle} ${mehrzahl}` : `${offen} ${offen === 1 ? einzahl : mehrzahl}`);

    if (offeneGutschriften.length === 0) {
        if (rechnungen.length > 1) return `${anzahl(offeneRechnungen.length, rechnungen.length, 'Rechnung', 'Rechnungen')} offen`;
        return rechnungen.length === 0 ? 'Ein Projekt fehlt noch' : `${rechnungen[0].dokumentNummer || 'Die Rechnung'} ist noch offen`;
    }
    if (offeneRechnungen.length === 0) {
        if (offeneGutschriften.length > 1) return `${anzahl(offeneGutschriften.length, gutschriften.length, 'Gutschrift', 'Gutschriften')} offen`;
        const { dokumentNummer } = offeneGutschriften[0];
        return dokumentNummer ? `Gutschrift ${dokumentNummer} ist noch offen` : 'Die Gutschrift ist noch offen';
    }
    // Beides offen: „offen“ nur einmal und bei den Gutschriften nur die Zahl der offenen, sonst wird die Zeile zu lang
    return `${anzahl(offeneRechnungen.length, rechnungen.length, 'Rechnung', 'Rechnungen')}, ${anzahl(offeneGutschriften.length, 1, 'Gutschrift', 'Gutschriften')} offen`;
}

function abschluss(kette: DokumentenKette): NaechsterSchritt {
    const texte = (kette.abschluesse ?? []).map(a => ABSCHLUSS_TEXT[a]).filter(Boolean);
    const text = texte.map((t, i) => (i === 0 ? t : t.toLocaleLowerCase('de-DE'))).join(' und ') || 'Abgeschlossen';
    const vonHand = kette.abschluesse?.includes('ABGELEGT');
    return {
        art: 'abschluss', ton: vonHand || texte.length === 0 ? 'neutral' : 'gut', text,
        aktion: istZurueckholbar(kette) ? 'zurueckholen' : null,
    };
}

export function naechsterSchritt(kette: DokumentenKette, ort: KartenOrt, heute: Date): NaechsterSchritt {
    if (ort === 'vergangene') return abschluss(kette);
    if (ort === 'zuordnen') return zuordnen(kette);
    return ort === 'angebote' ? angebot(kette) : bestellt(kette, heute);
}
