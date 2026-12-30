import { useRef, type KeyboardEvent } from 'react';

interface RadioOption<T extends string> {
    wert: T;
    gesperrt?: string | null;
}

/**
 * Bedienung einer Radio-Gruppe aus Knöpfen nach WAI-ARIA: Tab erreicht nur den
 * gewählten Knopf (ohne Wahl den ersten freien), die Pfeiltasten wandern und
 * wählen, gesperrte werden übersprungen. Liefert die Attribute je Knopf.
 */
export function useRadioGruppe<T extends string>(optionen: readonly RadioOption<T>[], wert: T | null, onChange: (wert: T) => void) {
    const knoepfe = useRef<(HTMLButtonElement | null)[]>([]);
    const gewaehlt = optionen.findIndex((o) => o.wert === wert);
    const fokus = gewaehlt >= 0 ? gewaehlt : optionen.findIndex((o) => !o.gesperrt);

    const taste = (index: number) => (event: KeyboardEvent<HTMLButtonElement>) => {
        const schritt = event.key === 'ArrowRight' || event.key === 'ArrowDown' ? 1
            : event.key === 'ArrowLeft' || event.key === 'ArrowUp' ? -1 : 0;
        if (!schritt) return;
        event.preventDefault();
        for (let i = 1; i <= optionen.length; i += 1) {
            const ziel = (index + schritt * i + optionen.length * i) % optionen.length;
            if (!optionen[ziel].gesperrt) {
                knoepfe.current[ziel]?.focus();
                onChange(optionen[ziel].wert);
                return;
            }
        }
    };

    return (index: number) => ({
        ref: (el: HTMLButtonElement | null) => { knoepfe.current[index] = el; },
        type: 'button' as const,
        role: 'radio' as const,
        'aria-checked': index === gewaehlt,
        'aria-disabled': optionen[index].gesperrt ? true : undefined,
        title: optionen[index].gesperrt ?? undefined,
        tabIndex: index === fokus ? 0 : -1,
        onClick: () => { if (!optionen[index].gesperrt) onChange(optionen[index].wert); },
        onKeyDown: taste(index),
    });
}
