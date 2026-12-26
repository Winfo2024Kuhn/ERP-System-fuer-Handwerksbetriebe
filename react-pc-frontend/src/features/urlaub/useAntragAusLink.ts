import { useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { scrolleMittigInDenBlick } from '../../lib/scrollInDenBlick';
import type { AntragStatus } from './meinUrlaubApi';
import { istAntragStatus } from './urlaubsTexte';

const HERVORHEBUNG = ['ring-2', 'ring-rose-400', 'ring-offset-2'];
const HERVORHEBUNG_MS = 2400;

/**
 * Link aus der Glocke (`?status=…&antragId=…`): stellt den Stand ein und hebt den Antrag kurz
 * hervor, sobald er in der Liste steht (`data-antrag-id`). Danach verschwindet beides aus der
 * Adresse, damit ein Neuladen nicht wieder hinspringt.
 */
export function useAntragAusLink(sichtbareIds: number[], onStatus: (status: AntragStatus) => void) {
    const [params, setParams] = useSearchParams();
    const [fokusId, setFokusId] = useState<number | null>(() => Number(params.get('antragId')) || null);
    const [verarbeitet, setVerarbeitet] = useState(params);
    if (verarbeitet !== params) {
        setVerarbeitet(params);
        const status = params.get('status');
        const id = Number(params.get('antragId'));
        if (istAntragStatus(status)) onStatus(status);
        if (id) setFokusId(id);
    }
    useEffect(() => {
        if (params.size > 0) setParams({}, { replace: true });
    }, [params, setParams]);

    const da = fokusId !== null && sichtbareIds.includes(fokusId);
    useEffect(() => {
        if (!da) return;
        let aus = 0;
        const an = window.setTimeout(() => {
            const karte = document.querySelector<HTMLElement>(`[data-antrag-id="${fokusId}"]`);
            if (!karte) return setFokusId(null);
            scrolleMittigInDenBlick(karte);
            karte.classList.add(...HERVORHEBUNG);
            aus = window.setTimeout(() => {
                karte.classList.remove(...HERVORHEBUNG);
                setFokusId(null);
            }, HERVORHEBUNG_MS);
        }, 80);
        return () => { window.clearTimeout(an); window.clearTimeout(aus); };
    }, [da, fokusId]);
}
