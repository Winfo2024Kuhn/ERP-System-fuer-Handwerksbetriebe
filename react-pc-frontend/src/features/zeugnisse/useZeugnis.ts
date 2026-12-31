import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { ladeZeugnis } from './zeugnisApi';
import type { Zeile, Zeugnis } from './zeugnisTypen';

const NACHLADEN_MS = 4000;
/** Danach (rund zwei Minuten) lädt nur noch der Knopf „Neu laden“. */
const MAX_VERSUCHE = 30;

/** Ein Werkstoffzeugnis mit seinen Teilen. Solange der Server noch liest, wird ruhig nachgeladen. */
export function useZeugnis(dokumentId: number) {
    const toast = useToast();
    const { daten, laedt, fehler, neuLaden, ersetze } = useGeladeneDaten<Zeugnis>(
        `zeugnis:${dokumentId}`, signal => ladeZeugnis(dokumentId, signal), toast.error, 'Das Werkstoffzeugnis konnte nicht geladen werden.',
    );
    const [versuche, setVersuche] = useState(0);
    // Ein anderes Dokument bleibt sonst bis zur Antwort stehen.
    const zeugnis = daten?.dokumentId === dokumentId ? daten : null;
    const zeugnisRef = useRef(zeugnis);
    useLayoutEffect(() => { zeugnisRef.current = zeugnis; });

    const liest = zeugnis?.stand === 'WIRD_GELESEN';
    const wartet = liest && !laedt && !fehler && versuche < MAX_VERSUCHE;
    useEffect(() => {
        if (!wartet) return;
        const timer = setTimeout(() => {
            setVersuche(v => v + 1);
            neuLaden();
        }, NACHLADEN_MS);
        return () => clearTimeout(timer);
    }, [wartet, neuLaden]);

    return {
        zeugnis,
        fehler,
        /** Es wird noch gelesen, aber von selbst kommt hier nichts mehr nach. */
        wartetNichtMehr: liest && (versuche >= MAX_VERSUCHE || !!fehler),
        neuLaden: () => { setVersuche(0); neuLaden(); },
        ersetze,
        /** Eine geänderte Zeile einsetzen, ohne neu zu laden. */
        ersetzeZeile: (zeile: Zeile) => {
            const stand = zeugnisRef.current;
            if (stand) ersetze({ ...stand, teile: stand.teile.map(t => ({ ...t, zeilen: t.zeilen.map(z => (z.id === zeile.id ? zeile : z)) })) });
        },
    };
}
