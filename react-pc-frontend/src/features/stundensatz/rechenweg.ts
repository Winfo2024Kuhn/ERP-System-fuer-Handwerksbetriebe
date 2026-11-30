import { monatJahrText } from '../bwa/bwaFormat';
import type { StundensatzErgebnis } from './stundensatzTypen';

const runde = (wert: number) => Math.round(wert * 100) / 100;

export interface AbteilungSatz {
    abteilungId: number;
    name: string;
    aufschlag: number;
    endsatz: number;
}

export interface Rechenweg {
    lohn: number;
    laufend: number;
    zusatz: number;
    kostenImJahr: number;
    stunden: number;
    selbstkosten: number;
    wagnisProzent: number;
    wagnis: number;
    gewinnProzent: number;
    gewinn: number;
    verkaufspreis: number;
    abteilungen: AbteilungSatz[];
}

/**
 * Rechenweg für Schritt 5. Die Stundensätze kommen vom Server, nur die
 * Summe der Kosten und der Endsatz je Abteilung entstehen hier zur Anzeige.
 */
export function rechenweg(e: StundensatzErgebnis): Rechenweg {
    return {
        lohn: e.lohnsummeGesamt,
        laufend: e.gemeinkostenGesamt,
        zusatz: e.zusatzkostenGesamt,
        kostenImJahr: runde(e.lohnsummeGesamt + e.gemeinkostenGesamt + e.zusatzkostenGesamt),
        stunden: e.verkaeuflicheStundenGesamt,
        selbstkosten: e.selbstkostenProStunde,
        wagnisProzent: e.einstellungen.wagnisProzent,
        wagnis: e.wagnisEuroProStunde,
        gewinnProzent: e.einstellungen.gewinnProzent,
        gewinn: e.gewinnEuroProStunde,
        verkaufspreis: e.verkaufspreisProStunde,
        abteilungen: e.abteilungen.map(a => ({
            abteilungId: a.abteilungId,
            name: a.name,
            aufschlag: a.aufschlagEuro,
            endsatz: runde(e.verkaufspreisProStunde + a.aufschlagEuro),
        })),
    };
}

/** Warum „Auf alle Arbeitsgänge übernehmen“ gerade nicht geht; `null` = frei. */
export function uebernehmenSperrgrund(e: StundensatzErgebnis): string | null {
    if (e.verkaeuflicheStundenGesamt <= 0) {
        return `Es gibt noch keine verkaufbaren Stunden für ${e.jahr}. Bitte zuerst Arbeitszeiten hinterlegen.`;
    }
    const imMinus = rechenweg(e).abteilungen.filter(a => a.endsatz <= 0).map(a => a.name);
    if (imMinus.length > 0) {
        return `Der Abschlag bei ${imMinus.join(', ')} ist so groß wie der Stundensatz. Bitte in Schritt 4 verringern.`;
    }
    return null;
}

/** Satz zur Herkunft der laufenden Kosten (Statuskarte in Schritt 2). */
export function kostenQuelleText(e: StundensatzErgebnis): string {
    const stand = e.bwaStand;
    if (e.gemeinkostenQuelle !== 'BWA' || !stand) {
        return `Für ${e.jahr} liegt noch keine BWA vor. Die Kosten kommen aus den Belegen im Programm.`;
    }
    const liste = `Aus der Summen- und Saldenliste ${monatJahrText(stand.monat, stand.jahr)}`;
    return stand.hochgerechnet
        ? `${liste}, aufs Jahr hochgerechnet (× 12/${stand.anzahlMonate}).`
        : `${liste}, ganzes Jahr.`;
}
