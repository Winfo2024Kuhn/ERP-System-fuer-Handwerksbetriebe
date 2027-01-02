import { useState, useRef, useEffect, useMemo, type ReactNode } from 'react';
import { ZahlungszielTageEingabe } from './ZahlungszielTageEingabe';
import { Calendar, User, Hash, Building2, ChevronLeft, ChevronRight } from 'lucide-react';
import { cn } from '../../lib/utils';
import type { Umsatzsteuer } from '../../lib/umsatzsteuer';
import { FooterSummen } from './steuer/FooterSummen';
import { SkontoFuss, type SkontoFussProps } from './skonto/SkontoFuss';
import { LeistungsdatumFuss, type LeistungsdatumFussProps } from './leistung/LeistungsdatumFuss';

const MONTHS = [
    'Januar', 'Februar', 'März', 'April', 'Mai', 'Juni',
    'Juli', 'August', 'September', 'Oktober', 'November', 'Dezember'
];
const WEEKDAYS = ['Mo', 'Di', 'Mi', 'Do', 'Fr', 'Sa', 'So'];

interface SummenFooterProps {
    nettosumme: number;
    /** Umsatzsteuer des Dokuments; `null`, solange sie nicht feststeht. */
    steuer: Umsatzsteuer | null;
    /** Die Umsatzsteuer konnte nicht geladen werden. */
    steuerFehler?: boolean;
    blockCount: number;
    dokumentTypLabel: string;
    datum: string;
    kundennummer?: string;
    projektnummer?: string;
    betreff?: string;
    isLocked?: boolean;
    /** Kurz nicht bedienbar (ein PDF entsteht), sieht aber gleich aus. */
    gesperrt?: boolean;
    onDatumChange?: (value: string) => void;
    globalRabatt?: number;
    /** If true, the amounts shown are the effective rest (after deducting previous invoices) */
    istRestbetrag?: boolean;
    /** Zahlungsziel in Tagen (editierbar wenn onZahlungszielChange vorhanden). */
    zahlungsziel?: number;
    /** Errechnetes Fälligkeitsdatum als formatierter String (z.B. "25.06.2026"). */
    zahlungszielDatum?: string;
    /**
     * Wird aufgerufen, wenn der Benutzer die Zahlungsziel-Eingabe abschließt.
     * Liefert zurück, ob der Wert übernommen wurde. Fehlt = read-only.
     */
    onZahlungszielChange?: (tage: number) => Promise<boolean>;
    /** Leistungsdatum, nur bei Rechnungen, Gutschrift und Storno; fehlt = nicht anzeigen. */
    leistung?: LeistungsdatumFussProps;
    /** Skonto der Rechnung; fehlt = nicht anzeigen. */
    skonto?: SkontoFussProps;
    /** „bis 12.01.2027: 1.166,20 €“. */
    skontoVorschau?: string | null;
    /**
     * Gutschrift: Positionen werden positiv erfasst, der Server speichert die
     * Beträge aber als Minus. Der Hinweis erklärt, warum hier kein Minus steht.
     */
    istGutschrift?: boolean;
}

export function SummenFooter({ nettosumme, steuer, steuerFehler = false, blockCount, dokumentTypLabel, datum, kundennummer, projektnummer, betreff, isLocked, gesperrt = false, onDatumChange, globalRabatt, istRestbetrag, zahlungsziel, zahlungszielDatum, onZahlungszielChange, leistung, skonto, skontoVorschau, istGutschrift }: SummenFooterProps) {
    const formattedDatum = datum ? new Date(datum).toLocaleDateString('de-DE') : '–';

    // Inline calendar state (opens upward)
    const [calOpen, setCalOpen] = useState(false);
    const selectedDate = datum ? new Date(datum) : null;
    const derivedSelectedMonth = useMemo(() => {
        if (!datum) return null;
        const d = new Date(datum);
        return new Date(d.getFullYear(), d.getMonth(), 1);
    }, [datum]);
    const [curMonth, setCurMonth] = useState(() => derivedSelectedMonth ?? new Date());
    const calRef = useRef<HTMLDivElement>(null);

    useEffect(() => {
        if (derivedSelectedMonth) {
            const syncMonth = window.setTimeout(() => setCurMonth(derivedSelectedMonth), 0);
            return () => window.clearTimeout(syncMonth);
        }
    }, [derivedSelectedMonth]);

    useEffect(() => {
        const handler = (e: MouseEvent) => {
            if (calRef.current && !calRef.current.contains(e.target as Node)) setCalOpen(false);
        };
        document.addEventListener('mousedown', handler);
        return () => document.removeEventListener('mousedown', handler);
    }, []);

    const daysInMonth = new Date(curMonth.getFullYear(), curMonth.getMonth() + 1, 0).getDate();
    const firstDay = (() => { const d = new Date(curMonth.getFullYear(), curMonth.getMonth(), 1).getDay(); return d === 0 ? 6 : d - 1; })();

    const handleSelect = (day: number) => {
        const y = curMonth.getFullYear();
        const m = String(curMonth.getMonth() + 1).padStart(2, '0');
        const d = String(day).padStart(2, '0');
        onDatumChange?.(`${y}-${m}-${d}`);
        setCalOpen(false);
    };

    const isToday = (day: number) => { const t = new Date(); return day === t.getDate() && curMonth.getMonth() === t.getMonth() && curMonth.getFullYear() === t.getFullYear(); };
    const isSel = (day: number) => selectedDate ? day === selectedDate.getDate() && curMonth.getMonth() === selectedDate.getMonth() && curMonth.getFullYear() === selectedDate.getFullYear() : false;

    const canEditDatum = !isLocked && !!onDatumChange;

    return (
        <div data-testid="summenzeile" inert={gesperrt} className="bg-white border-t border-slate-200 px-4 h-9 flex items-center justify-between text-[11px] flex-shrink-0">
            {/* Left: document info + Kopfdaten */}
            <div className="flex flex-1 items-center gap-2.5 text-slate-400 min-w-0 overflow-visible">
                <span className="font-semibold text-rose-600 bg-rose-50 px-1.5 py-0.5 rounded text-[10px] flex-shrink-0">
                    {dokumentTypLabel}
                </span>
                <span className="text-slate-300">|</span>
                <div className="relative flex-shrink-0" ref={calRef}>
                    <button
                        type="button"
                        onClick={() => canEditDatum && setCalOpen(!calOpen)}
                        className={cn(
                            "flex items-center gap-1",
                            canEditDatum && "hover:text-rose-600 cursor-pointer transition-colors"
                        )}
                    >
                        <Calendar className="w-3 h-3" />
                        <span>{formattedDatum}</span>
                    </button>

                    {calOpen && (
                        <div className="absolute bottom-full left-0 mb-2 w-72 rounded-md border border-slate-200 bg-white p-3 shadow-lg z-50 animate-in fade-in-0 zoom-in-95">
                            <div className="flex items-center justify-between mb-3">
                                <div className="flex items-center gap-1">
                                    <button type="button" onClick={() => setCurMonth(new Date(curMonth.getFullYear() - 1, curMonth.getMonth(), 1))} className="p-1 rounded hover:bg-slate-100 transition-colors text-slate-400 hover:text-slate-600" title="Vorheriges Jahr">
                                        <ChevronLeft className="h-3 w-3" /><ChevronLeft className="h-3 w-3 -ml-2" />
                                    </button>
                                    <button type="button" onClick={() => setCurMonth(new Date(curMonth.getFullYear(), curMonth.getMonth() - 1, 1))} className="p-1 rounded hover:bg-slate-100 transition-colors" title="Vorheriger Monat">
                                        <ChevronLeft className="h-4 w-4" />
                                    </button>
                                </div>
                                <button type="button" onClick={() => setCurMonth(new Date())} className="font-semibold text-sm text-slate-900 hover:text-rose-600 transition-colors" title="Zum aktuellen Monat">
                                    {MONTHS[curMonth.getMonth()]} {curMonth.getFullYear()}
                                </button>
                                <div className="flex items-center gap-1">
                                    <button type="button" onClick={() => setCurMonth(new Date(curMonth.getFullYear(), curMonth.getMonth() + 1, 1))} className="p-1 rounded hover:bg-slate-100 transition-colors" title="Nächster Monat">
                                        <ChevronRight className="h-4 w-4" />
                                    </button>
                                    <button type="button" onClick={() => setCurMonth(new Date(curMonth.getFullYear() + 1, curMonth.getMonth(), 1))} className="p-1 rounded hover:bg-slate-100 transition-colors text-slate-400 hover:text-slate-600" title="Nächstes Jahr">
                                        <ChevronRight className="h-3 w-3" /><ChevronRight className="h-3 w-3 -ml-2" />
                                    </button>
                                </div>
                            </div>
                            <div className="grid grid-cols-7 gap-1 mb-1">
                                {WEEKDAYS.map(d => <div key={d} className="h-8 w-8 flex items-center justify-center text-xs font-medium text-slate-500">{d}</div>)}
                            </div>
                            <div className="grid grid-cols-7 gap-1">
                                {Array.from({ length: firstDay }, (_, i) => <div key={`e${i}`} className="h-8 w-8" />)}
                                {Array.from({ length: daysInMonth }, (_, i) => {
                                    const day = i + 1;
                                    return (
                                        <button key={day} type="button" onClick={() => handleSelect(day)}
                                            className={cn("h-8 w-8 rounded-full text-sm font-medium transition-colors hover:bg-rose-100 hover:text-rose-700",
                                                isToday(day) && !isSel(day) && "border border-rose-300 text-rose-600",
                                                isSel(day) && "bg-rose-600 text-white hover:bg-rose-700 hover:text-white"
                                            )}>{day}</button>
                                    );
                                })}
                            </div>
                            <div className="mt-3 pt-2 border-t border-slate-100 flex justify-end">
                                <button type="button" onClick={() => { const t = new Date(); onDatumChange?.(`${t.getFullYear()}-${String(t.getMonth()+1).padStart(2,'0')}-${String(t.getDate()).padStart(2,'0')}`); setCalOpen(false); }} className="text-xs text-rose-600 hover:text-rose-700 font-medium">Heute</button>
                            </div>
                        </div>
                    )}
                </div>
                {leistung && (
                    <>
                        <span className="text-slate-300">|</span>
                        <LeistungsdatumFuss {...leistung} />
                    </>
                )}
                {/* Vor dem Zahlungsziel: dessen „= fällig …“ steht gleich dahinter und gehört nicht zum Skonto. */}
                {skonto && (
                    <>
                        <span className="text-slate-300">|</span>
                        <SkontoFuss {...skonto} />
                    </>
                )}
                {zahlungsziel !== undefined && (
                    <>
                        <span className="text-slate-300">|</span>
                        <div className="flex items-center gap-1 flex-shrink-0">
                            <span className="text-slate-500">Zahlungsziel:</span>
                            {onZahlungszielChange ? (
                                <ZahlungszielTageEingabe
                                    tage={zahlungsziel}
                                    onUebernehmen={onZahlungszielChange}
                                    className="w-10 rounded border border-slate-200 bg-white px-1 text-center text-[11px] text-slate-700 focus:border-rose-400 focus:outline-none"
                                />
                            ) : (
                                <span className="text-slate-700">{zahlungsziel}</span>
                            )}
                            <span className="text-slate-500">Tage</span>
                        </div>
                    </>
                )}
                {/* Was nicht mehr passt, rutscht in die nächste, verdeckte Zeile: So fällt ein
                    Eintrag ganz weg, statt Zahlungsziel, Leistungsdatum oder Beträge zu verdrängen. */}
                <div data-testid="summenzeile-nebenangaben" data-kuerzung-erlaubt className="-ml-2.5 flex h-9 min-w-0 flex-1 flex-wrap content-start gap-x-2.5 overflow-hidden">
                    {/* Hält die erste Zeile offen, sonst stünde dort immer ein Eintrag, auch ein zu breiter. */}
                    <span aria-hidden="true" className="h-9 w-0" />
                    {zahlungsziel !== undefined && zahlungszielDatum && (
                        <span className="flex h-9 flex-shrink-0 items-center whitespace-nowrap text-slate-400">= fällig {zahlungszielDatum}</span>
                    )}
                    {skonto && skontoVorschau && (
                        <Nebenangabe><span className="tabular-nums">mit Skonto {skontoVorschau}</span></Nebenangabe>
                    )}
                    {kundennummer && (
                        <Nebenangabe>
                            <User className="w-3 h-3" />
                            <span>KD {kundennummer}</span>
                        </Nebenangabe>
                    )}
                    {projektnummer && (
                        <Nebenangabe>
                            <Hash className="w-3 h-3" />
                            <span>Projektnummer {projektnummer}</span>
                        </Nebenangabe>
                    )}
                    {betreff && (
                        <Nebenangabe>
                            <Building2 className="w-3 h-3 flex-shrink-0" />
                            <span className="truncate max-w-[200px]" title={betreff} data-kuerzung-erlaubt>{betreff}</span>
                        </Nebenangabe>
                    )}
                    <Nebenangabe>
                        <span>{blockCount} {blockCount === 1 ? 'Block' : 'Blöcke'}</span>
                    </Nebenangabe>
                </div>
            </div>

            {/* Right: summen */}
            <div className="ml-4 flex items-center gap-4 flex-shrink-0">
                {istGutschrift && (
                    <span
                        className="font-semibold text-amber-700 bg-amber-50 border border-amber-200 px-1.5 py-0.5 rounded text-[10px]"
                        title="Beträge hier positiv eintragen. Beim Speichern zählt die Gutschrift als Minus und mindert den offenen Betrag der Rechnung."
                    >
                        <span className="hidden 2xl:inline">Wird als Gutschrift (Minus) gebucht</span>
                        <span className="2xl:hidden">Zählt als Minus</span>
                    </span>
                )}
                <FooterSummen
                    nettosumme={nettosumme}
                    globalRabatt={globalRabatt}
                    istRestbetrag={istRestbetrag}
                    steuer={steuer}
                    steuerFehler={steuerFehler}
                />
            </div>
        </div>
    );
}

/** Eintrag mit Trennstrich davor, für Angaben, die bei wenig Platz wegfallen dürfen. */
function Nebenangabe({ children }: { children: ReactNode }) {
    return (
        <div className="flex h-9 flex-shrink-0 items-center gap-2.5 whitespace-nowrap">
            <span className="text-slate-300">|</span>
            <div className="flex items-center gap-1">{children}</div>
        </div>
    );
}
