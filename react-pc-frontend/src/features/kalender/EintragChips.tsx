import type { CSSProperties } from 'react';
import type { LucideIcon } from 'lucide-react';
import { cn } from '../../lib/utils';
import { KALENDER_ARTEN, farbFlaeche, terminAnzeigeFarbe } from './kalenderArten';
import type { Termin } from './kalenderTypen';
import { uhrzeitText } from './kalenderZeit';

const FOKUS = 'focus:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500';

/** Termin als kleiner Chip in der Monatsansicht: Farbbalken links, Uhrzeit, Titel. */
export function TerminChip({ termin, onOeffnen }: { termin: Termin; onOeffnen: (termin: Termin) => void }) {
    const farbe = terminAnzeigeFarbe(termin.farbe);
    const zeit = uhrzeitText(termin);
    return (
        <button
            type="button"
            onClick={() => onOeffnen(termin)}
            title={zeit ? `${zeit} ${termin.titel}` : termin.titel}
            data-kuerzung-erlaubt=""
            className={cn('flex w-full items-center gap-1 truncate rounded border-l-[3px] px-1.5 py-0.5 text-left text-xs text-slate-800 transition-colors hover:brightness-95', FOKUS)}
            style={{ borderLeftColor: farbe, backgroundColor: farbFlaeche(farbe) }}
        >
            {zeit && <span className="shrink-0 font-semibold tabular-nums">{termin.startZeit?.substring(0, 5)}</span>}
            <span className="truncate" data-kuerzung-erlaubt="">{termin.titel}</span>
        </button>
    );
}

interface GanztagBalkenProps {
    text: string;
    beschriftung: string;
    farbe: string;
    Icon: LucideIcon;
    /** Beginnt bzw. endet der Balken in dieser Zeile? Sonst läuft er ohne runde Ecke weiter. */
    beginntHier: boolean;
    endetHier: boolean;
    onOeffnen: () => void;
    style?: CSSProperties;
}

/**
 * Durchgehender Balken für Ganztägiges (Urlaub, Krankheit, Feiertag …). Über
 * mehrere Tage läuft er ohne Lücke; wo er in die nächste Zeile weitergeht,
 * fehlt die runde Ecke.
 */
export function GanztagBalken({ text, beschriftung, farbe, Icon, beginntHier, endetHier, onOeffnen, style }: GanztagBalkenProps) {
    return (
        <button
            type="button"
            onClick={onOeffnen}
            aria-label={beschriftung}
            title={beschriftung}
            data-kuerzung-erlaubt=""
            className={cn(
                'flex h-6 min-w-0 items-center gap-1.5 truncate px-2 text-left text-xs font-medium text-slate-800 transition-colors hover:brightness-95',
                beginntHier ? 'ml-1 rounded-l-md border-l-[3px]' : 'rounded-l-none',
                endetHier ? 'mr-1 rounded-r-md' : 'rounded-r-none',
                FOKUS,
            )}
            style={{ backgroundColor: farbFlaeche(farbe), borderLeftColor: farbe, ...style }}
        >
            <Icon aria-hidden="true" className="h-3.5 w-3.5 shrink-0" style={{ color: farbe }} />
            <span className="truncate" data-kuerzung-erlaubt="">{text}</span>
        </button>
    );
}

/** Termin im Stundenraster (Woche und Tag), Höhe und Lage setzt der Aufrufer. */
export function ZeitBlock({ termin, onOeffnen, style }: { termin: Termin; onOeffnen: (termin: Termin) => void; style: CSSProperties }) {
    const farbe = terminAnzeigeFarbe(termin.farbe);
    const Icon = KALENDER_ARTEN.TERMIN.Icon;
    return (
        <button
            type="button"
            data-termin-id={termin.id}
            onClick={() => onOeffnen(termin)}
            title={`${uhrzeitText(termin)} ${termin.titel}`}
            className={cn('absolute flex flex-col justify-start overflow-hidden rounded-md border-l-[3px] px-2 py-1 text-left transition-colors hover:brightness-95', FOKUS)}
            style={{ borderLeftColor: farbe, backgroundColor: farbFlaeche(farbe), ...style }}
        >
            <span className="block truncate text-xs font-semibold text-slate-900" data-kuerzung-erlaubt="">{termin.titel}</span>
            <span className="flex items-center gap-1 text-xs tabular-nums text-slate-600" data-kuerzung-erlaubt="">
                <Icon aria-hidden="true" className="h-3 w-3 shrink-0" style={{ color: farbe }} />
                {uhrzeitText(termin)}
            </span>
        </button>
    );
}
