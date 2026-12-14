import { listenZeitpunkt } from './emailCenterModel';

/**
 * Zeitpunkt rechts oben in einer Zeile der Mail-Liste, in jedem Ordner gleich:
 * oben das volle Datum („13.12.2026“), darunter die Uhrzeit („14:32“).
 */
export function ListenZeitpunkt({ iso }: { iso?: string }) {
    const { datum, uhrzeit } = listenZeitpunkt(iso);
    if (!iso || uhrzeit === null) return <span className="text-xs text-slate-500">-</span>;
    return (
        <time dateTime={iso} className="flex flex-col items-end text-right text-xs leading-4 tabular-nums whitespace-nowrap text-slate-500">
            <span>{datum}</span>
            <span>{uhrzeit}</span>
        </time>
    );
}
