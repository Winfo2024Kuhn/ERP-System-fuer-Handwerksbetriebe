import { CalendarClock, CalendarDays, ChevronLeft, ChevronRight, LayoutGrid, Loader2, Plus } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { SegmentAuswahl } from '../../components/ui/segment-auswahl';
import { MonatsSprung } from './MonatsSprung';
import { addTage, datumLang, formatLocalDate, kalenderwoche, montagDerWoche, type KalenderAnsicht } from './kalenderZeit';

const ANSICHTEN = [
    { wert: 'monat', text: 'Monat', symbol: LayoutGrid },
    { wert: 'woche', text: 'Woche', symbol: CalendarDays },
    { wert: 'tag', text: 'Tag', symbol: CalendarClock },
];

const SCHRITT: Record<KalenderAnsicht, [string, string]> = {
    monat: ['Vorheriger Monat', 'Nächster Monat'],
    woche: ['Vorherige Woche', 'Nächste Woche'],
    tag: ['Vorheriger Tag', 'Nächster Tag'],
};

function titel(ansicht: KalenderAnsicht, stichtag: Date): { haupt: string; neben?: string } {
    if (ansicht === 'tag') return { haupt: datumLang(formatLocalDate(stichtag)) };
    if (ansicht === 'monat') return { haupt: stichtag.toLocaleDateString('de-DE', { month: 'long', year: 'numeric' }) };
    const montag = montagDerWoche(stichtag);
    const sonntag = addTage(montag, 6);
    const kurz = (d: Date) => d.toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit' });
    return { haupt: `KW ${kalenderwoche(montag)}`, neben: `${kurz(montag)} – ${kurz(sonntag)}${sonntag.getFullYear()}` };
}

interface KalenderKopfProps {
    ansicht: KalenderAnsicht;
    stichtag: Date;
    laedt: boolean;
    onAnsicht: (ansicht: KalenderAnsicht) => void;
    onBlaettern: (richtung: 1 | -1) => void;
    /** Sprung über die Monatsauswahl im Titel (`monat` 0–11). */
    onSprung: (jahr: number, monat: number) => void;
    onHeute: () => void;
    onNeu: () => void;
}

/** Kopf des Kalenders: Zeitraum (Titel öffnet die Monatsauswahl), Blättern, „Heute“, Ansicht und „Neuer Termin“. */
export function KalenderKopf({ ansicht, stichtag, laedt, onAnsicht, onBlaettern, onSprung, onHeute, onNeu }: KalenderKopfProps) {
    const { haupt, neben } = titel(ansicht, stichtag);
    const [zurueck, vor] = SCHRITT[ansicht];
    const pfeil = 'flex h-9 w-9 items-center justify-center rounded-lg text-slate-600 transition-colors hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500';
    return (
        <div className="flex flex-wrap items-center gap-3">
            <div className="flex items-center gap-1">
                <button type="button" aria-label={zurueck} title={zurueck} onClick={() => onBlaettern(-1)} className={pfeil}>
                    <ChevronLeft aria-hidden="true" className="h-5 w-5" />
                </button>
                <button type="button" aria-label={vor} title={vor} onClick={() => onBlaettern(1)} className={pfeil}>
                    <ChevronRight aria-hidden="true" className="h-5 w-5" />
                </button>
            </div>
            <h2 className="min-w-0 text-xl font-semibold text-slate-900" aria-live="polite">
                <MonatsSprung stichtag={stichtag} onSprung={onSprung}>
                    <span>{haupt}</span>
                    {neben && ' '}
                    {neben && <span className="text-sm font-normal tabular-nums text-slate-500">{neben}</span>}
                </MonatsSprung>
            </h2>
            {laedt && (
                <span role="status" className="inline-flex items-center gap-1 text-xs text-slate-500">
                    <Loader2 aria-hidden="true" className="h-3.5 w-3.5 motion-safe:animate-spin" />
                    Lädt …
                </span>
            )}
            <div className="ml-auto flex flex-wrap items-center gap-2">
                <button
                    type="button"
                    onClick={onHeute}
                    className="rounded-full border border-slate-300 px-3.5 py-1.5 text-sm font-medium text-slate-700 transition-colors hover:bg-slate-100 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                >
                    Heute
                </button>
                <SegmentAuswahl optionen={ANSICHTEN} wert={ansicht} onChange={wert => onAnsicht(wert as KalenderAnsicht)} beschriftung="Ansicht" />
                <Button size="sm" onClick={onNeu} aria-label="Neuer Termin">
                    <Plus aria-hidden="true" className="mr-1.5 h-4 w-4" />
                    Termin
                </Button>
            </div>
        </div>
    );
}
