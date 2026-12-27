import { useState } from 'react';
import type { KalenderTag } from './kalenderTypen';

/** Welcher Tag ist offen? In einem abgeschlossenen Monat fragt der Kalender erst nach. */
export function useTagesansicht(monatAbgeschlossen: boolean) {
    const [tag, setTag] = useState<KalenderTag | null>(null);
    /** Tag, für den gerade der Hinweis „Monatsabschluss ist festgeschrieben“ offen ist. */
    const [rueckfrage, setRueckfrage] = useState<KalenderTag | null>(null);
    const [monatNurAnsehen, setMonatNurAnsehen] = useState(false);

    return {
        tag, rueckfrage, monatNurAnsehen,
        oeffnen: (neu: KalenderTag) => {
            if (monatAbgeschlossen) {
                setRueckfrage(neu);
                return;
            }
            setMonatNurAnsehen(false);
            setTag(neu);
        },
        schliessen: () => setTag(null),
        rueckfrageAbbrechen: () => setRueckfrage(null),
        nurAnsehen: () => {
            setMonatNurAnsehen(true);
            setTag(rueckfrage);
            setRueckfrage(null);
        },
        /** Der Monat ist wieder offen: der wartende bzw. offene Tag lässt sich bearbeiten. */
        monatIstOffen: () => {
            setMonatNurAnsehen(false);
            if (rueckfrage) setTag(rueckfrage);
            setRueckfrage(null);
        },
    };
}
