import { useEffect, useState } from 'react';
import { LESE_GRENZE_MS } from '../../../components/dokumentPruefen/lesen';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import { ladeBelegHoch } from '../belegeApi';
import { kiLiest } from '../belegName';
import { useBelegDetail } from '../pruefen/useBelegDetail';

/**
 * Beleg hochladen und warten, bis die KI ihn gelesen hat: höchstens 90 Sekunden oder bis der Nutzer
 * selbst einträgt. Ab dem Hochladen liegt der Beleg im Eingang, verloren geht er nicht mehr.
 */
export function useBelegHochladen(onGeaendert: () => void) {
    const toast = useToast();
    const [datei, setDatei] = useState<File | null>(null);
    const [id, setId] = useState<number | null>(null);
    const [laedtHoch, setLaedtHoch] = useState(false);
    const [fehler, setFehler] = useState<string | null>(null);
    const [selbst, setSelbst] = useState(false);
    const detail = useBelegDetail(id);
    const { beleg } = detail;
    const liest = !selbst && (beleg === null || kiLiest(beleg));

    useEffect(() => {
        if (id === null || !liest) return;
        const grenze = setTimeout(() => setSelbst(true), LESE_GRENZE_MS);
        return () => clearTimeout(grenze);
    }, [id, liest]);

    const ladeHoch = async (neu: File) => {
        setDatei(neu);
        setFehler(null);
        setLaedtHoch(true);
        try {
            const angelegt = await ladeBelegHoch(neu);
            setId(angelegt.id);
            onGeaendert();
        } catch (err) {
            const text = fehlerText(err, 'Der Beleg konnte nicht hochgeladen werden.');
            setFehler(text);
            toast.error(text);
        } finally {
            setLaedtHoch(false);
        }
    };

    return {
        datei, laedtHoch, fehler, liest, ladeHoch,
        beleg, ladeFehler: detail.fehler, erneutLaden: detail.neuLaden,
        hochgeladen: id !== null,
        /** Nach dem Lesen vom Programm verworfen: Diese Art darf der Mitarbeiter nicht hochladen. */
        abgelehnt: beleg?.status === 'VERWORFEN',
        selbstEintragen: () => setSelbst(true),
        andereDatei: () => { setDatei(null); setFehler(null); },
    };
}
