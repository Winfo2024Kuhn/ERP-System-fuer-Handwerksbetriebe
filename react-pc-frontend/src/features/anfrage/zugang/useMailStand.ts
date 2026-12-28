import { useCallback, useState } from 'react';
import type { AnfrageDetail } from '../../../types';
import { vergissVerlaeufe } from '../../email/verlaufVorrat';

type Vorgang = Pick<AnfrageDetail, 'id' | 'emailAnzahl'>;

/**
 * Neue Mails, die der Kopf der Anfrage verschickt hat: `signal` lässt den E-Mail-Reiter neu laden. `zaehleNach` holt
 * nur die Zahl am Reiter; die Anfrage selbst bleibt unberührt, damit ein offenes Bearbeiten-Fenster nichts verliert.
 */
export function useMailStand(anfrage: Vorgang) {
    const [signal, setSignal] = useState(0);
    /** Gilt nur für genau die Fassung der Anfrage, zu der nachgezählt wurde. */
    const [nachgezaehlt, setNachgezaehlt] = useState<{ fuer: Vorgang; anzahl: number } | null>(null);

    const neueMail = useCallback(() => {
        vergissVerlaeufe();
        setSignal(n => n + 1);
    }, []);

    const zaehleNach = useCallback(() => {
        // Scheitert das, bleibt die alte Zahl stehen; der Reiter selbst zeigt die Mail trotzdem.
        fetch(`/api/anfragen/${encodeURIComponent(anfrage.id)}`)
            .then(async res => {
                if (!res.ok) return;
                const { emailAnzahl } = await res.json() as Vorgang;
                if (typeof emailAnzahl === 'number') setNachgezaehlt({ fuer: anfrage, anzahl: emailAnzahl });
            })
            .catch(() => undefined);
    }, [anfrage]);

    return {
        signal,
        emailAnzahl: nachgezaehlt?.fuer === anfrage ? nachgezaehlt.anzahl : anfrage.emailAnzahl ?? 0,
        neueMail,
        zaehleNach,
    };
}
