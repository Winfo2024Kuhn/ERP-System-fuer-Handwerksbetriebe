import { cn } from '../../lib/utils';
import { GanztagBalken, TagChip } from './EintragChips';
import { KALENDER_ARTEN } from './kalenderArten';
import { monatsWoche } from './kalenderModell';
import type { AbwesenheitBlock, DetailEintrag, Feiertag } from './kalenderTypen';
import { parseLocalDate, zeitraumText } from './kalenderZeit';

export interface MonatsWocheProps {
    tage: string[];
    monat: string;
    heute: string;
    gewaehlt: string;
    bloecke: AbwesenheitBlock[];
    /** Chips je Tag: Geburtstage, Website-Anfragen und Termine (`tagesEintraege`). */
    termine: Map<string, DetailEintrag[]>;
    feiertage: Map<string, Feiertag[]>;
    onOeffnen: (eintrag: DetailEintrag) => void;
    onTagZeigen: (datum: string) => void;
    onNeu: (datum: string) => void;
}

const ZEILE_HOEHE = '1.625rem';

/** Kopf, je Balkenspur eine Zeile, Rest für Termine. `repeat(0, …)` wäre ungültiges CSS. */
function zeilenVorlage(spuren: number): string {
    return ['auto', ...Array.from({ length: spuren }, () => ZEILE_HOEHE), '1fr'].join(' ');
}

/**
 * Eine Wochenzeile des Monatsrasters als CSS-Grid: oben die Tageszahlen,
 * darunter Abwesenheiten als durchgehende Balken über die Tage, darunter die
 * Termine je Tag. Ein Klick auf freie Fläche legt einen Termin an.
 */
export function MonatsWoche({ tage, monat, heute, gewaehlt, bloecke, termine, feiertage, onOeffnen, onTagZeigen, onNeu }: MonatsWocheProps) {
    const modell = monatsWoche(tage, bloecke, termine);
    const sichtbar = modell.segmente.filter(s => s.spur < modell.sichtbareSpuren);
    const terminZeile = modell.sichtbareSpuren + 2;
    return (
        <div
            className="grid min-h-[7.5rem] grid-cols-7 border-b border-slate-200 last:border-b-0"
            style={{ gridTemplateRows: zeilenVorlage(modell.sichtbareSpuren) }}
        >
            {tage.map((datum, spalte) => {
                const wochentag = parseLocalDate(datum).getDay();
                const gedaempft = !datum.startsWith(monat) || wochentag === 0 || wochentag === 6;
                return (
                    <div
                        key={`flaeche-${datum}`}
                        data-datum={datum}
                        aria-hidden="true"
                        onClick={() => onNeu(datum)}
                        className={cn('cursor-pointer border-r border-slate-200 transition-colors last:border-r-0 hover:bg-rose-50/40', gedaempft ? 'bg-slate-50' : 'bg-white')}
                        style={{ gridColumn: spalte + 1, gridRow: '1 / -1' }}
                    />
                );
            })}
            {modell.tage.map(({ datum }, spalte) => (
                <TagKopf key={`kopf-${datum}`} datum={datum} spalte={spalte} imMonat={datum.startsWith(monat)} heute={datum === heute}
                    gewaehlt={datum === gewaehlt} feiertage={feiertage.get(datum) ?? []} onOeffnen={onOeffnen} onTagZeigen={onTagZeigen} />
            ))}
            {sichtbar.map(s => {
                const { Icon, farbe, bezeichnung } = KALENDER_ARTEN[s.eintrag.art];
                return (
                    <GanztagBalken
                        key={s.eintrag.key}
                        text={s.eintrag.mitarbeiterName}
                        beschriftung={`${s.eintrag.mitarbeiterName}, ${bezeichnung}, ${zeitraumText(s.eintrag.von, s.eintrag.bis)}`}
                        farbe={farbe}
                        Icon={Icon}
                        beginntHier={s.beginntHier}
                        endetHier={s.endetHier}
                        onOeffnen={() => onOeffnen({ art: s.eintrag.art, block: s.eintrag })}
                        style={{ gridColumn: `${s.startSpalte + 1} / span ${s.spannweite}`, gridRow: s.spur + 2, alignSelf: 'center' }}
                    />
                );
            })}
            {modell.tage.map(({ datum, termine: liste, weitere }, spalte) => (
                <div key={`termine-${datum}`} className="pointer-events-none min-w-0 space-y-0.5 px-1 pb-1.5 pt-0.5" style={{ gridColumn: spalte + 1, gridRow: terminZeile }}>
                    {liste.map((e, i) => (
                        <div key={'termin' in e ? `t-${e.termin.id}` : `x-${i}`} className="pointer-events-auto"><TagChip eintrag={e} onOeffnen={onOeffnen} /></div>
                    ))}
                    {weitere > 0 && (
                        <button
                            type="button"
                            onClick={() => onTagZeigen(datum)}
                            title={`Alle Einträge am ${parseLocalDate(datum).toLocaleDateString('de-DE')} zeigen`}
                            className="pointer-events-auto w-full rounded px-1.5 py-0.5 text-left text-xs font-medium text-slate-500 transition-colors hover:bg-rose-100 hover:text-rose-700 focus:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500"
                        >
                            +{weitere} weitere
                        </button>
                    )}
                </div>
            ))}
        </div>
    );
}

interface TagKopfProps {
    datum: string;
    spalte: number;
    imMonat: boolean;
    heute: boolean;
    gewaehlt: boolean;
    feiertage: Feiertag[];
    onOeffnen: (eintrag: DetailEintrag) => void;
    onTagZeigen: (datum: string) => void;
}

/** Tageszahl im Kreis (heute rose, gewählt dunkel) und daneben der Feiertag. */
function TagKopf({ datum, spalte, imMonat, heute, gewaehlt, feiertage, onOeffnen, onTagZeigen }: TagKopfProps) {
    const tag = parseLocalDate(datum);
    const wochenende = tag.getDay() === 0 || tag.getDay() === 6;
    return (
        <div className="pointer-events-none flex min-w-0 items-start gap-1 px-1.5 pt-1.5 pb-1" style={{ gridColumn: spalte + 1, gridRow: 1 }}>
            <button
                type="button"
                onClick={() => onTagZeigen(datum)}
                aria-label={`${tag.toLocaleDateString('de-DE', { weekday: 'long', day: 'numeric', month: 'long' })} anzeigen`}
                aria-current={heute ? 'date' : undefined}
                className={cn(
                    'pointer-events-auto flex h-7 w-7 shrink-0 items-center justify-center rounded-full text-sm tabular-nums transition-colors',
                    'focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-1',
                    heute ? 'bg-rose-600 font-semibold text-white'
                        : gewaehlt ? 'bg-slate-900 font-semibold text-white'
                            : !imMonat ? 'text-slate-400 hover:bg-slate-200'
                                : wochenende ? 'text-slate-500 hover:bg-slate-200' : 'font-medium text-slate-800 hover:bg-slate-200',
                )}
            >
                {tag.getDate()}
            </button>
            {feiertage.map((f, i) => (
                <button
                    key={`${f.datum}-${i}`}
                    type="button"
                    data-art="feiertag"
                    onClick={() => onOeffnen({ art: 'FEIERTAG', feiertag: f })}
                    title={`${f.bezeichnung}, Feiertag`}
                    className="pointer-events-auto min-w-0 rounded px-1 pt-1 text-left text-xs font-semibold leading-tight text-rose-600 hover:bg-rose-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                >
                    {f.bezeichnung}
                </button>
            ))}
        </div>
    );
}
