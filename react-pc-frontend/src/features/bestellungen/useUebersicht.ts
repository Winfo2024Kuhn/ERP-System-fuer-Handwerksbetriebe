import { useCallback, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { apiJson } from '../../lib/apiFehler';
import {
    MAX_ANZAHL, SEITEN_GROESSE, normalisiereUebersicht, ohneAbgelegte, uebersichtUrl, type UebersichtListen,
} from './bestellungenNachladen';
import type { DokumentenKette } from './ketteTypen';

const FEHLER = 'Bestellungen konnten nicht geladen werden.';
type Daten = UebersichtListen<DokumentenKette>;
interface Geladen { suche: string; liste: Daten }
/** Seit welchem Ladestand eine Karte versteckt ist; `laeuft` = der Server hat das Ablegen noch nicht bestätigt. */
type Versteckt = ReadonlyMap<string, 'laeuft' | Geladen | null>;

/**
 * Offene Bestellungen vom Server, stückweise („Mehr laden“ holt je 25 mehr). `suche = null` lädt nichts.
 * Beim Nachladen bleibt die Liste stehen, bei einem neuen Suchbegriff beginnt sie von vorne.
 *
 * Abgelegte Karten verschwinden sofort: `verstecke` vor der Anfrage, danach `bestaetige` (bis die
 * frische Liste da ist) oder `zeigeWieder`, wenn es nicht geklappt hat.
 */
export function useUebersicht(suche: string | null, heute: Date, meldeFehler: (text: string) => void) {
    const [angefragt, setAngefragt] = useState({ suche, anzahl: SEITEN_GROESSE });
    const [versteckt, setVersteckt] = useState<Versteckt>(() => new Map());
    if (angefragt.suche !== suche) setAngefragt({ suche, anzahl: SEITEN_GROESSE });

    const { daten: roh, laedt, veraltet, fehler, neuLaden } = useGeladeneDaten<Geladen>(
        suche === null ? null : `${angefragt.anzahl}|${suche}`,
        async signal => ({
            suche: suche ?? '',
            liste: normalisiereUebersicht<DokumentenKette>(await apiJson(uebersichtUrl({ anzahl: angefragt.anzahl, suche: suche ?? '' }), { signal }, FEHLER)),
        }),
        meldeFehler,
        FEHLER,
    );
    // Die Liste einer früheren Suche nie als Treffer der neuen zeigen
    const geladen = roh && roh.suche === suche ? roh : null;

    const daten = useMemo(() => {
        if (!geladen) return null;
        const ids = [...versteckt].filter(([, seit]) => seit === 'laeuft' || seit === geladen).map(([id]) => id);
        return ids.length > 0 ? ohneAbgelegte(geladen.liste, new Set(ids), heute) : geladen.liste;
    }, [geladen, versteckt, heute]);

    // Zwischen Klick und Antwort kann längst eine neue Liste da sein: immer mit dem jetzigen Stand arbeiten
    const jetzt = useRef(geladen);
    useLayoutEffect(() => { jetzt.current = geladen; });

    const setze = useCallback((ids: readonly string[], wert: 'laeuft' | Geladen | null | undefined) => {
        const stand = jetzt.current;
        setVersteckt(vorher => {
            // Was zu einer älteren Liste gehört, hat die neue schon berücksichtigt
            const neu = new Map([...vorher].filter(([, seit]) => seit === 'laeuft' || seit === stand));
            for (const id of ids) {
                if (wert === undefined) neu.delete(id);
                else neu.set(id, wert);
            }
            return neu;
        });
    }, []);

    const mehrLaden = () => {
        // Letzter Versuch gescheitert: dieselbe Menge noch einmal holen
        if (veraltet && fehler) neuLaden();
        else setAngefragt(vorher => ({ ...vorher, anzahl: Math.min(vorher.anzahl + SEITEN_GROESSE, MAX_ANZAHL) }));
    };

    return {
        daten,
        /** Es ist noch gar keine passende Liste da. */
        laedtErstmals: daten === null && laedt,
        laedt,
        laedtMehr: daten !== null && veraltet && laedt,
        fehler,
        kannMehr: angefragt.anzahl < MAX_ANZAHL || fehler !== null,
        mehrLaden,
        neuLaden,
        verstecke: useCallback((ids: readonly string[]) => setze(ids, 'laeuft'), [setze]),
        bestaetige: useCallback((ids: readonly string[]) => setze(ids, jetzt.current), [setze]),
        zeigeWieder: useCallback((ids: readonly string[]) => setze(ids, undefined), [setze]),
    };
}

export type Uebersicht = ReturnType<typeof useUebersicht>;
