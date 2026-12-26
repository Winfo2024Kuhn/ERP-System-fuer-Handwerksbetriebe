import { useRef, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import { MAX_MUSTERBILDER, verkleinereMusterbild, type Musterbild } from './musterBild';

interface MitId extends Musterbild {
    id: number;
}

/** Musterbilder der laufenden KI-Unterhaltung. Sie leben nur im Browser, bis der Bereich verlassen wird. */
export function useMusterbilder() {
    const toast = useToast();
    const [bilder, setBilder] = useState<MitId[]>([]);
    const [laedt, setLaedt] = useState(false);
    const naechsteId = useRef(1);

    /** `true`, wenn mindestens ein Bild dazugekommen ist. */
    const hinzufuegen = async (dateien: File[]): Promise<boolean> => {
        if (laedt) return false;
        const frei = MAX_MUSTERBILDER - bilder.length;
        const zuViel = dateien.slice(frei);
        setLaedt(true);
        const neue: MitId[] = [];
        for (const datei of dateien.slice(0, frei)) {
            try {
                neue.push({ ...await verkleinereMusterbild(datei), id: naechsteId.current++ });
            } catch (err) {
                toast.error(fehlerText(err, 'Das Bild konnte nicht gelesen werden.'));
            }
        }
        if (zuViel.length > 0) toast.error(`Es gehen höchstens ${MAX_MUSTERBILDER} Bilder. Nicht dabei: ${zuViel.map((d) => d.name).join(', ')}`);
        setBilder((bisher) => [...bisher, ...neue]);
        setLaedt(false);
        return neue.length > 0;
    };

    const entfernen = (id: number) => setBilder((bisher) => bisher.filter((b) => b.id !== id));

    return { bilder, laedt, hinzufuegen, entfernen };
}
