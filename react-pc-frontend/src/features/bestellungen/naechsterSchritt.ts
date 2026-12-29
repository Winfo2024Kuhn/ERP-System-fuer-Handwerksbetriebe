/**
 * Was auf der Karte unter „Nächster Schritt“ steht und welcher Knopf dazu gehört.
 * Reine Funktion, damit jeder Fall einzeln geprüft werden kann.
 */
import { formatDatum, isoDatum } from '../../lib/datum';
import { alterText, istAlt, letzteBewegung } from './bestellungenListe';
import { neuesteZuerst } from './belegReihenfolge';
import { ABSCHLUSS_TEXT, istZurueckholbar, type DokumentenKette, type KartenOrt, type KetteDokument } from './ketteTypen';
import { anzahlOffeneRechnungen } from './rechnungsLeisteLogik';
import { uebereinstimmungen, type RechnungsVorschlag } from './rechnungsVorschlag';

/** Der eine Hauptknopf der Karte. */
export type HauptAktion = 'rechnung-zuordnen' | 'rechnung-suchen' | 'projekt-zuordnen' | 'angebot-ansehen' | 'zurueckholen';

export interface NaechsterSchritt {
    art: 'rechnung-gefunden' | 'warten' | 'ueberfaellig' | 'zuordnen' | 'angebot' | 'abschluss';
    ton: 'neutral' | 'achtung' | 'gut';
    titel: string;
    detail: string;
    aktion: HauptAktion | null;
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
        art: 'rechnung-gefunden', ton: pruefen ? 'achtung' : 'gut', titel: 'Rechnung gefunden',
        detail: teile.filter(Boolean).join(' '), aktion: 'rechnung-zuordnen', pruefen,
    };
}

/** Der nächste kommende Liefertermin, sonst der letzte vergangene. */
function lieferterminText(dokumente: KetteDokument[], heute: Date): string {
    const termine = dokumente.map(d => d.liefertermin?.slice(0, 10)).filter((t): t is string => Boolean(formatDatum(t))).sort();
    const kommend = termine.find(t => t >= isoDatum(heute));
    if (kommend) return `Lieferung am ${formatDatum(kommend)}`;
    return termine.length > 0 ? `Lieferung war am ${formatDatum(termine[termine.length - 1])} geplant` : 'Lieferung steht aus';
}

function bestellt(kette: DokumentenKette, heute: Date): NaechsterSchritt {
    if (kette.rechnungsVorschlag) return rechnungGefunden(kette.rechnungsVorschlag);
    const lieferschein = neuesteZuerst(kette.dokumente.filter(d => d.typ === 'LIEFERSCHEIN'))[0];
    const detail = lieferschein ? 'Die Rechnung fehlt noch.' : 'Lieferschein und Rechnung fehlen noch.';
    if (istAlt(kette, heute)) {
        return { art: 'ueberfaellig', ton: 'achtung', titel: `Seit ${alterText(letzteBewegung(kette), heute)} keine Rechnung`, detail, aktion: 'rechnung-suchen' };
    }
    const geliefertAm = formatDatum(lieferschein?.dokumentDatum);
    const titel = !lieferschein ? lieferterminText(kette.dokumente, heute) : geliefertAm ? `Geliefert am ${geliefertAm}` : 'Geliefert';
    return { art: 'warten', ton: 'neutral', titel, detail, aktion: 'rechnung-suchen' };
}

function angebot(kette: DokumentenKette): NaechsterSchritt {
    const neuestes = neuestesAngebot(kette);
    const vom = formatDatum(neuestes?.dokumentDatum);
    return {
        art: 'angebot', ton: 'neutral', titel: 'Noch nicht bestellt', detail: vom ? `Angebot vom ${vom}` : 'Eine Auftragsbestätigung fehlt noch.',
        aktion: neuestes?.pdfUrl ? 'angebot-ansehen' : null,
    };
}

/** Das Angebot, das der Knopf „Angebot ansehen“ öffnet. */
export function neuestesAngebot(kette: DokumentenKette): KetteDokument | undefined {
    const sortiert = neuesteZuerst(kette.dokumente);
    return sortiert.find(d => d.typ === 'ANGEBOT') ?? sortiert[0];
}

function zuordnen(kette: DokumentenKette): NaechsterSchritt {
    const rechnungen = kette.dokumente.filter(d => d.typ === 'RECHNUNG');
    const offen = anzahlOffeneRechnungen(kette.dokumente);
    const basis = { art: 'zuordnen', ton: 'achtung', aktion: 'projekt-zuordnen' } as const;
    if (rechnungen.length > 1) {
        return { ...basis, titel: 'Rechnungen Projekten zuordnen', detail: `${offen} von ${rechnungen.length} Rechnungen ${offen === 1 ? 'ist' : 'sind'} noch offen.` };
    }
    if (rechnungen.length === 0) return { ...basis, titel: 'Kosten einem Projekt zuordnen', detail: 'Zu diesen Belegen fehlt noch ein Projekt.' };
    return { ...basis, titel: 'Rechnung einem Projekt zuordnen', detail: `${rechnungen[0].dokumentNummer || rechnungen[0].dateiname} ist noch offen.` };
}

function abschluss(kette: DokumentenKette): NaechsterSchritt {
    const texte = (kette.abschluesse ?? []).map(a => ABSCHLUSS_TEXT[a]).filter(Boolean);
    const titel = texte.map((t, i) => (i === 0 ? t : t.toLocaleLowerCase('de-DE'))).join(' und ') || 'Abgeschlossen';
    const vonHand = kette.abschluesse?.includes('ABGELEGT');
    return {
        art: 'abschluss', ton: vonHand || texte.length === 0 ? 'neutral' : 'gut', titel,
        detail: vonHand ? 'Du hast diese Bestellung weggelegt.' : 'Hier ist nichts mehr zu tun.',
        aktion: istZurueckholbar(kette) ? 'zurueckholen' : null,
    };
}

export function naechsterSchritt(kette: DokumentenKette, ort: KartenOrt, heute: Date): NaechsterSchritt {
    if (ort === 'vergangene') return abschluss(kette);
    if (ort === 'zuordnen') return zuordnen(kette);
    return ort === 'angebote' ? angebot(kette) : bestellt(kette, heute);
}
