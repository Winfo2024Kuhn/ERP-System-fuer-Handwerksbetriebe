import { useEffect, useRef, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { useEntprellterWert } from '../../../hooks/useEntprellterWert';
import { fehlerText } from '../../../lib/apiFehler';
import { ladeBgJahr } from './bgBeitragApi';
import type { BgJahr } from './bgBeitragTypen';

const WARTEZEIT_MS = 400;

/**
 * Lädt ein Jahr der BG-Beiträge (Lohnsumme laut Lohnabrechnungen, vorhandener Bescheid) entprellt nach.
 * Späte Antworten für ein älteres Jahr werden verworfen. Gibt nur die Zeile des aktuell gewählten Jahres zurück.
 */
export function useBgJahr(jahr: number | null, onGeladen: (zeile: BgJahr) => void): BgJahr | null {
    const toast = useToast();
    const entprellt = useEntprellterWert(jahr, WARTEZEIT_MS);
    const [zeile, setZeile] = useState<BgJahr | null>(null);
    const rueckruf = useRef({ onGeladen, toast });
    useEffect(() => { rueckruf.current = { onGeladen, toast }; });

    useEffect(() => {
        if (entprellt == null) return;
        const abbruch = new AbortController();
        ladeBgJahr(entprellt, abbruch.signal)
            .then(geladen => {
                if (abbruch.signal.aborted) return;
                setZeile(geladen);
                rueckruf.current.onGeladen(geladen);
            })
            .catch((err: unknown) => {
                if (abbruch.signal.aborted) return;
                rueckruf.current.toast.error(fehlerText(err, 'Das Jahr konnte nicht geladen werden.'));
            });
        return () => abbruch.abort();
    }, [entprellt]);

    return zeile !== null && zeile.jahr === jahr ? zeile : null;
}
