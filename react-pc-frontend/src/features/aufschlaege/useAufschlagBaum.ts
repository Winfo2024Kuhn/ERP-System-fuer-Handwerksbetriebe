import { useCallback, useMemo, useState } from 'react';
import { sichtbareZeilen } from '../../lib/ordnerBaum';
import { startAufgeklappt, sucheOrdner, vorfahrenVon, type AufschlagBaum, type ZeilenId } from './aufschlagRechnung';

/** Welche Ordner aufgeklappt sind und welche Zeilen die Suche übrig lässt. */
export function useAufschlagBaum(baum: AufschlagBaum) {
    /** `null`: noch nichts geklickt, es gilt der Zustand beim Öffnen. */
    const [auf, setAuf] = useState<ReadonlySet<number> | null>(null);
    const [suche, setSuche] = useState('');
    /** `key` des Suchfelds: Ein neues Feld verwirft Text, der noch auf die Entprellung wartet. */
    const [suchFeldNr, setSuchFeldNr] = useState(0);
    /** Während einer Suche von Hand auf- oder zugeklappt; danach gilt wieder der Stand davor. */
    const [aufInSuche, setAufInSuche] = useState<ReadonlySet<number> | null>(null);

    const start = useMemo(() => startAufgeklappt(baum), [baum]);
    const treffer = useMemo(() => (suche.trim() ? sucheOrdner(baum, suche) : null), [baum, suche]);
    const aufgeklappt = treffer ? aufInSuche ?? treffer.aufgeklappt : auf ?? start;
    const zeilen = useMemo(() => sichtbareZeilen(baum, aufgeklappt, treffer?.sichtbar), [baum, aufgeklappt, treffer]);

    const sucht = treffer !== null;
    const trefferAuf = treffer?.aufgeklappt;
    const umschalten = useCallback((id: number) => {
        const wechsel = (alt: ReadonlySet<number>) => {
            const neu = new Set(alt);
            if (!neu.delete(id)) neu.add(id);
            return neu;
        };
        if (trefferAuf) setAufInSuche((alt) => wechsel(alt ?? trefferAuf));
        else setAuf((alt) => wechsel(alt ?? start));
    }, [start, trefferAuf]);

    const setzeAlle = (offen: boolean) => {
        const neu = new Set(offen ? baum.byId.keys() : []);
        if (sucht) setAufInSuche(neu);
        else setAuf(neu);
    };

    const sucheSetzen = useCallback((text: string) => {
        setSuche(text);
        setAufInSuche(null);
    }, []);

    /** Holt Zeilen her, die zugeklappt oder weggefiltert sind, und hält sie auch gegen einen noch wartenden Suchtext. */
    const zeige = (ids: readonly ZeilenId[]) => {
        sucheSetzen('');
        setSuchFeldNr((nr) => nr + 1);
        setAuf((alt) => new Set([...(alt ?? start), ...vorfahrenVon(baum, ids)]));
    };

    return { zeilen, suche, suchFeldNr, sucht, sucheSetzen, umschalten, setzeAlle, zeige };
}
