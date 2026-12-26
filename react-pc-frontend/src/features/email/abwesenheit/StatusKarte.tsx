import type { ReactNode } from 'react';
import { CalendarClock, CalendarOff, MailCheck, Pencil, Trash2, type LucideIcon } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { Card } from '../../../components/ui/card';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { Schalter } from '../../../components/ui/schalter';
import { cn } from '../../../lib/utils';
import type { Abwesenheit, AbwesenheitStatus } from './abwesenheitApi';
import { dauerText, statusSatz, type Wer } from './abwesenheitTexte';

const SYMBOL: Record<AbwesenheitStatus, { symbol: LucideIcon; farbe: string }> = {
    AKTIV: { symbol: MailCheck, farbe: 'bg-emerald-50 text-emerald-700 ring-emerald-200' },
    GEPLANT: { symbol: CalendarClock, farbe: 'bg-slate-100 text-slate-700 ring-slate-200' },
    AUS: { symbol: CalendarOff, farbe: 'bg-slate-100 text-slate-500 ring-slate-200' },
    ABGELAUFEN: { symbol: CalendarOff, farbe: 'bg-slate-100 text-slate-500 ring-slate-200' },
};

interface StatusKarteProps {
    eintrag: Abwesenheit;
    wer: Wer;
    /** Kleine Zeile über dem Satz, z. B. der interne Name beim Firmenurlaub. */
    oben?: string;
    /** Welches Postfach antwortet. */
    postfach: ReactNode;
    an: boolean;
    speichert: boolean;
    /** Warum sich die Antwort nicht umschalten lässt. */
    gesperrt?: string;
    /** Nur an der ersten Karte: Erklärung zum Schalter. */
    mitInfo?: boolean;
    onSchalte: (an: boolean) => void;
    onBearbeiten: () => void;
    onLoeschen: () => void;
}

/** Eine Abwesenheit in Alltagssprache: was gerade passiert, Schalter und Bearbeiten direkt daran. */
export function StatusKarte({ eintrag, wer, oben, postfach, an, speichert, gesperrt, mitInfo, onSchalte, onBearbeiten, onLoeschen }: StatusKarteProps) {
    const { symbol: Symbol, farbe } = SYMBOL[eintrag.status];
    const satz = statusSatz(eintrag);
    return (
        <Card role="group" aria-label={satz} className="p-5">
            <div className="flex items-start gap-4">
                <span className={cn('flex h-12 w-12 shrink-0 items-center justify-center rounded-lg ring-1', farbe)}><Symbol aria-hidden="true" className="h-6 w-6" /></span>
                <div className="min-w-0 flex-1">
                    {oben && <p className="text-sm font-medium text-slate-600 [overflow-wrap:anywhere]">{oben}</p>}
                    <p className="text-xl font-semibold text-slate-900">{satz}</p>
                    <p className="mt-1 text-sm text-slate-700">{eintrag.status === 'AUS' ? 'Es geht keine automatische Antwort raus.' : dauerText(eintrag.von, eintrag.bis, wer)}</p>
                    <p className="mt-1 text-sm text-slate-600 [overflow-wrap:anywhere]">{postfach}</p>
                </div>
            </div>
            <div className="mt-4 flex flex-wrap items-center justify-between gap-3 border-t border-slate-200 pt-4">
                <div className="flex items-center gap-1">
                    <Schalter beschriftung="Automatisch antworten" an={an} onChange={onSchalte} disabled={speichert || !!gesperrt} title={gesperrt} />
                    {mitInfo && <AntwortInfo />}
                </div>
                <div className="flex items-center gap-2">
                    <Button type="button" variant="ghost" onClick={onLoeschen}><Trash2 aria-hidden="true" className="h-4 w-4" /> Löschen</Button>
                    <Button type="button" variant="outline" onClick={onBearbeiten}><Pencil aria-hidden="true" className="h-4 w-4" /> Bearbeiten</Button>
                </div>
            </div>
        </Card>
    );
}

/** Erklärung zu „Automatisch antworten“, an der Karte und im Leer-Zustand. */
export function AntwortInfo() {
    return (
        <HintergrundInfo titel="Automatisch antworten"
            hintergrund="In diesem Zeitraum bekommt jeder, der dir schreibt, einmal automatisch deine Nachricht. Werbung, Newsletter und Mails aus dem eigenen Betrieb bekommen keine Antwort."
            wirkung="Deine Mails kommen weiter ganz normal an. Nach dem letzten Tag hört es von selbst auf." />
    );
}
