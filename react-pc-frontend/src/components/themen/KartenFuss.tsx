import type { ReactNode } from 'react';
import { Check, CircleDot, Info, Loader2, Save } from 'lucide-react';
import { Button } from '../ui/button';
import { useUngespeichert } from './useUngespeichert';

interface KartenFussProps {
    geaendert: boolean;
    speichert: boolean;
    onSpeichern: () => void;
    /** Warum trotz Änderung nicht gespeichert werden kann. Steht links und am Knopf. */
    gesperrt?: string | null;
    /** Ohne Änderung statt „Alles gespeichert“, z. B. „Noch nicht festgelegt“. */
    status?: string;
    /** Speichern auch ohne Änderung erlauben, z. B. um eine Vorgabe zu bestätigen. */
    speicherbar?: boolean;
    /** Eindeutiger Name, wenn mehrere Fußzeilen auf einer Seite stehen. */
    ariaLabel?: string;
    /** Weitere Knöpfe links neben „Speichern“, z. B. „Verbindung testen“ oder „Abbrechen“. */
    weitere?: ReactNode;
    /** Woran die Änderungen hängen, für die Rückfrage: „den Bankdaten“. */
    was?: string;
    /** Räumt einen Entwurf weg, der den Themenwechsel überlebt. */
    verwerfen?: () => void;
    /** `false`, wenn der Entwurf weiter oben liegt und dort `useUngespeichert` aufgerufen wird. */
    melden?: boolean;
}

/**
 * Fußzeile einer {@link ThemenKarte}: links der Stand in Worten, rechts immer
 * „Speichern“. Bleibt bei langen Karten unten sichtbar und meldet
 * Ungespeichertes von selbst für die Rückfrage beim Verlassen an.
 */
export function KartenFuss({
    geaendert, speichert, onSpeichern, gesperrt, status, speicherbar = false, ariaLabel, weitere, was, verwerfen, melden = true,
}: KartenFussProps) {
    useUngespeichert(melden && geaendert, { was, verwerfen, speichert: melden && speichert });
    const nichtsZuTun = !geaendert && !speicherbar;
    const grund = nichtsZuTun ? 'Du hast noch nichts geändert.' : gesperrt ?? undefined;
    return (
        // `--main-unten` ist der Innenabstand von `<main>`: Ohne den Ausgleich klebt die Leiste darüber, und Inhalt schaut darunter hervor.
        <div className="sticky bottom-[calc(-1*var(--main-unten,0px))] z-10 flex flex-wrap items-center justify-between gap-3 rounded-b-lg border-t border-slate-200 bg-slate-50 px-6 py-2.5">
            <p role="status" aria-live="polite" className="flex min-w-0 items-center gap-2 text-sm text-slate-600">
                <StandText geaendert={geaendert} speichert={speichert} gesperrt={nichtsZuTun ? null : gesperrt} status={status} />
            </p>
            <div className="ml-auto flex flex-wrap items-center gap-2">
                {weitere}
                <Button onClick={onSpeichern} disabled={speichert || !!grund} title={grund} aria-label={ariaLabel}
                    className="border border-rose-600 bg-rose-600 text-white hover:bg-rose-700">
                    {speichert
                        ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" />
                        : <Save aria-hidden="true" className="h-4 w-4" />}
                    Speichern
                </Button>
            </div>
        </div>
    );
}

function StandText({ geaendert, speichert, gesperrt, status }: Pick<KartenFussProps, 'geaendert' | 'speichert' | 'gesperrt' | 'status'>) {
    if (speichert) return <>Wird gespeichert …</>;
    if (geaendert) {
        return (
            <>
                <CircleDot aria-hidden="true" className="h-4 w-4 shrink-0 text-amber-600" />
                <span className="min-w-0"><span className="font-medium text-slate-900">Ungespeicherte Änderungen</span>{gesperrt && `. ${gesperrt}`}</span>
            </>
        );
    }
    if (status) return <><Info aria-hidden="true" className="h-4 w-4 shrink-0 text-slate-500" />{status}</>;
    return <><Check aria-hidden="true" className="h-4 w-4 shrink-0 text-emerald-600" />Alles gespeichert</>;
}
