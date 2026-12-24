import { useCallback, useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import type { UngespeichertWache } from '../../components/themen/useUngespeichert';
import { FIRMA_THEMEN, leseFirmaAdresse, schreibeFirmaAdresse, type FirmaOrt, type FirmaThema } from './firmaThemen';
import type { FirmaReiter } from './firmaTypen';

const schluessel = ({ reiter, thema }: FirmaOrt): string => `${reiter}/${thema}`;

/**
 * Offener Reiter und offenes Thema der Seite „Firma“, abgeglichen mit `?reiter=&unterreiter=`.
 * Vor jedem Wechsel fragt die Wache nach Ungespeichertem, auch wenn ihn ein Link oder „Zurück“
 * auslöst: Alle Themen teilen sich einen Entwurf, und nie soll ein unsichtbares Feld mitgespeichert werden.
 */
export function useFirmaOrt(wache: UngespeichertWache) {
    const [parameter, setParameter] = useSearchParams();
    const ziel = leseFirmaAdresse(parameter);
    const [ort, setOrt] = useState(ziel);
    /** Adresse beim letzten Rendern und die, zu der die Seite selbst wechselt. Nur eine fremde Änderung löst die Rückfrage aus. */
    const letzte = useRef(schluessel(ziel));
    const erwartet = useRef(schluessel(ziel));

    const schreibeAdresse = useCallback((neu: FirmaOrt) => {
        erwartet.current = schluessel(neu);
        setParameter(alt => schreibeFirmaAdresse(alt, neu.reiter, neu.thema), { replace: true });
    }, [setParameter]);

    /** Öffnet ein Thema ohne Rückfrage, z. B. das mit dem Eingabefehler. */
    const oeffne = useCallback((neu: FirmaOrt) => {
        setOrt(neu);
        schreibeAdresse(neu);
    }, [schreibeAdresse]);

    const wechsle = async (reiter: FirmaReiter, thema: FirmaThema = FIRMA_THEMEN[reiter][0].id): Promise<boolean> => {
        if (reiter === ort.reiter && thema === ort.thema) return true;
        const weiter = await wache.darfVerlassen(reiter === ort.reiter ? 'thema' : 'reiter');
        if (weiter) oeffne(leseFirmaAdresse(schreibeFirmaAdresse(new URLSearchParams(), reiter, thema)));
        return weiter;
    };

    useEffect(() => {
        const adresse = schluessel(ziel);
        if (adresse === letzte.current) return;
        letzte.current = adresse;
        if (adresse === erwartet.current) return;
        const antwort = wache.darfVerlassen('reiter');
        // Bis zur Antwort zeigt die Adresse weiter den offenen Ort. Nach einem „Nein“ ist dann nichts mehr
        // zurückzunehmen: Ein Routerwechsel an dieser Stelle würde einen angehaltenen Seitenwechsel abbrechen.
        if (antwort !== true) schreibeAdresse(ort);
        void Promise.resolve(antwort).then(weiter => { if (weiter) oeffne(ziel); });
    }, [ziel, ort, wache, oeffne, schreibeAdresse]);

    return { ort, wechsle, oeffne };
}
