import { useCallback, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { fehlerText } from '../../../lib/apiFehler';
import { heuteIso } from '../../../lib/datum';
import { ladeErwartet, speichereZaehlung } from '../kasseApi';
import { LEERE_ZAEHLUNG, stueckelungVon, summeVon, unterschied, zaehlHindernis, type Anzahlen } from './zaehlung';

/** Eingaben und Speichern einer Zählung, für „Kasse zählen“ und den Monatsabschluss gleich. */
export function useZaehlung(onGespeichert: () => void) {
    const toast = useToast();
    const [stichtag, setStichtag] = useState(heuteIso());
    const [anzahlen, merkeAnzahlen] = useState<Anzahlen>(LEERE_ZAEHLUNG);
    const [beruehrt, setBeruehrt] = useState(false);
    const [grund, setGrund] = useState('');
    const [ausbuchen, setAusbuchen] = useState(true);
    const [speichert, setSpeichert] = useState(false);
    const { daten, veraltet } = useGeladeneDaten(stichtag || null, useCallback((signal: AbortSignal) => ladeErwartet(stichtag, signal), [stichtag]), toast.error);

    const gezaehlt = summeVon(anzahlen);
    const erwartet = veraltet ? null : daten?.rechnerischerBestand ?? null;
    const differenz = unterschied(gezaehlt, erwartet);
    const hindernis = stichtag ? zaehlHindernis({ anzahlen, differenz, grund, beruehrt }) : 'Der Tag fehlt noch.';

    const speichere = () => {
        setSpeichert(true);
        speichereZaehlung({ stichtag, stueckelung: stueckelungVon(anzahlen), bemerkung: grund.trim() || null, differenzBuchen: ausbuchen }).then(
            () => {
                setSpeichert(false);
                toast.success(!differenz ? 'Zählung gespeichert. Die Kasse stimmt.' : ausbuchen ? 'Zählung gespeichert, Unterschied ausgebucht.' : 'Zählung gespeichert, Unterschied bleibt stehen.');
                onGespeichert();
            },
            (err: unknown) => { setSpeichert(false); toast.error(fehlerText(err, 'Die Zählung konnte nicht gespeichert werden.')); },
        );
    };
    return {
        stichtag, setStichtag, anzahlen, setAnzahlen: (neu: Anzahlen) => { merkeAnzahlen(neu); setBeruehrt(true); }, beruehrt,
        grund, setGrund, ausbuchen, setAusbuchen, gezaehlt, erwartet, differenz, hindernis, speichert, speichere,
    };
}

export type Zaehlung = ReturnType<typeof useZaehlung>;
