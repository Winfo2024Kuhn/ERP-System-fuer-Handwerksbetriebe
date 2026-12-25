import { useEffect, useRef, useState } from 'react';
import { BelegDetailModal } from '../../../components/kasse/BelegDetailModal';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import type { Beleg } from '../../../types';
import { ladeBeleg } from '../../belege/belegeApi';
import { useBuchhaltungStammdaten } from '../../belege/useBuchhaltungStammdaten';

interface Props {
    belegId: number;
    onClose: () => void;
    /** Beleg gespeichert, verworfen oder storniert. */
    onGeaendert: () => void;
}

/** Prüf-Fenster aus „Belege & Kasse“ für einen einzelnen Beleg. Lädt Beleg, Konten und Zahlungsarten erst beim Öffnen. */
export function BelegPruefenFenster({ belegId, onClose, onGeaendert }: Props) {
    const toast = useToast();
    const { sachkonten, zahlungsarten } = useBuchhaltungStammdaten();
    const [beleg, setBeleg] = useState<Beleg | null>(null);
    const schliessen = useRef(onClose);
    useEffect(() => { schliessen.current = onClose; }, [onClose]);

    useEffect(() => {
        const abbruch = new AbortController();
        ladeBeleg(belegId, abbruch.signal)
            .then(geladen => { if (!abbruch.signal.aborted) setBeleg(geladen); })
            .catch((err: unknown) => {
                if (abbruch.signal.aborted) return;
                toast.error(fehlerText(err, 'Der Beleg konnte nicht geöffnet werden.'));
                schliessen.current();
            });
        return () => abbruch.abort();
    }, [belegId, toast]);

    if (!beleg) return null;
    return <BelegDetailModal beleg={beleg} sachkonten={sachkonten} zahlungsarten={zahlungsarten} onClose={onClose} onSaved={onGeaendert} onDeleted={onGeaendert} />;
}
