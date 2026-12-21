import { useEffect, useState } from "react";
import type { FilterOptionen } from "./artikelSucheRegeln";

/**
 * Auswahlmoeglichkeiten der Filterleiste: Werkstoffe sowie Herstellverfahren
 * und Zustand samt Klartext. Fehlen sie, bleiben die Auswahllisten leer
 * ("Alle Werkstoffe", "Egal"), die Suche selbst funktioniert weiter.
 */
export function useArtikelFilterOptionen() {
    const [werkstoffOptionen, setWerkstoffOptionen] = useState<string[]>([]);
    const [filterOptionen, setFilterOptionen] = useState<FilterOptionen>({ herstellverfahren: [], fertigungszustand: [] });

    useEffect(() => {
        fetch("/api/artikel/werkstoffe")
            .then(res => res.json())
            .then(data => setWerkstoffOptionen(Array.isArray(data) ? data : []))
            .catch(err => console.error("Fehler beim Laden der Werkstoffe", err));
    }, []);

    useEffect(() => {
        fetch("/api/artikel/filteroptionen")
            .then(res => res.json())
            .then(data => setFilterOptionen({
                herstellverfahren: Array.isArray(data?.herstellverfahren) ? data.herstellverfahren : [],
                fertigungszustand: Array.isArray(data?.fertigungszustand) ? data.fertigungszustand : [],
            }))
            .catch(err => console.error("Fehler beim Laden der Filteroptionen", err));
    }, []);

    return { werkstoffOptionen, filterOptionen };
}
