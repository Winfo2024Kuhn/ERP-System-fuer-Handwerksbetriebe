import { useCallback, useEffect, useId, useState } from 'react';
import { useToast } from '../../../components/ui/toast';

/** Länger als beim Löschen. Wer länger liest, nimmt den Knopf über dem Text. */
const RUECKGAENGIG_MS = 12_000;

/**
 * Setzt einen KI-Text ein und bietet „Rückgängig“ an: als Meldung und, solange der Text danach
 * unverändert im Feld steht, dauerhaft über `rueckgaengig`. Hat der Nutzer weitergeschrieben,
 * geht das nicht verloren: Es lässt sich über die Meldung genauso wieder zurückholen.
 *
 * @param inhalt gemerkter Feldinhalt, wie ihn `lese()` nach jeder Änderung liefert
 */
export function useKiRueckgaengig(lese: () => string, setze: (html: string) => void, inhalt: string) {
    const toast = useToast();
    const schluessel = useId();
    /** Letzte KI-Änderung: Text davor und danach. */
    const [letzte, setLetzte] = useState<{ vorher: string; nachher: string } | null>(null);
    useEffect(() => () => toast.schliessen(schluessel), [toast, schluessel]);

    /** Wechselt auf `ziel`; steht etwas anderes da als `erwartet`, hat der Nutzer dazwischen geschrieben. */
    const wechsle = useCallback((ziel: string, erwartet: string) => {
        const zurueck = (html: string, soll: string) => {
            toast.schliessen(schluessel);
            setLetzte(null);
            const jetzt = lese();
            setze(html);
            if (jetzt === soll) return;
            const danach = lese();
            toast.info('Dein Text von vorher ist wieder da. Was du danach geschrieben hast, kannst du zurückholen.', {
                aktion: { label: 'Zurückholen', onClick: () => zurueck(jetzt, danach) }, dauerMs: RUECKGAENGIG_MS, schluessel,
            });
        };
        zurueck(ziel, erwartet);
    }, [lese, setze, toast, schluessel]);

    const einsetzen = useCallback((neuesHtml: string, meldung: string) => {
        toast.schliessen(schluessel);
        const vorher = lese();
        setze(neuesHtml);
        const nachher = lese();
        setLetzte({ vorher, nachher });
        toast.success(meldung, {
            aktion: { label: 'Rückgängig', onClick: () => wechsle(vorher, nachher) }, dauerMs: RUECKGAENGIG_MS, schluessel,
        });
    }, [lese, setze, toast, schluessel, wechsle]);

    return {
        einsetzen,
        rueckgaengig: letzte && inhalt === letzte.nachher ? () => wechsle(letzte.vorher, letzte.nachher) : null,
    };
}
