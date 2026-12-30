import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { useNachladeListe } from '../../../hooks/useNachladeListe';
import type { LieferungsZeile } from './wareneingangTypen';
import { istKeinRecht, lieferungenAdresse, wareneingangApi, type LieferungsFilter, type WareneingangZahl } from './wareneingangApi';

/** Lieferungen seitenweise. Lädt erst, wenn `aktiv` ist, und beginnt bei jeder Filteränderung vorne. */
export function useLieferungen(aktiv: boolean, filter: LieferungsFilter, meldeFehler: (text: string) => void) {
    return useNachladeListe<LieferungsZeile>(
        aktiv ? lieferungenAdresse(filter, 0) : null,
        (seite, signal) => wareneingangApi.seite(filter, seite, signal),
        meldeFehler,
    );
}

const KEIN_RECHT = 'KEIN_RECHT';

export interface WareneingangStand {
    /** Steht als Zahl am Reiter. `undefined`, solange sie nicht bekannt ist. */
    zuTun: number | undefined;
    /** Kontrolle am Handy eingeschaltet? `undefined`, solange es nicht bekannt ist. */
    erweitert: boolean | undefined;
    keinRecht: boolean;
    /** Beantwortet, auch mit einem Fehler. Vorher wäre unklar, ob die Liste geladen werden darf. */
    geprueft: boolean;
    neuLaden: () => void;
}

/** Was im Wareneingang zu tun ist. Ein fehlendes Recht ist kein Fehler, sondern ein eigener Zustand. */
export function useWareneingangStand(meldeFehler: (text: string) => void): WareneingangStand {
    const { daten, fehler, neuLaden } = useGeladeneDaten<WareneingangZahl | typeof KEIN_RECHT>('wareneingang-zahl', signal =>
        wareneingangApi.zahl(signal).catch((err: unknown) => {
            if (istKeinRecht(err)) return KEIN_RECHT;
            throw err;
        }), meldeFehler);
    const zahl = daten === KEIN_RECHT ? null : daten;
    return { zuTun: zahl?.zuTun, erweitert: zahl?.erweitert, keinRecht: daten === KEIN_RECHT, geprueft: daten !== null || fehler !== null, neuLaden };
}
