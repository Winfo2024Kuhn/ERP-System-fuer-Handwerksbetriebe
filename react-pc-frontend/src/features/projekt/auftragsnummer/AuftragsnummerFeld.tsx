import { useId } from 'react';
import { Hash, Info } from 'lucide-react';
import { cn } from '../../../lib/utils';
import type { AuftragsnummerSteuerung } from './useAuftragsnummer';

const nurZiffern = (text: string, laenge: number) => text.replace(/\D/g, '').slice(0, laenge);
const LAEDT = 'Nummer wird geladen …';
const TEILFELD = 'px-2 py-2 border border-slate-200 focus:outline-none focus:ring-2 focus:ring-rose-500 font-mono text-sm text-center';

/** Feld „Auftragsnummer“ im Projekt-Dialog; Zustand und Regeln in `useAuftragsnummer`. */
export function AuftragsnummerFeld({ steuerung }: { steuerung: AuftragsnummerSteuerung }) {
    const { stand, fehler, prueft, laedt, setManuell } = steuerung;
    const id = useId();
    // Der Hinweis erklärt den Vorschlag: nicht bei Fehlern, eigener Vergabe oder geänderter Zahl.
    const zeigeHinweis = stand.hinweis && !fehler && !stand.manuell
        && (stand.art === 'ganz' || stand.zaehler === stand.vorgeschlagenerZaehler);

    return (
        <div>
            <label htmlFor={`${id}-nummer`} className="block text-sm font-medium text-slate-700 mb-1">
                <Hash className="w-4 h-4 inline-block mr-1" />
                Auftragsnummer *
            </label>
            <div className="flex items-center gap-1">
                {stand.art === 'ganz'
                    ? <GanzeNummer id={`${id}-nummer`} steuerung={steuerung} />
                    : <NummerInTeilen id={`${id}-nummer`} steuerung={steuerung} />}
                {prueft && <span className="text-slate-400 text-sm">Prüfe...</span>}
            </div>
            {fehler && <p role="alert" className="text-xs text-red-600 mt-1">{fehler}</p>}
            {zeigeHinweis && (
                <p className="flex items-start gap-1.5 text-xs text-rose-700 bg-rose-50 border border-rose-100 rounded-lg px-2.5 py-2 mt-1.5">
                    <Info className="w-4 h-4 mt-px shrink-0" />
                    <span>{stand.hinweis}</span>
                </p>
            )}
            <div className="mt-2 flex flex-wrap items-center gap-x-2">
                <label className={cn('flex items-center gap-2', laedt ? 'cursor-not-allowed' : 'cursor-pointer')} title={laedt ? LAEDT : undefined}>
                    <input
                        type="checkbox"
                        checked={stand.manuell}
                        disabled={laedt}
                        aria-describedby={laedt ? `${id}-laedt` : undefined}
                        onChange={(e) => setManuell(e.target.checked)}
                        className="w-4 h-4 text-rose-600 border-slate-300 rounded focus:ring-rose-500"
                    />
                    <span className="text-sm text-slate-600">Auftragsnummer manuell vergeben</span>
                </label>
                {laedt && <span id={`${id}-laedt`} className="text-xs text-slate-500">{LAEDT}</span>}
            </div>
        </div>
    );
}

interface TeilProps {
    id: string;
    steuerung: AuftragsnummerSteuerung;
}

/** Eigenes Muster oder bestehende Nummer in anderem Format: als Ganzes zeigen, auf Wunsch frei tippen. */
function GanzeNummer({ id, steuerung: { stand, fehler, vergibtServer, aendern, pruefen } }: TeilProps) {
    if (stand.manuell) {
        return (
            <input
                id={id}
                type="text"
                aria-label="Auftragsnummer"
                aria-invalid={fehler ? true : undefined}
                maxLength={60}
                value={stand.eingabe}
                onChange={(e) => aendern({ eingabe: e.target.value })}
                onBlur={() => void pruefen()}
                className={cn('min-w-0 flex-1 px-3 py-2 border rounded-lg focus:outline-none focus:ring-2 focus:ring-rose-500 font-mono text-sm',
                    fehler ? 'border-red-400 bg-red-50' : 'border-slate-200')}
            />
        );
    }
    return (
        <output id={id} className="block min-w-0 flex-1 rounded-lg border border-slate-200 bg-slate-100 px-3 py-2 text-sm">
            <span className="block font-mono text-slate-700 [overflow-wrap:anywhere]">{stand.ganzeNummer || '–'}</span>
            {vergibtServer && <span className="block text-xs text-slate-500">wird beim Speichern vergeben</span>}
        </output>
    );
}

/** Bisheriges Format JJJJ/MM/NNNNN: Jahr und Monat nur bei manueller Vergabe änderbar, die Zahl immer. */
function NummerInTeilen({ id, steuerung: { stand, fehler, aendern, pruefen } }: TeilProps) {
    return (
        <>
            {stand.manuell ? (
                <>
                    <input type="text" aria-label="Jahr der Auftragsnummer" value={stand.jahr} placeholder="YYYY"
                        onChange={(e) => aendern({ jahr: nurZiffern(e.target.value, 4) })} className={cn(TEILFELD, 'w-16 rounded-l-lg')} />
                    <span className="text-slate-400">/</span>
                    <input type="text" aria-label="Monat der Auftragsnummer" value={stand.monat} placeholder="MM"
                        onChange={(e) => aendern({ monat: nurZiffern(e.target.value, 2) })} className={cn(TEILFELD, 'w-12')} />
                    <span className="text-slate-400">/</span>
                </>
            ) : (
                <span className="px-3 py-2 bg-slate-100 border border-slate-200 rounded-l-lg text-slate-600 font-mono text-sm whitespace-nowrap">
                    {stand.prefix || 'YYYY/MM/'}
                </span>
            )}
            <input
                id={id}
                type="text"
                value={stand.zaehler}
                onChange={(e) => aendern({ zaehler: nurZiffern(e.target.value, 5) })}
                onBlur={() => {
                    // Automatisch auf 5 Stellen auffüllen, dann prüfen, ob die Nummer frei ist.
                    if (stand.zaehler) aendern({ zaehler: stand.zaehler.padStart(5, '0') });
                    void pruefen();
                }}
                placeholder="00001"
                className={cn('min-w-0 flex-1 px-3 py-2 border focus:outline-none focus:ring-2 focus:ring-rose-500 font-mono',
                    !stand.manuell && 'rounded-r-lg', fehler ? 'border-red-400 bg-red-50' : 'border-slate-200')}
            />
        </>
    );
}
