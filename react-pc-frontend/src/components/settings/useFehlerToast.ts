import { useEffect, useRef } from 'react';
import { useToast } from '../ui/toast';

/** Meldet einen Ladefehler einmal als Toast, sobald die betroffene Stelle zu sehen ist. */
export function useFehlerToast(fehler: string | null) {
    const toast = useToast();
    const gemeldet = useRef<string | null>(null);
    useEffect(() => {
        if (fehler && gemeldet.current !== fehler) toast.error(fehler);
        gemeldet.current = fehler;
    }, [fehler, toast]);
}
