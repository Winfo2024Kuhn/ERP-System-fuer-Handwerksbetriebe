import type { LieferantenkostenJahr, LieferantPerformance } from '../erfolgsanalyseTypen';
import { BALKEN_ROSE } from './diagrammGrundlagen';

const ANZAHL_IN_GRAFIK = 10;

export interface ZusatzLieferant extends LieferantPerformance {
    rang: number;
}

/** „Lieferantenkosten (Historie)“: Bestellungen als Balken, Kosten als Linie, älteste Jahre zuerst. */
export function baueLieferantenJahreDaten(jahre: LieferantenkostenJahr[]) {
    if (jahre.length === 0) return null;
    const sorted = [...jahre].sort((a, b) => a.jahr - b.jahr);
    return {
        labels: sorted.map(d => d.jahr.toString()),
        datasets: [
            {
                type: 'bar' as const,
                label: 'Bestellungen',
                data: sorted.map(d => d.bestellungen),
                backgroundColor: 'rgba(148, 163, 184, 0.5)',
                borderColor: 'rgba(148, 163, 184, 1)',
                borderWidth: 1,
                yAxisID: 'y1',
                order: 2,
            },
            {
                type: 'line' as const,
                label: 'Kosten (Netto €)',
                data: sorted.map(d => d.netto),
                borderColor: 'rgba(225, 29, 72, 1)',
                backgroundColor: 'rgba(225, 29, 72, 0.1)',
                fill: true,
                tension: 0.3,
                yAxisID: 'y',
                order: 1,
            },
        ],
    };
}

/**
 * Ein aus der Detail-Liste gewählter Lieferant kommt nur dann als Extra-Balken dazu,
 * wenn er nicht ohnehin schon unter den Top 10 steht. `rang` zählt ab 1.
 */
export function findeZusatzLieferant(lieferanten: LieferantPerformance[], rang: number | null): ZusatzLieferant | null {
    if (rang === null || rang <= ANZAHL_IN_GRAFIK) return null;
    const treffer = lieferanten[rang - 1];
    return treffer ? { ...treffer, rang } : null;
}

/** „Top 10 Lieferanten“, optional mit einem weiteren Lieferanten als eigenem Balken. */
export function baueTopLieferantenDaten(lieferanten: LieferantPerformance[], zusatz: ZusatzLieferant | null) {
    if (lieferanten.length === 0) return null;
    const top10 = lieferanten.slice(0, ANZAHL_IN_GRAFIK);
    const namen = top10.map(d => d.name);
    const kosten = top10.map<number | null>(d => d.netto);
    const label = 'Gesamtkosten (Netto €)';
    if (!zusatz) return { labels: namen, datasets: [{ label, data: kosten, ...BALKEN_ROSE }] };

    // Eigener Datensatz statt nur andere Farbe: So erklärt die Legende den Balken,
    // und die Information hängt nicht allein am Farbton.
    return {
        labels: [...namen, zusatz.name],
        datasets: [
            { label, data: [...kosten, null], ...BALKEN_ROSE },
            {
                label: `${zusatz.name} (Platz ${zusatz.rang})`,
                data: [...top10.map<number | null>(() => null), zusatz.netto],
                backgroundColor: 'rgba(71, 85, 105, 0.85)',
                borderColor: 'rgba(30, 41, 59, 1)',
                borderWidth: 2,
            },
        ],
    };
}
