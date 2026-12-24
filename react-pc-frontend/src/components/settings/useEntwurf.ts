import { useState } from 'react';
import { fehlerText } from '../../lib/apiFehler';
import { useToast } from '../ui/toast';

interface SpeicherTexte<T> {
    erfolg: string | ((neu: T) => string);
    /** Meldung, wenn der Server keine eigene liefert. */
    fehler: string;
}

/** Gespeicherter Stand, z. B. eine ganze `Einstellung` oder ein Teil davon. */
interface Stand<T> {
    wert: T | null;
    setWert: (neu: T) => void;
}

interface EntwurfOptionen<T> {
    onSaved?: () => void;
    /** Gelten zwei Werte als gleich? Standard: gleicher Inhalt. */
    gleich?: (a: T, b: T) => boolean;
}

const gleicherInhalt = (a: unknown, b: unknown) => JSON.stringify(a) === JSON.stringify(b);

/**
 * Entwurf einer Karte über dem gespeicherten Stand. Erst „Speichern“ ändert
 * den Stand, ein Fehler lässt den Entwurf stehen. Wird neu geladen, beginnt
 * der Entwurf wieder beim Stand des Servers.
 */
export function useEntwurf<T>({ wert: stand, setWert }: Stand<T>, { onSaved, gleich = gleicherInhalt }: EntwurfOptionen<T> = {}) {
    const toast = useToast();
    const [entwurf, setEntwurf] = useState<{ basis: T | null; wert: T } | null>(null);
    const [speichert, setSpeichert] = useState(false);
    const [fehler, setFehler] = useState('');

    const offen = entwurf && entwurf.basis === stand ? entwurf.wert : null;
    const wert = offen ?? stand;
    const geaendert = offen !== null && stand !== null && !gleich(offen, stand);

    const aendern = (neu: T) => {
        setEntwurf({ basis: stand, wert: neu });
        setFehler('');
    };
    const verwerfen = () => {
        setEntwurf(null);
        setFehler('');
    };
    /** Fehler im Formular und als Toast, z. B. aus der Prüfung vor dem Speichern. */
    const melde = (text: string) => {
        setFehler(text);
        toast.error(text);
    };

    /** Liefert den neuen Stand oder den Fehler, damit die Karte z. B. einen Konflikt (409) erkennt. */
    const speichern = async (put: (wert: T) => Promise<T>, texte: SpeicherTexte<T>): Promise<{ neu: T } | { fehler: unknown }> => {
        if (wert === null || speichert) return { fehler: null };
        setSpeichert(true);
        setFehler('');
        try {
            const neu = await put(wert);
            setWert(neu);
            setEntwurf(null);
            toast.success(typeof texte.erfolg === 'string' ? texte.erfolg : texte.erfolg(neu));
            onSaved?.();
            return { neu };
        } catch (err) {
            melde(fehlerText(err, texte.fehler));
            return { fehler: err };
        } finally {
            setSpeichert(false);
        }
    };

    return { wert, geaendert, speichert, fehler, aendern, verwerfen, melde, speichern };
}
