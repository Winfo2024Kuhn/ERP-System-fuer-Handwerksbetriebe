import type { ReactNode } from 'react';
import { CalendarPlus, Plus } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { Card } from '../../../components/ui/card';
import { FormularMitVorschau } from '../gemeinsam/FormularMitVorschau';
import type { Abwesenheit } from './abwesenheitApi';
import type { Wer } from './abwesenheitTexte';
import { AntwortInfo, StatusKarte } from './StatusKarte';
import type { AntwortSchalter } from './useAntwortSchalter';

interface AbwesenheitUebersichtProps<T extends Abwesenheit> {
    titel: string;
    info?: ReactNode;
    eintraege: T[];
    wer: Wer;
    schalter: AntwortSchalter<T>;
    /** Text im Leer-Zustand unter „Keine Abwesenheit eingestellt“. */
    leerTitel: string;
    leerText: string;
    /** Knopf für einen neuen Eintrag; fehlt er, steht der Grund in `hinweise`. */
    onNeu?: () => void;
    neuText: string;
    onBearbeiten: (eintrag: T) => void;
    onLoeschen: (eintrag: T) => void;
    oben?: (eintrag: T) => string;
    postfach: (eintrag: T) => ReactNode;
    /** Warum sich ein Eintrag nicht umschalten lässt. */
    gesperrt?: (eintrag: T) => string | undefined;
    vorschau: (eintrag: T) => ReactNode;
    hinweise?: ReactNode;
    children?: ReactNode;
}

/** Was eingestellt ist: leer ein einziger Knopf, sonst Statuskarten und daneben die Mail, die rausgeht. */
export function AbwesenheitUebersicht<T extends Abwesenheit>(props: AbwesenheitUebersichtProps<T>) {
    const { titel, info, eintraege, wer, schalter, leerTitel, leerText, onNeu, neuText, onBearbeiten, onLoeschen, oben, postfach, gesperrt, vorschau, hinweise, children } = props;
    const leer = eintraege.length === 0;
    return (
        <div className="space-y-4">
            <div className="flex min-h-10 flex-wrap items-center justify-between gap-3">
                <div className="flex items-center gap-1.5"><h3 className="text-lg font-semibold text-slate-900">{titel}</h3>{info}</div>
                {!leer && onNeu && <Button type="button" onClick={onNeu}><Plus aria-hidden="true" className="h-4 w-4" /> {neuText}</Button>}
            </div>
            {hinweise}
            {leer ? onNeu && (
                <Card className="flex flex-col items-center px-6 py-12 text-center">
                    <span className="flex h-14 w-14 items-center justify-center rounded-lg bg-slate-100 text-slate-600"><CalendarPlus aria-hidden="true" className="h-7 w-7" /></span>
                    <p className="mt-4 text-lg font-semibold text-slate-900">{leerTitel}</p>
                    <p className="mt-1 flex max-w-prose items-center gap-1 text-sm text-slate-700">{leerText}{wer.art === 'du' && <AntwortInfo />}</p>
                    <Button type="button" className="mt-5 px-5 py-2.5" onClick={onNeu}><Plus aria-hidden="true" className="h-4 w-4" /> {neuText}</Button>
                </Card>
            ) : (
                <FormularMitVorschau vorschauUnten vorschau={vorschau(eintraege[0])}>
                    <div className="space-y-4">
                        {eintraege.map((e, i) => (
                            <StatusKarte key={e.id} eintrag={e} wer={wer} oben={oben?.(e)} postfach={postfach(e)} mitInfo={i === 0 && wer.art === 'du'}
                                an={schalter.istAn(e)} speichert={schalter.laeuft(e)} gesperrt={gesperrt?.(e)}
                                onSchalte={(an) => void schalter.schalte(e, an)}
                                onBearbeiten={() => { schalter.vergissRueckgaengig(e.id); onBearbeiten(e); }}
                                onLoeschen={() => { schalter.vergissRueckgaengig(e.id); onLoeschen(e); }} />
                        ))}
                    </div>
                </FormularMitVorschau>
            )}
            {children}
        </div>
    );
}
