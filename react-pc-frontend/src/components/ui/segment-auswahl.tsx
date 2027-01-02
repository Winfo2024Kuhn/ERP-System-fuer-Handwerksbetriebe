import type { LucideIcon } from 'lucide-react';
import { cn } from '../../lib/utils';
import { useRadioGruppe } from './useRadioGruppe';

export interface SegmentOption {
    wert: string;
    text: string;
    /** Kleiner Zusatz unter dem Text, z. B. „kein Schlüssel“. */
    zusatz?: string;
    /** Gesperrt mit Grund (Tooltip und Screenreader-Beschreibung). */
    gesperrt?: string | null;
    /** Kleines Lucide-Symbol vor dem Text, z. B. `List` für „Liste“. */
    symbol?: LucideIcon;
    /** Nur mit `kompakt`: Bei Platzmangel wird dieser Text gekürzt, der Tooltip nennt ihn ganz. */
    kuerzbar?: boolean;
    /** Zahl hinter dem Text, z. B. „3“ oder „999+“. Sie bleibt immer ganz stehen, gekürzt wird höchstens der Text davor. */
    anzahl?: string;
}

const vollerName = (o: SegmentOption) => o.anzahl ? `${o.text} ${o.anzahl}` : o.text;

interface SegmentAuswahlProps {
    optionen: SegmentOption[];
    wert: string;
    onChange: (wert: string) => void;
    /** Name der Gruppe für Screenreader. */
    beschriftung: string;
    /** Schmale einzeilige Fassung für Leisten (kleine Schrift, kein Umbruch), z. B. über der Mail-Liste. */
    kompakt?: boolean;
    className?: string;
}

/**
 * Auswahl aus wenigen Werten (bis etwa vier) als nebeneinanderliegende
 * Segmente – statt eines Klapp-Menüs, damit alle Möglichkeiten auf einen
 * Blick zu sehen sind.
 *
 * <p>Radio-Gruppe nach WAI-ARIA: Tab erreicht nur das gewählte Segment, die
 * Pfeiltasten wandern und wählen (gesperrte werden übersprungen). Gesperrte
 * Segmente bleiben sichtbar und sagen per Tooltip, warum.</p>
 */
export function SegmentAuswahl({ optionen, wert, onChange, beschriftung, kompakt, className }: SegmentAuswahlProps) {
    const radio = useRadioGruppe(optionen, wert, onChange);

    return (
        <div role="radiogroup" aria-label={beschriftung} className={cn('inline-flex max-w-full rounded-lg',
            kompakt ? 'flex-nowrap gap-0.5 bg-slate-100 p-0.5' : 'flex-wrap gap-1 border border-slate-200 bg-white p-1', className)}>
            {optionen.map((o, index) => {
                const aktiv = o.wert === wert;
                return (
                    <button
                        key={o.wert}
                        {...radio(index)}
                        {...(o.kuerzbar && !o.gesperrt ? { title: vollerName(o) } : {})}
                        className={cn(
                            'flex flex-col justify-center rounded-md transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                            kompakt ? cn('grow items-center px-1 py-1 text-xs font-medium', o.kuerzbar ? 'min-w-0' : 'shrink-0')
                                : 'min-w-0 items-start px-3 py-1.5 max-sm:min-h-11 text-left text-sm',
                            aktiv ? cn('text-rose-700 ring-1 ring-rose-200', kompakt ? 'bg-white shadow-sm' : 'bg-rose-50 font-semibold')
                                : cn('text-slate-700', kompakt ? 'hover:bg-slate-200' : 'hover:bg-slate-50'),
                            o.gesperrt && 'cursor-not-allowed text-slate-400 hover:bg-transparent',
                        )}
                    >
                        <span className={cn('inline-flex items-center', kompakt ? 'gap-1' : 'gap-1.5', kompakt && 'max-w-full whitespace-nowrap tabular-nums')}>
                            {o.symbol && <o.symbol className="h-4 w-4 shrink-0" aria-hidden="true" />}
                            {o.kuerzbar ? <span className="truncate" data-kuerzung-erlaubt>{o.text}</span> : o.text}
                            {/* Das Leerzeichen trennt nur im Namen für Screenreader, den Abstand macht `gap`. */}
                            {o.anzahl && <>{' '}<span className="shrink-0">{o.anzahl}</span></>}
                        </span>
                        {o.zusatz && <span className="text-xs font-normal text-slate-500">{o.zusatz}</span>}
                    </button>
                );
            })}
        </div>
    );
}
