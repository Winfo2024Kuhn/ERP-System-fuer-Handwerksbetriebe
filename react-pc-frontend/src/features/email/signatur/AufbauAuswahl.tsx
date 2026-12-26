import { useRef, type KeyboardEvent } from 'react';
import { CodeXml, Mail } from 'lucide-react';
import { cn } from '../../../lib/utils';
import type { AufbauBeispiel } from './signaturApi';
import { AUFBAUTEN, EIGENES_HTML, type AufbauId } from './signaturDaten';
import { SignaturVorschau } from './SignaturVorschau';

interface AufbauAuswahlProps {
    wert: AufbauId;
    /** Beispiele vom Server; `null` beim Laden oder nach einem Fehler, dann stehen nur Name und Satz da. */
    beispiele: AufbauBeispiel[] | null;
    gesperrt?: boolean;
    onChange: (wert: AufbauId) => void;
}

const KACHELN = [
    ...AUFBAUTEN.map(({ id, titel, beschreibung }) => ({ id, titel, beschreibung })),
    { id: EIGENES_HTML as AufbauId, titel: 'Eigenes HTML', beschreibung: 'Datei hochladen oder selbst schreiben' },
];

/** Aufbau der Signatur wählen: Kacheln mit verkleinertem Beispiel, dazu „Eigenes HTML“. */
export function AufbauAuswahl({ wert, beispiele, gesperrt = false, onChange }: AufbauAuswahlProps) {
    const refs = useRef<(HTMLButtonElement | null)[]>([]);

    const taste = (index: number) => (event: KeyboardEvent) => {
        const schritt = event.key === 'ArrowRight' || event.key === 'ArrowDown' ? 1 : event.key === 'ArrowLeft' || event.key === 'ArrowUp' ? -1 : 0;
        if (!schritt) return;
        event.preventDefault();
        const ziel = (index + schritt + KACHELN.length) % KACHELN.length;
        refs.current[ziel]?.focus();
        onChange(KACHELN[ziel].id);
    };

    return (
        <div role="radiogroup" aria-label="Aufbau" className="grid grid-cols-2 gap-3 2xl:grid-cols-3">
            {KACHELN.map((k, index) => {
                const aktiv = k.id === wert;
                return (
                    <button
                        key={k.id}
                        ref={(el) => { refs.current[index] = el; }}
                        type="button"
                        role="radio"
                        aria-checked={aktiv}
                        aria-label={`${k.titel}. ${k.beschreibung}`}
                        tabIndex={aktiv ? 0 : -1}
                        disabled={gesperrt}
                        onClick={() => onChange(k.id)}
                        onKeyDown={taste(index)}
                        className={cn(
                            'min-w-0 overflow-hidden rounded-lg border bg-white text-left transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:cursor-not-allowed disabled:opacity-60',
                            aktiv ? 'border-rose-600 ring-1 ring-rose-600' : 'border-slate-200 hover:border-slate-400',
                        )}
                    >
                        <KachelBild id={k.id} html={beispiele?.find((b) => b.id === k.id)?.html} />
                        <span className={cn('block border-t px-3 py-2', aktiv ? 'border-rose-200 bg-rose-50' : 'border-slate-200')}>
                            <span className={cn('block text-sm font-medium', aktiv ? 'text-rose-700' : 'text-slate-900')}>{k.titel}</span>
                            <span className="block text-xs text-slate-600">{k.beschreibung}</span>
                        </span>
                    </button>
                );
            })}
        </div>
    );
}

/** Beispiel auf 45 % verkleinert; `pointer-events-none`, damit der Klick bei der Kachel landet. */
function KachelBild({ id, html }: { id: AufbauId; html?: string }) {
    return (
        <span aria-hidden="true" className="pointer-events-none relative block h-24 overflow-hidden bg-white">
            {html ? (
                <span className="absolute left-3 top-3 block w-[205%] origin-top-left scale-[0.45]">
                    <SignaturVorschau html={html} titel={`Beispiel ${id}`} />
                </span>
            ) : (
                <span className="flex h-full items-center justify-center bg-slate-50 text-slate-400">
                    {id === EIGENES_HTML ? <CodeXml className="h-8 w-8" /> : <Mail className="h-8 w-8" />}
                </span>
            )}
        </span>
    );
}
