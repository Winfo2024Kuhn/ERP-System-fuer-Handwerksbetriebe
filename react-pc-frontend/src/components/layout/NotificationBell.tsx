import { useCallback, useEffect, useId, useRef, useState } from 'react';
import { useLocation } from 'react-router-dom';
import { Bell } from 'lucide-react';
import { GlockenFenster } from '../../features/benachrichtigungen/GlockenFenster';
import { BENACHRICHTIGUNGEN_PFAD, entferneAlteMerker } from '../../features/benachrichtigungen/meldungen';
import { useBenachrichtigungen } from '../../features/benachrichtigungen/useBenachrichtigungen';
import { glockenText } from '../../features/benachrichtigungen/zusammenfassen';
import { cn } from '../../lib/utils';

/**
 * Die Glocke oben rechts. Die rote Zahl zählt nur Aufgaben; gibt es nur
 * Neuigkeiten, steht dort ein kleiner Punkt. Ein Klick öffnet das Fenster mit
 * den ersten Meldungen, alles Weitere steht auf der Seite „Benachrichtigungen“.
 * Kommt eine Aufgabe dazu, wackelt die Glocke kurz.
 */
export function NotificationBell() {
    const { data, status, laden, neuVersuchen } = useBenachrichtigungen(false);
    const { key: ort, pathname } = useLocation();
    const [offen, setOffen] = useState(false);
    // Jeder Seitenwechsel schließt das Fenster, und mit Browser-Zurück geht es nicht wieder auf.
    const [letzterOrt, setLetzterOrt] = useState(ort);
    if (letzterOrt !== ort) {
        setLetzterOrt(ort);
        setOffen(false);
    }
    const fensterId = useId();
    const rahmen = useRef<HTMLDivElement>(null);
    const knopf = useRef<HTMLButtonElement>(null);

    const zuTun = data?.zuTunCount ?? 0;
    const neuigkeiten = data?.neuigkeitenCount ?? 0;

    // Wackeln, wenn die Zahl der Aufgaben steigt, aber nicht beim ersten Laden.
    const [vorher, setVorher] = useState<number | null>(null);
    const [wackelt, setWackelt] = useState(false);
    if (data && vorher !== zuTun) {
        setVorher(zuTun);
        if (vorher !== null && zuTun > vorher) setWackelt(true);
    }

    useEffect(() => {
        // Altlast: früher merkte sich der Browser selbst, was weggeklickt war.
        entferneAlteMerker();
    }, []);

    const schliessen = useCallback((fokusZurueck: boolean) => {
        setOffen(false);
        if (fokusZurueck) knopf.current?.focus();
    }, []);

    const umschalten = () => {
        if (offen) {
            schliessen(true);
            return;
        }
        setOffen(true);
        void laden();
    };

    const beschriftung = glockenText({ zuTunCount: zuTun, neuigkeitenCount: neuigkeiten });
    const hervorgehoben = offen || pathname === BENACHRICHTIGUNGEN_PFAD;

    return (
        <div
            ref={rahmen}
            className="relative"
            onBlur={event => {
                // Mit Tab hinaus: Das Fenster verdeckt nichts, was gerade den Fokus hat.
                if (offen && event.relatedTarget && !event.currentTarget.contains(event.relatedTarget)) schliessen(false);
            }}
        >
            <button
                ref={knopf}
                type="button"
                onClick={umschalten}
                onAnimationEnd={() => setWackelt(false)}
                className={cn(
                    'relative flex h-10 w-10 items-center justify-center rounded-xl transition-colors',
                    'hover:bg-rose-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                    hervorgehoben && 'bg-rose-50 ring-1 ring-rose-200',
                    wackelt && 'animate-bell-shake',
                )}
                title={beschriftung}
                aria-label={beschriftung}
                aria-haspopup="dialog"
                aria-expanded={offen}
                aria-controls={offen ? fensterId : undefined}
            >
                <Bell aria-hidden="true" className={cn('h-5 w-5', zuTun > 0 || hervorgehoben ? 'text-rose-600' : 'text-slate-500')} />
                {zuTun > 0 ? (
                    <span
                        aria-hidden="true"
                        className="absolute -right-0.5 -top-0.5 flex h-[18px] min-w-[18px] items-center justify-center rounded-full bg-rose-600 px-1 text-[10px] font-bold text-white ring-2 ring-white"
                    >
                        {zuTun > 99 ? '99+' : zuTun}
                    </span>
                ) : neuigkeiten > 0 && (
                    <span aria-hidden="true" data-testid="glocke-punkt" className="absolute right-1.5 top-1.5 h-2.5 w-2.5 rounded-full bg-rose-600 ring-2 ring-white" />
                )}
            </button>

            {offen && (
                <GlockenFenster
                    id={fensterId}
                    data={data}
                    status={status}
                    rahmen={rahmen}
                    onSchliessen={schliessen}
                    onNeuLaden={() => { void neuVersuchen(); }}
                />
            )}

            {/* Wackeln nur, wenn das Betriebssystem Bewegung nicht abgeschaltet hat. */}
            <style>{`
                @keyframes bell-shake {
                    0%, 100% { transform: rotate(0deg); }
                    15% { transform: rotate(12deg); }
                    30% { transform: rotate(-10deg); }
                    45% { transform: rotate(8deg); }
                    60% { transform: rotate(-6deg); }
                    75% { transform: rotate(3deg); }
                }
                @media (prefers-reduced-motion: no-preference) {
                    .animate-bell-shake {
                        animation: bell-shake 0.6s ease-in-out;
                    }
                }
            `}</style>
        </div>
    );
}
