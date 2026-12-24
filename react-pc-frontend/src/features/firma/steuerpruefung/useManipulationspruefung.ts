import { useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { apiJson, fehlerText } from '../../../lib/apiFehler';
import { AUDIT } from './usePruefpaket';

export interface PruefBericht {
    intakt: boolean;
    gesamtAnzahl: number;
    letzterChainIndex: number | null;
    letzterEntryHash: string | null;
    fehler: { auditId: number; chainIndex: number | null; dokumentNummer: string; typ: string; beschreibung: string }[];
}

const FEHLER = 'Die Prüfung konnte nicht ausgeführt werden.';

export type Manipulationspruefung = ReturnType<typeof useManipulationspruefung>;

/** Rechnet die Hash-Kette nach. Liegt im Reiter, damit der Bericht einen Themenwechsel übersteht. */
export function useManipulationspruefung() {
    const toast = useToast();
    const [prueft, setPrueft] = useState(false);
    const [bericht, setBericht] = useState<PruefBericht | null>(null);

    const pruefen = async () => {
        setPrueft(true);
        setBericht(null);
        try {
            const ergebnis = await apiJson<PruefBericht>(`${AUDIT}/verify`, undefined, FEHLER);
            setBericht(ergebnis);
            if (ergebnis.intakt) toast.success('Prüfung fertig, nichts verändert.');
            else toast.error('Prüfung fertig, es wurden Daten verändert. Schau in den Bericht.');
        } catch (err) {
            toast.error(fehlerText(err, FEHLER));
        } finally {
            setPrueft(false);
        }
    };

    return { bericht, prueft, pruefen };
}
