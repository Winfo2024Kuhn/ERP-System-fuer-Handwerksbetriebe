import { useEffect, useMemo, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { apiJson } from '../../lib/apiFehler';

const LADEN_FEHLER = 'Die E-Mail-Endungen des Lieferanten konnten nicht geladen werden.';

interface Geladen {
    runde: number;
    domains: string[];
}

/**
 * Bekannte E-Mail-Endungen eines Lieferanten (`/api/lieferanten/{id}/email-domains`,
 * Haupt-Endung zuerst), gelernt aus seinen Adressen und denen der Ansprechpartner.
 * Geladen wird je Öffnen des Dialogs (`runde`), bei `null` gar nicht. Bis zur Antwort
 * und bei einem Fehler gilt die Endung der Haupt-E-Mail; späte Antworten fallen weg.
 */
export function useLieferantEmailDomains(lieferantId: number, hauptDomain: string, runde: number | null): string[] {
    const toast = useToast();
    const [geladen, setGeladen] = useState<Geladen | null>(null);
    const rueckfall = useMemo(() => (hauptDomain ? [hauptDomain] : []), [hauptDomain]);

    useEffect(() => {
        if (runde === null) return;
        const abbruch = new AbortController();
        apiJson<{ domains?: unknown }>(`/api/lieferanten/${lieferantId}/email-domains`, { signal: abbruch.signal }, LADEN_FEHLER)
            .then(antwort => {
                if (abbruch.signal.aborted) return;
                const domains = Array.isArray(antwort?.domains)
                    ? antwort.domains.filter((d): d is string => typeof d === 'string' && d.trim() !== '')
                    : [];
                setGeladen({ runde, domains });
            })
            .catch(() => {
                if (abbruch.signal.aborted) return;
                toast.error(LADEN_FEHLER);
            });
        return () => abbruch.abort();
    }, [lieferantId, runde, toast]);

    if (runde !== null && geladen?.runde === runde && geladen.domains.length > 0) return geladen.domains;
    return rueckfall;
}
