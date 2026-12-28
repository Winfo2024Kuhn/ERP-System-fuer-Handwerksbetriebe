import type { ReactNode } from 'react';
import { Calculator, GraduationCap, Loader2, Plane, RefreshCw, Stethoscope } from 'lucide-react';
import { cn } from '../../lib/utils';
import type { AbwesenheitTyp, KalenderTag } from './kalenderTypen';
import type { TageZeitraum } from './tageAuswahl';

interface Props {
    x: number;
    y: number;
    tag: KalenderTag;
    zeitraum: TageZeitraum | null;
    /** Arbeitstage in der Markierung; ab zwei gilt die Buchung für mehrere Tage. */
    anzahlArbeitstage: number;
    /** Nur Admins tragen Abwesenheiten und Korrekturen ein, alle anderen sehen die Korrekturen an. */
    istAdmin: boolean;
    /** Geschäftsführer haben kein Zeitkonto, also auch keine Korrektur. */
    mitKorrektur: boolean;
    laeuft: boolean;
    onBuchen: (typ: AbwesenheitTyp, halberTag: boolean) => void;
    onKorrektur: () => void;
    onSchliessen: () => void;
}

const kurzesDatum = (iso: string) => new Date(iso).toLocaleDateString('de-DE', { day: '2-digit', month: 'short' });

function Eintrag({ symbol, farbe, onClick, children }: { symbol: ReactNode; farbe: string; onClick: () => void; children: ReactNode }) {
    return (
        <button onClick={onClick} className={cn('w-full flex items-center gap-3 px-3 py-2 text-left text-slate-700 transition-colors', farbe)}>
            {symbol}
            {children}
        </button>
    );
}

/** Menü beim Rechtsklick auf einen Tag: Abwesenheit für die Markierung buchen, Korrekturen öffnen. */
export function RechtsklickMenue(props: Props) {
    const { x, y, tag, zeitraum, anzahlArbeitstage, istAdmin, mitKorrektur, laeuft, onBuchen, onKorrektur, onSchliessen } = props;
    const mehrere = zeitraum !== null && anzahlArbeitstage > 1;
    const datum = mehrere
        ? `${kurzesDatum(zeitraum.von)} – ${kurzesDatum(zeitraum.bis)}`
        : new Date(tag.datum).toLocaleDateString('de-DE', { weekday: 'long', day: '2-digit', month: 'long' });
    const tageZusatz = mehrere ? `(${anzahlArbeitstage} Tage)` : '';

    return (
        <>
            <div className="fixed inset-0 z-40" onClick={onSchliessen} />
            <div
                className="fixed z-50 bg-white rounded-lg shadow-xl border border-slate-200 py-2 min-w-64 animate-in fade-in zoom-in-95 duration-150"
                style={{ left: x, top: y }}
            >
                <div className="px-3 py-2 border-b border-slate-100">
                    <p className="text-xs text-slate-400 uppercase tracking-wide">
                        {!istAdmin ? 'Zeitkonto' : mehrere ? 'Mehrere Tage buchen' : 'Abwesenheit buchen'}
                    </p>
                    <p className="font-semibold text-slate-800">{datum}</p>
                    {mehrere && <p className="text-xs text-rose-600 font-medium mt-0.5">{anzahlArbeitstage} Arbeitstage ausgewählt</p>}
                </div>

                {laeuft ? (
                    <div className="flex items-center justify-center py-4">
                        <Loader2 className="w-5 h-5 animate-spin text-rose-500" />
                    </div>
                ) : (
                    <div className="py-1">
                        {istAdmin && (
                            <>
                                <Eintrag symbol={<Plane className="w-4 h-4 text-green-500" />} farbe="hover:bg-green-50 hover:text-green-700" onClick={() => onBuchen('URLAUB', false)}>
                                    <span>Urlaub {mehrere ? tageZusatz : '(ganzer Tag)'}</span>
                                </Eintrag>
                                {!mehrere && (
                                    <Eintrag symbol={<Plane className="w-4 h-4 text-green-400" />} farbe="hover:bg-green-50 hover:text-green-700" onClick={() => onBuchen('URLAUB', true)}>
                                        <span>Urlaub (halber Tag)</span>
                                        <span className="ml-auto text-xs text-slate-400">50%</span>
                                    </Eintrag>
                                )}
                                <div className="border-t border-slate-100 my-1" />
                                <Eintrag symbol={<Stethoscope className="w-4 h-4 text-red-500" />} farbe="hover:bg-red-50 hover:text-red-700" onClick={() => onBuchen('KRANKHEIT', false)}>
                                    <span>Krankheit {tageZusatz}</span>
                                </Eintrag>
                                <Eintrag symbol={<GraduationCap className="w-4 h-4 text-blue-500" />} farbe="hover:bg-blue-50 hover:text-blue-700" onClick={() => onBuchen('FORTBILDUNG', false)}>
                                    <span>Fortbildung {tageZusatz}</span>
                                </Eintrag>
                                <Eintrag symbol={<RefreshCw className="w-4 h-4 text-amber-500" />} farbe="hover:bg-amber-50 hover:text-amber-700" onClick={() => onBuchen('ZEITAUSGLEICH', false)}>
                                    <span>Zeitausgleich {tageZusatz}</span>
                                </Eintrag>
                            </>
                        )}
                        {mitKorrektur && (
                            <Eintrag symbol={<Calculator className="w-4 h-4 text-rose-500" />} farbe="hover:bg-rose-50 hover:text-rose-700" onClick={onKorrektur}>
                                <span>{istAdmin ? 'Zeitkonto-Korrektur' : 'Korrekturen ansehen'}</span>
                            </Eintrag>
                        )}
                    </div>
                )}
            </div>
        </>
    );
}
