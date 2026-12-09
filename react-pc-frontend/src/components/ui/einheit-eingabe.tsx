import { useId, useLayoutEffect, useRef, useState } from 'react';
import { Check, ChevronDown } from 'lucide-react';
import { cn } from '../../lib/utils';
import { MAX_EINHEIT_LAENGE, einheitVorschlaege, einheitVorschlagText, type EinheitVorschlag } from '../../lib/einheiten';

export interface EinheitEingabeProps {
    value: string;
    onChange: (wert: string) => void;
    id?: string;
    disabled?: boolean;
    required?: boolean;
    /** Fehler direkt unter dem Feld (setzt `aria-invalid`). */
    error?: string;
    placeholder?: string;
    className?: string;
    'aria-label'?: string;
    'aria-describedby'?: string;
}

/**
 * Einheit frei eintippen, mit Vorschlagsliste („m – Laufende Meter“, „Std – Stunde“ …).
 *
 * Ein echtes Textfeld (`role="combobox"`, `aria-autocomplete="list"`): Jeder Text
 * bis {@link MAX_EINHEIT_LAENGE} Zeichen ist erlaubt, die Vorschläge sind nur eine
 * Abkürzung. Klick oder Pfeiltaste öffnet alle Vorschläge, Tippen filtert,
 * Enter übernimmt den markierten Vorschlag, Escape schließt nur die Liste.
 * Die Vorschläge kommen aus `lib/einheiten.ts`.
 */
export function EinheitEingabe({
    value, onChange, id, disabled, required, error, placeholder = 'z. B. m, Std, km', className,
    'aria-label': ariaLabel, 'aria-describedby': describedBy,
}: EinheitEingabeProps) {
    const erzeugteId = useId();
    const feldId = id ?? erzeugteId;
    const listId = `${feldId}-vorschlaege`;
    const fehlerId = `${feldId}-fehler`;
    const feldRef = useRef<HTMLInputElement>(null);
    const [offen, setOffen] = useState(false);
    /** `null` = alle Vorschläge zeigen (geöffnet per Klick/Pfeil), sonst nach dem getippten Text filtern. */
    const [filter, setFilter] = useState<string | null>(null);
    const [aktiv, setAktiv] = useState(-1);
    const listeRef = useRef<HTMLUListElement>(null);

    const vorschlaege = einheitVorschlaege(filter ?? '');
    const sichtbar = offen && !disabled && vorschlaege.length > 0;
    const gewaehlt = value.trim();

    // Liegt das Feld am unteren Fensterrand (14 Zoll), die Seite so weit schieben,
    // dass die Liste ganz zu sehen ist. Nach oben klappen würde Speichern verdecken.
    useLayoutEffect(() => {
        if (sichtbar) listeRef.current?.scrollIntoView?.({ block: 'nearest' });
    }, [sichtbar]);

    const oeffneAlle = (vonUnten = false) => {
        const alle = einheitVorschlaege('');
        const treffer = alle.findIndex((v) => v.kurz === gewaehlt);
        setFilter(null);
        setAktiv(treffer >= 0 ? treffer : vonUnten ? alle.length - 1 : 0);
        setOffen(true);
    };
    const schliessen = () => { setOffen(false); setAktiv(-1); };
    const uebernehmen = (vorschlag: EinheitVorschlag) => {
        onChange(vorschlag.kurz);
        schliessen();
        feldRef.current?.focus();
    };

    const tasten = (event: React.KeyboardEvent<HTMLInputElement>) => {
        if (disabled) return;
        if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
            event.preventDefault();
            if (!sichtbar) { oeffneAlle(event.key === 'ArrowUp'); return; }
            const schritt = event.key === 'ArrowDown' ? 1 : -1;
            setAktiv((alt) => (alt + schritt + vorschlaege.length) % vorschlaege.length);
        } else if (event.key === 'Enter') {
            if (sichtbar && aktiv >= 0 && vorschlaege[aktiv]) {
                event.preventDefault();
                uebernehmen(vorschlaege[aktiv]);
            } else {
                schliessen();
            }
        } else if (event.key === 'Escape') {
            if (sichtbar) {
                event.preventDefault();
                event.stopPropagation();
                schliessen();
            }
        } else if (event.key === 'Tab') {
            schliessen();
        }
    };

    const beschreibung = [describedBy, error ? fehlerId : undefined].filter(Boolean).join(' ') || undefined;

    return (
        <div className={cn('relative w-full', className)}>
            <input
                ref={feldRef}
                id={feldId}
                type="text"
                role="combobox"
                autoComplete="off"
                spellCheck={false}
                value={value}
                maxLength={MAX_EINHEIT_LAENGE}
                placeholder={placeholder}
                disabled={disabled}
                required={required}
                aria-label={ariaLabel}
                aria-autocomplete="list"
                aria-expanded={sichtbar}
                aria-controls={sichtbar ? listId : undefined}
                aria-activedescendant={sichtbar && aktiv >= 0 ? `${listId}-${aktiv}` : undefined}
                aria-invalid={error ? true : undefined}
                aria-describedby={beschreibung}
                onChange={(event) => {
                    onChange(event.target.value);
                    setFilter(event.target.value);
                    setAktiv(-1);
                    setOffen(true);
                }}
                onClick={() => { if (!sichtbar && !disabled) oeffneAlle(); }}
                onKeyDown={tasten}
                onBlur={schliessen}
                className={cn(
                    'h-10 w-full rounded-md border bg-white py-2 pl-3 pr-9 text-sm text-slate-900 placeholder:text-slate-400',
                    'focus:outline-none focus:ring-2 focus:ring-rose-500 disabled:cursor-not-allowed disabled:bg-slate-50 disabled:text-slate-500',
                    error ? 'border-red-300' : 'border-slate-200',
                )}
            />
            <ChevronDown
                aria-hidden="true"
                onMouseDown={(event) => {
                    event.preventDefault();
                    if (disabled) return;
                    feldRef.current?.focus();
                    if (sichtbar) schliessen(); else oeffneAlle();
                }}
                className={cn(
                    'absolute right-3 top-3 h-4 w-4 text-slate-400',
                    disabled ? 'cursor-not-allowed' : 'cursor-pointer',
                    sichtbar && 'rotate-180',
                )}
            />
            {sichtbar && (
                <ul
                    ref={listeRef}
                    id={listId}
                    role="listbox"
                    aria-label="Vorschläge für die Einheit"
                    onMouseDown={(event) => event.preventDefault()}
                    className="absolute left-0 right-0 top-full z-50 mt-1 max-h-60 overflow-y-auto rounded-md border border-slate-200 bg-white p-1 shadow-lg"
                >
                    {vorschlaege.map((vorschlag, index) => {
                        const istGewaehlt = vorschlag.kurz === gewaehlt;
                        return (
                            <li
                                key={vorschlag.kurz}
                                id={`${listId}-${index}`}
                                role="option"
                                aria-selected={istGewaehlt}
                                aria-label={einheitVorschlagText(vorschlag)}
                                onMouseMove={() => setAktiv(index)}
                                onClick={() => uebernehmen(vorschlag)}
                                className={cn(
                                    'relative block cursor-pointer select-none rounded-sm py-2 pl-2 pr-8 text-sm text-slate-700',
                                    index === aktiv && 'bg-rose-50 text-rose-900',
                                )}
                            >
                                <span className="font-medium text-slate-900">{vorschlag.kurz}</span>
                                {vorschlag.name && <span className="text-slate-500">{` – ${vorschlag.name}`}</span>}
                                {istGewaehlt && <Check aria-hidden="true" className="absolute right-2 top-2.5 h-4 w-4 text-rose-600" />}
                            </li>
                        );
                    })}
                </ul>
            )}
            {error && <p id={fehlerId} className="mt-1 text-sm text-red-700">{error}</p>}
        </div>
    );
}
