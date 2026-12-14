import { HintergrundInfo } from '../../components/ui/info-button';
import { cn } from '../../lib/utils';
import { ART_REIHENFOLGE, KALENDER_ARTEN, type KalenderArt } from './kalenderArten';

interface KalenderLegendeProps {
    ausgeblendet: ReadonlySet<KalenderArt>;
    onUmschalten: (art: KalenderArt) => void;
}

/**
 * Legende und Filter in einem: Jede Art ist ein Schalter. Ein Klick blendet
 * sie aus oder ein; ausgeblendete Arten sind durchgestrichen und blass.
 */
export function KalenderLegende({ ausgeblendet, onUmschalten }: KalenderLegendeProps) {
    return (
        <div className="flex flex-wrap items-center gap-1.5" role="group" aria-label="Legende und Filter">
            <span className="mr-1 inline-flex items-center gap-0.5 text-xs font-semibold uppercase tracking-wide text-slate-500">
                Legende
                <HintergrundInfo
                    titel="Legende"
                    hintergrund="Urlaub, Krankheit, Fortbildung und Zeitausgleich kommen aus der Zeiterfassung, Feiertage aus dem eingestellten Bundesland. Darf jemand den Grund einer Krankheit nicht sehen, steht dort nur ‚Abwesend‘."
                    wirkung="Ein Klick auf eine Art blendet sie im Kalender aus oder ein. Das merkt sich nur dieser Browser; an den Einträgen selbst ändert sich nichts."
                />
            </span>
            {ART_REIHENFOLGE.map(art => {
                const { bezeichnung, farbe, Icon } = KALENDER_ARTEN[art];
                const an = !ausgeblendet.has(art);
                return (
                    <button
                        key={art}
                        type="button"
                        aria-pressed={an}
                        title={`${bezeichnung} ${an ? 'ausblenden' : 'einblenden'}`}
                        onClick={() => onUmschalten(art)}
                        className={cn(
                            'inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-xs font-medium transition-colors',
                            'focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                            an
                                ? 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
                                : 'border-dashed border-slate-300 bg-slate-50 text-slate-400 line-through hover:bg-slate-100',
                        )}
                    >
                        <span
                            aria-hidden="true"
                            className="h-2.5 w-2.5 shrink-0 rounded-full border-2"
                            style={{ borderColor: farbe, backgroundColor: an ? farbe : 'transparent' }}
                        />
                        <Icon aria-hidden="true" className="h-3.5 w-3.5 shrink-0" style={an ? { color: farbe } : undefined} />
                        {bezeichnung}
                    </button>
                );
            })}
        </div>
    );
}
