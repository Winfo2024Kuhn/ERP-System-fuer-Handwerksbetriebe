import { monatsName } from '../../lib/datum';
import { gewinnJeMonat } from './erfolgsRechnung';
import type { MonatsumsatzDto } from './erfolgsanalyseTypen';

export interface VerlaufLinie {
    label: string;
    data: (number | null)[];
    borderColor: string;
    backgroundColor: string;
    fill: boolean;
    tension: number;
    borderWidth?: number;
    borderDash?: number[];
}

export interface VerlaufDaten {
    labels: string[];
    datasets: VerlaufLinie[];
    /** false, wenn die Lohnzahlen nicht sichtbar sind und die Gewinn-Linie fehlt. */
    mitGewinn: boolean;
}

/**
 * Daten für „Entwicklung: Umsatz & Gewinn“ (Chart.js-Linien), nach Monat sortiert.
 * Monate nach `letzterMonat` (im laufenden Jahr noch nicht gelaufen) bekommen keinen Gewinn.
 */
export function baueVerlaufDaten(monatsUmsaetze: MonatsumsatzDto[], letzterMonat = 12): VerlaufDaten | null {
    if (monatsUmsaetze.length === 0) return null;

    const monate = [...monatsUmsaetze].sort((a, b) => a.monat - b.monat);
    const gewinne = gewinnJeMonat(monate, letzterMonat);
    const mitGewinn = gewinne.some(g => g !== null);

    const datasets: VerlaufLinie[] = [
        {
            label: 'Umsatz netto dieses Jahr',
            data: monate.map(m => m.diesesJahr || 0),
            borderColor: 'rgba(225, 29, 72, 1)',
            backgroundColor: 'rgba(225, 29, 72, 0.1)',
            fill: true,
            tension: 0.3,
        },
        {
            label: 'Umsatz netto letztes Jahr',
            data: monate.map(m => m.letztesJahr || 0),
            borderColor: 'rgba(148, 163, 184, 1)',
            backgroundColor: 'rgba(148, 163, 184, 0.1)',
            fill: true,
            tension: 0.3,
        },
    ];
    if (mitGewinn) {
        datasets.push({
            label: 'Gewinn',
            data: gewinne,
            borderColor: 'rgba(5, 150, 105, 1)',
            backgroundColor: 'rgba(5, 150, 105, 0.1)',
            fill: false,
            tension: 0.3,
            borderWidth: 3,
        });
    }
    datasets.push({
        label: 'Einkauf',
        data: monate.map(m => m.lieferantenkosten || 0),
        borderColor: 'rgba(217, 119, 6, 1)',
        backgroundColor: 'rgba(217, 119, 6, 0.1)',
        fill: false,
        tension: 0.3,
        borderDash: [5, 5],
    });

    return { labels: monate.map(m => monatsName(m.monat)), datasets, mitGewinn };
}
