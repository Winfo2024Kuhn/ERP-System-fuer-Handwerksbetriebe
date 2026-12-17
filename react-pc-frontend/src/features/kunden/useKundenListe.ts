import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import type { KundeDetail } from '../../types';
import { KUNDEN_SEITE, LEERE_FILTER, type KundenFilter } from './kundenFilter';

/**
 * Kundenübersicht seitenweise vom Server (`GET /api/kunden?page&size&q&nummer&ort&typ&gesperrte&kundenart&angabenFehlen`).
 * Filtern springt auf Seite 1, späte Antworten alter Abfragen werden verworfen, und wer hinter
 * der letzten Seite steht (z. B. nach dem Löschen), springt auf die letzte gültige zurück.
 */
export function useKundenListe() {
    const [kunden, setKunden] = useState<KundeDetail[]>([]);
    const [total, setTotal] = useState(0);
    const [page, setPage] = useState(0);
    const [loading, setLoading] = useState(true);
    const [filters, setFilters] = useState<KundenFilter>(LEERE_FILTER);
    const totalPages = Math.max(1, Math.ceil(total / KUNDEN_SEITE));

    // Laufende Ladevorgänge durchnummerieren: beim schnellen Tippen darf eine späte Antwort
    // auf eine alte Filter-/Seiten-Kombination die aktuelle Liste nicht überschreiben.
    const ladeVorgangRef = useRef(0);

    // Andere Seite oder andere Filter: Ladeanzeige an, bevor der Effekt neu lädt.
    const [geladeneAbfrage, setGeladeneAbfrage] = useState({ page, filters });
    if (geladeneAbfrage.page !== page || geladeneAbfrage.filters !== filters) {
        setGeladeneAbfrage({ page, filters });
        setLoading(true);
    }

    // Promise-Kette: Zustand wird erst gesetzt, wenn die Antwort da ist.
    const fetchKunden = useCallback(() => {
        const ladeVorgang = ++ladeVorgangRef.current;
        const istAktuell = () => ladeVorgangRef.current === ladeVorgang;
        const params = new URLSearchParams();
        params.set('page', String(page));
        params.set('size', String(KUNDEN_SEITE));
        Object.entries(filters).forEach(([key, value]) => {
            if (value) params.set(key, value);
        });

        return fetch(`/api/kunden?${params.toString()}`)
            .then(async (res) => {
                if (!res.ok) throw new Error('Laden fehlgeschlagen');
                const data = await res.json();
                if (!istAktuell()) return;
                setKunden(Array.isArray(data?.kunden) ? data.kunden : []);
                setTotal(typeof data?.gesamt === 'number' ? data.gesamt : 0);
            })
            .catch((err) => {
                console.warn('Kunden konnten nicht geladen werden', err);
                if (!istAktuell()) return;
                setKunden([]);
                setTotal(0);
            })
            .finally(() => {
                if (istAktuell()) setLoading(false);
            });
    }, [page, filters]);

    const neuLaden = () => {
        setLoading(true);
        void fetchKunden();
    };

    useEffect(() => {
        void fetchKunden();
    }, [fetchKunden]);

    // Erst nach dem Laden: währenddessen ist `total` noch der alte Wert.
    if (!loading && page > totalPages - 1) {
        setPage(totalPages - 1);
    }

    const filterAendern = (field: keyof KundenFilter, value: string) => {
        setFilters(prev => ({ ...prev, [field]: value }));
        setPage(0);
    };

    const filterZuruecksetzen = () => {
        setFilters(LEERE_FILTER);
        setPage(0);
    };

    const statusText = useMemo(() => {
        if (loading) return 'Kunden werden geladen...';
        if (total === 0) return 'Keine Kunden gefunden.';
        const start = page * KUNDEN_SEITE + 1;
        const end = Math.min(start + kunden.length - 1, total);
        return `Zeige ${start}-${end} von ${total} Kunden`;
    }, [loading, total, page, kunden.length]);

    return {
        kunden, loading, setLoading, neuLaden,
        page, setPage, totalPages, statusText,
        filters, filterAendern, filterZuruecksetzen,
    };
}
