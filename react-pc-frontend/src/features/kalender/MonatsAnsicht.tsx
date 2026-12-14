import { useMemo } from 'react';
import { termineJeTag, type KalenderInhalt } from './kalenderModell';
import type { DetailEintrag, Feiertag } from './kalenderTypen';
import { MonatsWoche } from './MonatsWoche';

const WOCHENTAGE = ['Mo', 'Di', 'Mi', 'Do', 'Fr', 'Sa', 'So'];

interface MonatsAnsichtProps {
    /** Alle Tage des Rasters (Montag bis Sonntag, ganze Wochen). */
    tage: string[];
    /** Angezeigter Monat als `YYYY-MM`; andere Tage sind gedämpft. */
    monat: string;
    heute: string;
    gewaehlt: string;
    inhalt: KalenderInhalt;
    onOeffnen: (eintrag: DetailEintrag) => void;
    onTagZeigen: (datum: string) => void;
    onNeu: (datum: string) => void;
}

/** Monatsraster: Wochentage oben, darunter eine Zeile je Woche. */
export function MonatsAnsicht({ tage, monat, heute, gewaehlt, inhalt, onOeffnen, onTagZeigen, onNeu }: MonatsAnsichtProps) {
    const termine = useMemo(() => termineJeTag(inhalt.termine), [inhalt.termine]);
    const feiertage = useMemo(() => {
        const karte = new Map<string, Feiertag[]>();
        for (const f of inhalt.feiertage) karte.set(f.datum, [...(karte.get(f.datum) ?? []), f]);
        return karte;
    }, [inhalt.feiertage]);
    const wochen = Array.from({ length: Math.ceil(tage.length / 7) }, (_, i) => tage.slice(i * 7, i * 7 + 7));

    return (
        <section aria-label="Monatsansicht" className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
            <div className="grid grid-cols-7 border-b border-slate-200 bg-slate-50">
                {WOCHENTAGE.map((tag, i) => (
                    <div key={tag} className={`py-2 text-center text-xs font-semibold uppercase tracking-wide ${i >= 5 ? 'text-slate-400' : 'text-slate-500'}`}>
                        {tag}
                    </div>
                ))}
            </div>
            {wochen.map(woche => (
                <MonatsWoche key={woche[0]} tage={woche} monat={monat} heute={heute} gewaehlt={gewaehlt} bloecke={inhalt.bloecke}
                    termine={termine} feiertage={feiertage} onOeffnen={onOeffnen} onTagZeigen={onTagZeigen} onNeu={onNeu} />
            ))}
        </section>
    );
}
