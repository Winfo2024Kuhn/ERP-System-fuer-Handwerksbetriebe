import { useEffect, useState } from 'react';
import type { Arbeitsgang, Projekt } from './kalenderTypen';

/** Auswahllisten der Tagesansicht: offene Projekte und Tätigkeiten, einmal geladen. */
export function useBuchungsListen() {
    const [projekte, setProjekte] = useState<Projekt[]>([]);
    const [arbeitsgaenge, setArbeitsgaenge] = useState<Arbeitsgang[]>([]);

    useEffect(() => {
        fetch('/api/projekte/simple?size=500')
            .then(res => res.json())
            .then(data => setProjekte((Array.isArray(data) ? data : []).filter((p: Projekt) => !p.abgeschlossen)));
        fetch('/api/arbeitsgaenge')
            .then(res => res.json())
            .then(data => setArbeitsgaenge(Array.isArray(data) ? data : []));
    }, []);

    return { projekte, arbeitsgaenge };
}
