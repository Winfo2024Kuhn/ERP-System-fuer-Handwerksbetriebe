import { cn } from '../../lib/utils';
import { ZeitBlock } from './EintragChips';
import type { Termin } from './kalenderTypen';
import { anzeigeSpanne, stundenBereich, verteileUeberlappungen } from './kalenderZeit';

/** Höhe einer Stunde im Raster in Pixeln. */
export const STUNDE_PX = 60;

interface ZeitRasterProps {
    tage: string[];
    heute: string;
    /** Nur Termine mit Uhrzeit, je Tag. */
    termine: Map<string, Termin[]>;
    onTermin: (termin: Termin) => void;
    onNeu: (datum: string) => void;
}

/**
 * Stundenraster für Woche und Tag: links die Uhrzeiten, je Tag eine Spalte.
 * Normal 07–19 Uhr, bei früheren oder späteren Terminen weiter. Überschneiden
 * sich Termine, teilen sie sich die Spaltenbreite nebeneinander.
 */
export function ZeitRaster({ tage, heute, termine, onTermin, onNeu }: ZeitRasterProps) {
    const alle = tage.flatMap(t => termine.get(t) ?? []);
    const bereich = stundenBereich(alle);
    const stunden = Array.from({ length: bereich.bis - bereich.von }, (_, i) => bereich.von + i);
    const hoehe = stunden.length * STUNDE_PX;
    const proMinute = STUNDE_PX / 60;

    return (
        <div className="grid" style={{ gridTemplateColumns: `4rem repeat(${tage.length}, minmax(0, 1fr))`, height: hoehe }}>
            <div className="relative">
                {stunden.map((stunde, i) => (
                    <span key={stunde} className="absolute right-2 -translate-y-1/2 text-xs tabular-nums text-slate-400" style={{ top: i === 0 ? 8 : i * STUNDE_PX }}>
                        {`${String(stunde).padStart(2, '0')}:00`}
                    </span>
                ))}
            </div>
            {tage.map(datum => {
                const liste = termine.get(datum) ?? [];
                const plaetze = verteileUeberlappungen(liste);
                return (
                    <div
                        key={datum}
                        className={cn('relative border-l border-slate-200', datum === heute && 'bg-rose-50/40')}
                        style={{ backgroundImage: 'linear-gradient(to bottom, #e2e8f0 1px, transparent 1px)', backgroundSize: `100% ${STUNDE_PX}px` }}
                    >
                        {/* Freie Fläche legt einen Termin an. Nur für die Maus: per Tastatur gibt es „Neuer Termin“.
                            Eigene Ebene, damit die Termin-Knöpfe darüber für Screenreader sichtbar bleiben. */}
                        <div
                            data-datum={datum}
                            aria-hidden="true"
                            onClick={() => onNeu(datum)}
                            className="absolute inset-0 cursor-pointer transition-colors hover:bg-rose-50/30"
                        />
                        {liste.map(termin => {
                            const spanne = anzeigeSpanne(termin);
                            if (!spanne) return null;
                            const platz = plaetze.get(termin.id) ?? { spalte: 0, spalten: 1 };
                            return (
                                <ZeitBlock
                                    key={termin.id}
                                    termin={termin}
                                    onOeffnen={t => onTermin(t)}
                                    style={{
                                        top: (spanne.start - bereich.von * 60) * proMinute + 1,
                                        height: (spanne.ende - spanne.start) * proMinute - 2,
                                        left: `calc(${platz.spalte} * 100% / ${platz.spalten} + 2px)`,
                                        width: `calc(100% / ${platz.spalten} - 4px)`,
                                    }}
                                />
                            );
                        })}
                    </div>
                );
            })}
        </div>
    );
}
