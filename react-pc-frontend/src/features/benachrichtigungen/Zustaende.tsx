import { useEffect, useId, useRef, type ReactNode } from 'react';
import { AlertTriangle, CheckCircle2, RefreshCw } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { cn } from '../../lib/utils';

/** Laden, Fehler und leer: auf der Seite als Karte, im Fenster der Glocke (`kompakt`) ohne Rahmen. */

const LADETEXT = 'Benachrichtigungen werden geladen';

export function Ladezustand({ kompakt = false }: { kompakt?: boolean }) {
    return (
        <div role="status" aria-label={LADETEXT} className={kompakt ? 'space-y-3 p-4' : 'space-y-3 rounded-lg border border-slate-200 bg-white p-5 shadow-sm'}>
            {[0, 1, 2].map(i => (
                <div key={i} className="flex items-center gap-3">
                    <div className="h-8 w-8 rounded-lg bg-slate-100 motion-safe:animate-pulse" />
                    <div className="flex-1 space-y-2">
                        <div className="h-3 w-2/5 rounded bg-slate-200 motion-safe:animate-pulse" />
                        <div className="h-3 w-3/5 rounded bg-slate-100 motion-safe:animate-pulse" />
                    </div>
                </div>
            ))}
        </div>
    );
}

interface LeerProps {
    /** Der Nutzer hat gerade die letzte Meldung weggeklickt: Ihr Knopf ist weg, der Fokus kommt hierher. */
    holtFokus?: boolean;
}

function Hinweis({ kompakt, fehler = false, holtFokus = false, titel, text, children }: LeerProps & {
    kompakt: boolean;
    fehler?: boolean;
    titel: string;
    text?: string;
    children?: ReactNode;
}) {
    const Icon = fehler ? AlertTriangle : CheckCircle2;
    const titelId = useId();
    const rahmen = useRef<HTMLDivElement>(null);
    useEffect(() => {
        // Nur verlorenen Fokus auffangen, niemandem wegnehmen, der schon woanders ist.
        if (holtFokus && document.activeElement === document.body) rahmen.current?.focus();
    }, [holtFokus]);
    return (
        <div
            ref={rahmen}
            role={fehler ? 'alert' : 'group'}
            aria-labelledby={fehler ? undefined : titelId}
            tabIndex={-1}
            className={cn('flex flex-col items-center px-6 text-center focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500', kompakt ? 'py-8' : 'rounded-lg border border-slate-200 bg-white py-12 shadow-sm')}
        >
            <span className={cn('flex h-12 w-12 items-center justify-center rounded-full', fehler ? 'bg-red-50' : 'bg-emerald-50')}>
                <Icon aria-hidden="true" className={cn('h-6 w-6', fehler ? 'text-red-600' : 'text-emerald-600')} />
            </span>
            <p id={titelId} className="mt-4 text-sm font-semibold text-slate-900">{titel}</p>
            {text && <p className="mt-1 text-sm text-slate-600">{text}</p>}
            {children}
        </div>
    );
}

export function Fehlerzustand({ kompakt = false, onNeuLaden }: { kompakt?: boolean; onNeuLaden: () => void }) {
    return (
        <Hinweis kompakt={kompakt} fehler titel="Benachrichtigungen konnten nicht geladen werden." text="Prüf die Verbindung und versuch es noch einmal.">
            <Button size="sm" variant="outline" className="mt-5" onClick={onNeuLaden}>
                <RefreshCw aria-hidden="true" className="h-4 w-4" />
                Neu laden
            </Button>
        </Hinweis>
    );
}

export function Leerzustand({ kompakt = false, holtFokus }: LeerProps & { kompakt?: boolean }) {
    return <Hinweis kompakt={kompakt} holtFokus={holtFokus} titel="Alles erledigt." text="Kommt etwas Neues, siehst du es an der Glocke oben rechts." />;
}

export function LeeresThema({ holtFokus, onAlleZeigen }: LeerProps & { onAlleZeigen: () => void }) {
    return (
        <Hinweis kompakt={false} holtFokus={holtFokus} titel="In diesem Thema ist alles erledigt.">
            <Button variant="outline" size="sm" className="mt-5" onClick={onAlleZeigen}>Alle Themen zeigen</Button>
        </Hinweis>
    );
}
