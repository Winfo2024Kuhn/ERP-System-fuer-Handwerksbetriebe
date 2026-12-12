import { useCallback, useEffect, useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import type { AusgangsrechnungDto, EingangsrechnungDto } from './rechnungsuebersichtTypen';

export interface Filter {
    jahr: string;
    monat: string;
    suche: string;
}

const LADEFEHLER = 'Die Rechnungen konnten nicht geladen werden. Bitte „Aktualisieren“ klicken.';

function ladeListe<T>(url: string): Promise<T[]> {
    return fetch(url).then(res => {
        if (!res.ok) throw new Error(`HTTP ${res.status}`);
        return res.json() as Promise<T[]>;
    });
}

/**
 * Lädt Kunden- und Lieferantenrechnungen zum Filter, entprellt (500 ms) bei jeder Änderung.
 * Späte Antworten einer älteren Abfrage werden verworfen; Fehler kommen als Toast.
 */
export function useRechnungsuebersichtDaten({ jahr, monat, suche }: Filter) {
    const toast = useToast();
    const [ausgang, setAusgang] = useState<AusgangsrechnungDto[]>([]);
    const [eingang, setEingang] = useState<EingangsrechnungDto[]>([]);
    const [laedt, setLaedt] = useState(true);
    const anfrageNr = useRef(0);

    const neuLaden = useCallback(() => {
        const nr = ++anfrageNr.current;
        setLaedt(true);
        const params = new URLSearchParams();
        if (jahr) params.append('year', jahr);
        if (monat) params.append('month', monat);
        if (suche) params.append('search', suche);
        const query = params.toString() ? `?${params.toString()}` : '';

        return Promise.all([
            ladeListe<AusgangsrechnungDto>(`/api/rechnungsuebersicht/ausgang${query}`),
            ladeListe<EingangsrechnungDto>(`/api/rechnungsuebersicht/eingang${query}`),
        ])
            .then(([a, e]) => {
                if (nr !== anfrageNr.current) return;
                setAusgang(a);
                setEingang(e);
            })
            .catch(err => {
                if (nr !== anfrageNr.current) return;
                console.error('Rechnungsübersicht konnte nicht geladen werden:', err);
                toast.error(LADEFEHLER);
            })
            .finally(() => {
                if (nr === anfrageNr.current) setLaedt(false);
            });
    }, [jahr, monat, suche, toast]);

    useEffect(() => {
        const timer = setTimeout(() => { void neuLaden(); }, 500);
        return () => clearTimeout(timer);
    }, [neuLaden]);

    return { ausgang, eingang, laedt, neuLaden };
}
