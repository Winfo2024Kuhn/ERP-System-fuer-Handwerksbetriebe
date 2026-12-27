import { useEffect, useLayoutEffect, useRef } from 'react';
import { useSearchParams } from 'react-router-dom';
import { heuteIso } from '../../lib/datum';
import { linkZiel } from './ablauf';

interface Ziele {
    onNeu: (mitarbeiterId: string, beginn: string) => void;
    onMeldung: (id: number) => void;
}

/** Links aus der Glocke. Danach verschwinden die Werte aus der Adresse, damit ein Neuladen nichts wieder öffnet. */
export function useKrankmeldungLink(ziele: Ziele) {
    const [params, setParams] = useSearchParams();
    const aktuell = useRef(ziele);
    useLayoutEffect(() => { aktuell.current = ziele; });
    useEffect(() => {
        if (params.size === 0) return;
        const ziel = linkZiel(params, heuteIso());
        setParams({}, { replace: true });
        if (ziel?.art === 'neu') aktuell.current.onNeu(ziel.mitarbeiterId, ziel.beginn);
        if (ziel?.art === 'meldung') aktuell.current.onMeldung(ziel.id);
    }, [params, setParams]);
}
