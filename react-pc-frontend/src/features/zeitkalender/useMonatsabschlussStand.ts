import { useEffect, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import type { Monatsabschluss } from './kalenderTypen';

interface Optionen {
    mitarbeiterId: number | null;
    jahr: number;
    monat: number;
    /** „id/jahr/monat“ aus `useKalenderAuswahl`. */
    schluessel: string;
}

/** Ist der gewählte Monat abgeschlossen? Lädt bei jedem Wechsel und auf `neuLaden` neu. */
export function useMonatsabschlussStand({ mitarbeiterId, jahr, monat, schluessel }: Optionen) {
    const toast = useToast();
    const [abschluss, setAbschluss] = useState<Monatsabschluss | null>(null);
    const [laedt, setLaedt] = useState(false);
    const [fehler, setFehler] = useState<string | null>(null);
    const [revision, setRevision] = useState(0);

    // Anderer Mitarbeiter/Monat oder neu geladen: Ladeanzeige an und alten Fehler weg,
    // bevor der Effekt unten den Monatsabschluss holt.
    const anlass = `${schluessel}#${revision}`;
    const [geladenerAnlass, setGeladenerAnlass] = useState<string | null>(null);
    if (geladenerAnlass !== anlass) {
        setGeladenerAnlass(anlass);
        if (mitarbeiterId) {
            setLaedt(true);
            setFehler(null);
        }
    }

    useEffect(() => {
        if (!mitarbeiterId) return;
        const controller = new AbortController();
        fetch(`/api/zeitverwaltung/monatsabschluesse/${schluessel}`, { signal: controller.signal })
            .then(async res => { if (!res.ok) throw new Error('Monatsabschluss konnte nicht geladen werden.'); return res.json(); })
            .then(data => { if (!controller.signal.aborted) setAbschluss(data); })
            .catch(err => { if (!controller.signal.aborted) { setFehler(err.message); toast.error(err.message); } })
            .finally(() => { if (!controller.signal.aborted) setLaedt(false); });
        return () => controller.abort();
    }, [schluessel, mitarbeiterId, revision, toast]);

    return {
        /** Stand genau dieses Monats; `null`, solange nur ein fremder oder gar keiner da ist. */
        abschluss: abschluss?.mitarbeiterId === mitarbeiterId && abschluss.jahr === jahr && abschluss.monat === monat ? abschluss : null,
        laedt, fehler,
        neuLaden: () => setRevision(v => v + 1),
    };
}
