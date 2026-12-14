import { useMemo } from 'react';
import { cn } from '../../lib/utils';
import { GanztagBalken } from './EintragChips';
import { KALENDER_ARTEN } from './kalenderArten';
import { ganztagsEintraege, segmenteDerWoche, terminDetail, termineJeTag, zeitTermine, type KalenderInhalt } from './kalenderModell';
import type { DetailEintrag } from './kalenderTypen';
import { parseLocalDate } from './kalenderZeit';
import { ZeitRaster } from './ZeitRaster';

interface ZeitAnsichtProps {
    /** Sieben Tage (Woche) oder einer (Tag). */
    tage: string[];
    heute: string;
    inhalt: KalenderInhalt;
    onOeffnen: (eintrag: DetailEintrag) => void;
    onTagZeigen: (datum: string) => void;
    onNeu: (datum: string) => void;
}

/**
 * Woche und Tag: oben die Tage, darunter eine Leiste mit allem Ganztägigen
 * (Abwesenheiten als durchgehende Balken, Feiertage, ganztägige Termine),
 * darunter das Stundenraster mit den Terminen.
 */
export function ZeitAnsicht({ tage, heute, inhalt, onOeffnen, onTagZeigen, onNeu }: ZeitAnsichtProps) {
    const segmente = useMemo(() => segmenteDerWoche(ganztagsEintraege(inhalt), tage), [inhalt, tage]);
    const termine = useMemo(() => termineJeTag(zeitTermine(inhalt.termine)), [inhalt.termine]);
    const spalten = `4rem repeat(${tage.length}, minmax(0, 1fr))`;
    const woche = tage.length > 1;

    return (
        <section aria-label={woche ? 'Wochenansicht' : 'Tagesansicht'} className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
            {woche && (
                <div className="grid border-b border-slate-200 bg-slate-50" style={{ gridTemplateColumns: spalten }}>
                    <span />
                    {tage.map(datum => <TagSpaltenKopf key={datum} datum={datum} heute={datum === heute} onTagZeigen={onTagZeigen} />)}
                </div>
            )}
            {segmente.length > 0 && (
                <div className="grid border-b border-slate-200" style={{ gridTemplateColumns: spalten }}>
                    <span className="self-center pr-2 text-right text-xs font-medium text-slate-500">Ganztägig</span>
                    <div className="grid gap-y-1 py-1.5" style={{ gridColumn: `2 / span ${tage.length}`, gridTemplateColumns: `repeat(${tage.length}, minmax(0, 1fr))` }}>
                        {segmente.map(s => (
                            <GanztagBalken
                                key={s.eintrag.key}
                                text={s.eintrag.text}
                                beschriftung={s.eintrag.beschriftung}
                                farbe={s.eintrag.farbe}
                                Icon={KALENDER_ARTEN[s.eintrag.detail.art].Icon}
                                beginntHier={s.beginntHier}
                                endetHier={s.endetHier}
                                erledigt={s.eintrag.erledigt}
                                onOeffnen={() => onOeffnen(s.eintrag.detail)}
                                style={{ gridColumn: `${s.startSpalte + 1} / span ${s.spannweite}`, gridRow: s.spur + 1 }}
                            />
                        ))}
                    </div>
                </div>
            )}
            <div className="py-2">
                <ZeitRaster tage={tage} heute={heute} termine={termine} onTermin={termin => onOeffnen(terminDetail(termin))} onNeu={onNeu} />
            </div>
        </section>
    );
}

function TagSpaltenKopf({ datum, heute, onTagZeigen }: { datum: string; heute: boolean; onTagZeigen: (datum: string) => void }) {
    const tag = parseLocalDate(datum);
    const wochenende = tag.getDay() === 0 || tag.getDay() === 6;
    return (
        <button
            type="button"
            onClick={() => onTagZeigen(datum)}
            aria-label={`${tag.toLocaleDateString('de-DE', { weekday: 'long', day: 'numeric', month: 'long' })} anzeigen`}
            aria-current={heute ? 'date' : undefined}
            className="flex flex-col items-center gap-0.5 border-l border-slate-200 py-2 transition-colors hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500"
        >
            <span className={cn('text-xs font-semibold uppercase tracking-wide', wochenende ? 'text-slate-400' : 'text-slate-500')}>
                {tag.toLocaleDateString('de-DE', { weekday: 'short' }).replace('.', '')}
            </span>
            <span className={cn('flex h-8 w-8 items-center justify-center rounded-full text-base tabular-nums',
                heute ? 'bg-rose-600 font-semibold text-white' : wochenende ? 'text-slate-500' : 'font-medium text-slate-900')}>
                {tag.getDate()}
            </span>
        </button>
    );
}
