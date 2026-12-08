import { useCallback, useEffect, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { ALLE } from './lohnabrechnungListe';
import type { Lohnabrechnung } from './mitarbeiterTypen';

const FEHLER = 'Lohnabrechnungen konnten nicht geladen werden.';

/**
 * Lohnabrechnungen eines Mitarbeiters samt Jahr-/Monatsfilter. Geladen wird nur,
 * wenn der Reiter offen ist, ein Mitarbeiter gewählt ist und der Benutzer Löhne
 * sehen darf (Admin, Geschäftsführer oder Abteilung mit Lohn-Recht; der Server antwortet anderen mit 403).
 * `neuLaden` holt die Liste erneut, z. B. nach dem Nachtragen. Ein Wechsel bricht die alte Anfrage ab,
 * damit ihre späte Antwort die neuere Liste nicht überschreibt.
 */
export function useLohnabrechnungen(reiterOffen: boolean, darfLohnSehen: boolean, mitarbeiter: { id: number } | null) {
    const toast = useToast();
    const showError = toast.error;
    const [lohnabrechnungen, setLohnabrechnungen] = useState<Lohnabrechnung[]>([]);
    const [laedt, setLaedt] = useState(reiterOffen && mitarbeiter != null);
    const [filterJahr, setFilterJahr] = useState(ALLE);
    const [filterMonat, setFilterMonat] = useState(ALLE);
    const [stand, setStand] = useState(0);

    // Reiter geöffnet oder anderer Mitarbeiter: Ladeanzeige an, bevor der Effekt lädt.
    const [anlass, setAnlass] = useState({ reiterOffen, mitarbeiter });
    if (anlass.reiterOffen !== reiterOffen || anlass.mitarbeiter !== mitarbeiter) {
        setAnlass({ reiterOffen, mitarbeiter });
        if (reiterOffen && mitarbeiter) setLaedt(true);
    }

    useEffect(() => {
        if (!reiterOffen || !darfLohnSehen || !mitarbeiter) return;
        const abbruch = new AbortController();
        fetch(`/api/lohnabrechnungen/mitarbeiter/${mitarbeiter.id}`, { signal: abbruch.signal })
            .then(async (res) => {
                if (!res.ok) throw new Error(FEHLER);
                const liste = await res.json();
                if (!abbruch.signal.aborted) setLohnabrechnungen(liste);
            })
            .catch((error) => {
                if (abbruch.signal.aborted) return;
                console.error('Error loading payrolls', error);
                showError(FEHLER);
            })
            .finally(() => {
                if (!abbruch.signal.aborted) setLaedt(false);
            });
        return () => abbruch.abort();
    }, [reiterOffen, darfLohnSehen, mitarbeiter, showError, stand]);

    const neuLaden = useCallback(() => setStand(s => s + 1), []);

    return { lohnabrechnungen, laedt, filterJahr, setFilterJahr, filterMonat, setFilterMonat, neuLaden };
}

export type LohnabrechnungenDaten = ReturnType<typeof useLohnabrechnungen>;
