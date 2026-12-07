import { isoDatum } from '../../components/kasse/belegFormat';
import type { Kassenbuch } from '../../types';
import { useZeitraumDaten } from './useZeitraumDaten';

/**
 * Kassenbuch des Reiters „Kassenbuch“. Vorgabe ist der laufende Monat: Alle Bewegungen seit
 * Beginn wären nach ein paar Monaten unbrauchbar. Der Anfangsbestand stimmt trotzdem, der
 * Server summiert alles vor `von` in `saldoStart` auf.
 */
export function useKassenbuch(aktiv: boolean) {
    const heute = new Date();
    const kasse = useZeitraumDaten<Kassenbuch>({
        pfad: '/api/buchhaltung/kassenbuch',
        aktiv,
        vonStart: isoDatum(new Date(heute.getFullYear(), heute.getMonth(), 1)),
        bisStart: isoDatum(heute),
        fehlertext: 'Das Kassenbuch konnte nicht geladen werden.',
    });
    return { kassenbuch: kasse.daten, ...kasse };
}
