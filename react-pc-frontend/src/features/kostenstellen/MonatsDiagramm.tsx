import { useMemo } from 'react';
import { BarElement, CategoryScale, Chart as ChartJS, LinearScale, Tooltip, type ChartOptions } from 'chart.js';
import { Bar } from 'react-chartjs-2';
import { Card } from '../../components/ui/card';
import { formatEur } from '../../lib/dezimalZahl';
import { cn } from '../../lib/utils';
import { MONATE_KURZ, monatsName } from './zeitraum';
import type { MonatsSumme } from './auswertungApi';

ChartJS.register(CategoryScale, LinearScale, BarElement, Tooltip);

// Chart.js zeichnet auf eine Leinwand und kennt keine Tailwind-Klassen: Farben der Palette als Hex.
const ROSE_600 = '#e11d48';
const ROSE_300 = '#fda4af';
const SLATE_300 = '#cbd5e1';
const SLATE_200 = '#e2e8f0';
const SLATE_600 = '#475569';
/** Feste Breite der Euro-Achse, damit die Monats-Knöpfe genau unter ihren Balken stehen. */
const ACHSE_BREITE_PX = 88;

const achsenEuro = new Intl.NumberFormat('de-DE', { style: 'currency', currency: 'EUR', maximumFractionDigits: 0 });

interface Props {
    jahr: number;
    /** Zwölf Monate des ganzen Jahres, unabhängig vom Monatsfilter. */
    monate: MonatsSumme[];
    gewaehlterMonat: number | null;
    /** Setzt den Monatsfilter; `null` hebt ihn auf. */
    onMonat: (monat: number | null) => void;
}

/**
 * Kosten je Monat als Balkenpaare: gewähltes Jahr in Rose, Vorjahr in Slate. Ein Klick auf einen Monat
 * filtert die Seite auf diesen Monat, ein zweiter hebt den Filter auf. Die Monats-Knöpfe unter dem Diagramm
 * sind zugleich Achsenbeschriftung und die Bedienung per Tastatur; die Zahlen stehen in ihrem Namen.
 */
export function MonatsDiagramm({ jahr, monate, gewaehlterMonat, onMonat }: Props) {
    const zwoelf = useMemo(() => Array.from({ length: 12 }, (_, i) => {
        const monat = monate.find(m => m.monat === i + 1);
        return { monat: i + 1, summe: monat?.summe ?? 0, summeVorjahr: monat?.summeVorjahr ?? 0 };
    }), [monate]);

    const waehle = (monat: number) => onMonat(monat === gewaehlterMonat ? null : monat);
    const hervorgehoben = (monat: number) => gewaehlterMonat === null || gewaehlterMonat === monat;

    const daten = {
        labels: zwoelf.map(m => monatsName(m.monat)),
        datasets: [
            { label: String(jahr), data: zwoelf.map(m => m.summe), backgroundColor: zwoelf.map(m => (hervorgehoben(m.monat) ? ROSE_600 : ROSE_300)), borderRadius: 3 },
            { label: String(jahr - 1), data: zwoelf.map(m => m.summeVorjahr), backgroundColor: zwoelf.map(m => (hervorgehoben(m.monat) ? SLATE_300 : SLATE_200)), borderRadius: 3 },
        ],
    };

    const optionen: ChartOptions<'bar'> = {
        responsive: true,
        maintainAspectRatio: false,
        animation: false,
        interaction: { mode: 'index', intersect: false },
        onClick: (_ereignis, elemente) => {
            const index = elemente[0]?.index;
            if (index !== undefined) waehle(index + 1);
        },
        onHover: (ereignis, elemente) => {
            const leinwand = ereignis.native?.target;
            if (leinwand instanceof HTMLElement) leinwand.style.cursor = elemente.length > 0 ? 'pointer' : 'default';
        },
        plugins: {
            legend: { display: false },
            tooltip: { callbacks: { label: punkt => `${punkt.dataset.label ?? ''}: ${formatEur(Number(punkt.parsed.y))}` } },
        },
        scales: {
            x: { grid: { display: false }, ticks: { display: false }, border: { color: SLATE_200 } },
            y: {
                beginAtZero: true,
                afterFit: (achse) => { achse.width = ACHSE_BREITE_PX; },
                grid: { color: SLATE_200 },
                border: { display: false },
                ticks: { color: SLATE_600, maxTicksLimit: 6, callback: wert => achsenEuro.format(Number(wert)) },
            },
        },
    };

    return (
        <Card className="flex min-w-0 flex-col p-4">
            <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-1">
                <h2 className="font-semibold text-slate-900">Kosten je Monat</h2>
                <ul className="flex items-center gap-4 text-sm text-slate-700" aria-label="Legende">
                    <li className="flex items-center gap-1.5 before:block before:h-3 before:w-3 before:rounded-sm before:bg-rose-600">{jahr}</li>
                    <li className="flex items-center gap-1.5 before:block before:h-3 before:w-3 before:rounded-sm before:bg-slate-300">{jahr - 1} (Vorjahr)</li>
                </ul>
            </div>
            <p className="mt-1 text-sm text-slate-600">Ein Klick auf einen Monat zeigt nur dessen Buchungen, ein zweiter Klick wieder das ganze Jahr.</p>
            <div
                className="mt-3 h-52"
                role="img"
                aria-label={`Balkendiagramm: Kosten je Monat ${jahr} im Vergleich zu ${jahr - 1}. Die Zahlen stehen an den Monats-Knöpfen darunter.`}
            >
                <Bar data={daten} options={optionen} />
            </div>
            <div role="group" aria-label="Monat wählen" className="mt-1 grid grid-cols-12" style={{ paddingLeft: ACHSE_BREITE_PX }}>
                {zwoelf.map((m) => {
                    const name = `${monatsName(m.monat)} ${jahr}: ${formatEur(m.summe)}, Vorjahr ${formatEur(m.summeVorjahr)}`;
                    const gewaehlt = gewaehlterMonat === m.monat;
                    return (
                        <button
                            key={m.monat}
                            type="button"
                            aria-pressed={gewaehlt}
                            aria-label={name}
                            title={name}
                            onClick={() => waehle(m.monat)}
                            className={cn(
                                'mx-0.5 rounded px-0 py-1 text-center text-xs transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                                gewaehlt ? 'bg-rose-50 font-semibold text-rose-700 ring-1 ring-rose-200' : 'text-slate-700 hover:bg-slate-100',
                            )}
                        >
                            {MONATE_KURZ[m.monat - 1]}
                        </button>
                    );
                })}
            </div>
        </Card>
    );
}
