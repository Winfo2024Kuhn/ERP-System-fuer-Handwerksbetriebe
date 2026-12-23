import { useCallback, useRef, useState } from 'react';
import { vorlageHatLeistungPlatzhalter } from './leistungFrageRegeln';
import { KEINE_LEISTUNGSZEIT, type Leistungszeit } from './leistungszeit';

/**
 * Leistungsdatum des offenen Dokuments. `leistungRef` ist der synchrone Spiegel
 * (wie `datumRef`): Der Versand setzt den Wert und speichert, bucht und druckt
 * im selben Tick, noch vor dem nächsten Rendern.
 */
export function useLeistungsdatum() {
    const [leistung, setLeistung] = useState<Leistungszeit>(KEINE_LEISTUNGSZEIT);
    const leistungRef = useRef<Leistungszeit>(KEINE_LEISTUNGSZEIT);
    const setzeLeistung = useCallback((neu: Leistungszeit) => {
        leistungRef.current = neu;
        setLeistung(neu);
    }, []);

    /** Werte, die der Nutzer selbst über Chip oder Summenzeile gesetzt hat. */
    const bewusstRef = useRef(new WeakSet<Leistungszeit>());
    const merkeBewusst = useCallback((wert: Leistungszeit) => { bewusstRef.current.add(wert); }, []);
    const istBewusst = useCallback((wert: Leistungszeit) => bewusstRef.current.has(wert), []);

    /** Hat die Briefvorlage den Platzhalter? null, solange sie nicht geladen ist. */
    const [vorlageMitPlatzhalter, setVorlageMitPlatzhalter] = useState<boolean | null>(null);
    const merkeVorlage = useCallback((felder: readonly { content?: string }[] | null) => {
        setVorlageMitPlatzhalter(felder && vorlageHatLeistungPlatzhalter(felder));
    }, []);

    return { leistung, leistungRef, setzeLeistung, merkeBewusst, istBewusst, vorlageMitPlatzhalter, merkeVorlage };
}
