/**
 * Gemeinsame Grundlage aller Diagramme der Erfolgsanalyse. Chart.js wird beim Laden dieser Datei
 * registriert; die Diagramm-Komponenten kommen deshalb immer von hier und nie direkt aus `react-chartjs-2`.
 */
import {
    ArcElement, BarElement, CategoryScale, Chart as ChartJS, Filler, Legend, LinearScale, LineElement, PointElement, Title, Tooltip,
} from 'chart.js';

ChartJS.register(CategoryScale, LinearScale, BarElement, LineElement, PointElement, ArcElement, Title, Tooltip, Legend, Filler);

export { Bar, Chart, Doughnut, Line } from 'react-chartjs-2';

/** Farbreihe für Diagramme mit vielen Teilen (Rose, dann Slate). */
export const CHART_COLORS = [
    'rgba(225, 29, 72, 0.8)',   // rose-600
    'rgba(251, 113, 133, 0.8)', // rose-400
    'rgba(253, 164, 175, 0.8)', // rose-300
    'rgba(254, 205, 211, 0.8)', // rose-200
    'rgba(255, 228, 230, 0.8)', // rose-100
    'rgba(148, 163, 184, 0.8)', // slate-400
    'rgba(203, 213, 225, 0.8)', // slate-300
    'rgba(226, 232, 240, 0.8)', // slate-200
];

/** Balken in Rose: der aktuelle Wert. */
export const BALKEN_ROSE = {
    backgroundColor: 'rgba(225, 29, 72, 0.8)',
    borderColor: 'rgba(225, 29, 72, 1)',
    borderWidth: 1,
};

/** Balken in Slate: der Vergleichswert, meist das Vorjahr. */
export const BALKEN_SLATE = {
    backgroundColor: 'rgba(148, 163, 184, 0.8)',
    borderColor: 'rgba(148, 163, 184, 1)',
    borderWidth: 1,
};

export const BALKEN_OPTIONEN = {
    responsive: true,
    maintainAspectRatio: false,
    plugins: {
        legend: { display: false },
    },
    scales: {
        y: { beginAtZero: true },
    },
};

export const RING_OPTIONEN = {
    responsive: true,
    maintainAspectRatio: false,
    plugins: {
        legend: { position: 'right' as const },
    },
};
