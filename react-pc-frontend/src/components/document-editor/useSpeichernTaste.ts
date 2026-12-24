import { useEffect } from 'react';

/** Strg+S bzw. Cmd+S speichert das Dokument. Gesperrt tut die Taste nichts, auch der Browser speichert keine Seite. */
export function useSpeichernTaste({ gesperrt, speichern }: { gesperrt: boolean; speichern: () => unknown }) {
    useEffect(() => {
        const taste = (e: KeyboardEvent) => {
            if (!(e.ctrlKey || e.metaKey) || e.key !== 's') return;
            e.preventDefault();
            if (!gesperrt) speichern();
        };
        window.addEventListener('keydown', taste);
        return () => window.removeEventListener('keydown', taste);
    }, [gesperrt, speichern]);
}
