import { useCallback, useEffect } from 'react';
import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import type { Beleg } from '../../../types';
import { ladeBeleg } from '../belegeApi';
import { kiLiest } from '../belegName';
import { KI_NACHFRAGE_MS } from '../useBelegListe';

/**
 * Ein Beleg mit allen Angaben (die Liste liefert Positionen und Anhänge nicht mit). Solange die KI
 * noch liest, fragt der Hook alle 4 s nach; das Formular übernimmt den neuen Stand nur unberührt.
 */
export function useBelegDetail(id: number | null) {
    const toast = useToast();
    const { daten, veraltet, laedt, fehler, neuLaden, ersetze } = useGeladeneDaten<Beleg>(
        id === null ? null : String(id), useCallback((signal: AbortSignal) => ladeBeleg(id!, signal), [id]), toast.error, 'Der Beleg konnte nicht geöffnet werden.');
    const beleg = veraltet ? null : daten;

    useEffect(() => {
        if (!beleg || !kiLiest(beleg)) return;
        const abbruch = new AbortController();
        const timer = setInterval(() => {
            ladeBeleg(beleg.id, abbruch.signal)
                .then((neu) => { if (!abbruch.signal.aborted) ersetze(neu); })
                // Nachfragen im Hintergrund: Ein Fehlschlag wartet auf den nächsten Takt.
                .catch(() => undefined);
        }, KI_NACHFRAGE_MS);
        return () => { clearInterval(timer); abbruch.abort(); };
    }, [beleg, ersetze]);

    return { beleg, laedt, fehler, neuLaden };
}
