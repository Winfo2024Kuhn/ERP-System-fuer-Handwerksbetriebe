import { useCallback, useEffect, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import type { Beleg } from '../../types';
import { ladeBeleg } from './belegeApi';

/** `?belegId=` aus der Adresse, wenn es eine gültige Nummer ist. */
function belegIdAusAdresse(): number | null {
    const id = Number(new URLSearchParams(window.location.search).get('belegId'));
    return Number.isInteger(id) && id > 0 ? id : null;
}

/**
 * Welcher Beleg gerade im Prüfdialog offen ist. Geöffnet wird über die Nummer: Der Beleg
 * kommt vom Server (`GET /api/buchhaltung/belege/{id}`), nicht aus der geladenen Liste –
 * die enthält nur eine Seite. Ein offener Punkt aus dem Steuerberater-Paket landet über
 * `?belegId=` direkt hier; danach verschwindet der Parameter, damit der Dialog nach einem
 * bewussten Schließen nicht erneut aufgeht.
 */
export function useBelegOeffnen() {
    const toast = useToast();
    const [offen, setOffen] = useState<Beleg | null>(null);

    const oeffne = useCallback((id: number) => {
        ladeBeleg(id)
            .then(setOffen)
            .catch((err: unknown) => toast.error(fehlerText(err, 'Der Beleg konnte nicht geöffnet werden.')));
    }, [toast]);

    useEffect(() => {
        const id = belegIdAusAdresse();
        if (id === null) return;
        // Nur belegId entfernen: andere Parameter, Anker und der Verlaufsstand des Routers bleiben.
        const params = new URLSearchParams(window.location.search);
        params.delete('belegId');
        const rest = params.toString();
        window.history.replaceState(window.history.state, '', `${window.location.pathname}${rest ? `?${rest}` : ''}${window.location.hash}`);
        oeffne(id);
    }, [oeffne]);

    const schliesse = useCallback(() => setOffen(null), []);
    /** Beleg aus der Liste direkt zeigen; der Dialog lädt die vollen Angaben selbst nach. */
    const zeige = useCallback((beleg: Beleg) => setOffen(beleg), []);
    return { offen, oeffne, zeige, schliesse };
}
