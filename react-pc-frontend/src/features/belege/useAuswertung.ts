import { isoDatum } from '../../components/kasse/belegFormat';
import type { Auswertung } from '../../types';
import { useZeitraumDaten } from './useZeitraumDaten';

/** Auswertung nach Sachkonten für den Reiter „Auswertung“; Vorgabe: Jahresanfang bis heute. */
export function useAuswertung(aktiv: boolean) {
    const heute = new Date();
    const auswertung = useZeitraumDaten<Auswertung>({
        pfad: '/api/buchhaltung/auswertung',
        aktiv,
        vonStart: isoDatum(new Date(heute.getFullYear(), 0, 1)),
        bisStart: isoDatum(heute),
        fehlertext: 'Die Auswertung konnte nicht geladen werden.',
    });
    return { auswertung: auswertung.daten, ...auswertung };
}
