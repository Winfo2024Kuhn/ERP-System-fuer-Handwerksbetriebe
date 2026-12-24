import { useRef, useState, type MutableRefObject } from 'react';
import type { AusgangsGeschaeftsDokumentTyp } from '../../../types';
import type { DocBlock } from '../types';
import type { LeistungFrageProps } from './LeistungFrage';
import {
    LEISTUNG_WAHL_START,
    fehlerDerLeistungWahl,
    gewaehlteLeistungszeit,
    nurInERechnung,
    vorauswahlDerFrage,
    type LeistungHerkunft,
    type LeistungWahl,
} from './leistungFrageRegeln';
import { KEINE_LEISTUNGSZEIT, type Leistungszeit } from './leistungszeit';

export interface LeistungFrageOptionen {
    leistungRef: MutableRefObject<Leistungszeit>;
    setzeLeistung: (leistung: Leistungszeit) => void;
    /** Hat der Nutzer diesen Wert selbst über Chip oder Summenzeile gesetzt? */
    istBewusst: (leistung: Leistungszeit) => boolean;
    vorlageMitPlatzhalter: boolean | null;
    dokumentTyp: AusgangsGeschaeftsDokumentTyp;
    blocks: readonly DocBlock[];
    isLocked: boolean;
}

export interface VersandLeistung {
    /** Props für `LeistungFrage`, null wenn es nichts zu fragen gibt. */
    wahlProps: Pick<LeistungFrageProps, 'wert' | 'onChange'> | null;
    /** Das PDF nennt kein Leistungsdatum, weil der Platzhalter fehlt. */
    hinweis: boolean;
    /** Grund, warum mit der aktuellen Wahl nicht weitergemacht werden kann. */
    fehler: string | null;
    /**
     * @param bisherigesDatum Datum oben, wenn der Dialog auch danach fragt, sonst null.
     * @returns true, wenn der Dialog nach dem Leistungsdatum fragt oder darauf hinweist.
     */
    beginne: (entwurf: boolean, bisherigesDatum: string | null) => boolean;
    /** Unmittelbar vor Speichern und PDF, wenn das Rechnungsdatum feststeht. */
    uebernehmen: (rechnungsdatum: string) => void;
}

/**
 * „Wann wurde die Arbeit ausgeführt?“ im ersten Dialog vor dem Buchen. Wie
 * `useVersandDatum`: Die Wahl liegt zusätzlich in einem Ref, weil der Versand
 * sie erst Dialoge später (Buchungswarnung) übernimmt.
 */
export function useLeistungFrage({ leistungRef, setzeLeistung, istBewusst, vorlageMitPlatzhalter, dokumentTyp, blocks, isLocked }: LeistungFrageOptionen): VersandLeistung {
    const [entwurf, setEntwurf] = useState(true);
    const [fragt, setFragt] = useState(false);
    const [wahl, setWahl] = useState<LeistungWahl>(LEISTUNG_WAHL_START);
    /** Leistungsdatum beim Öffnen des Dialogs; währenddessen kann es niemand ändern. */
    const [leistung, setLeistung] = useState<Leistungszeit>(KEINE_LEISTUNGSZEIT);
    const wahlRef = useRef<LeistungWahl | null>(null);
    /** Bleibt nach einem abgebrochenen Versand stehen, siehe `vorauswahlDerFrage`. */
    const antwortRef = useRef<LeistungHerkunft['antwort']>(null);

    const lage = { dokumentTyp, leistung, blocks, vorlage: vorlageMitPlatzhalter, gesperrt: isLocked, entwurf };

    const beginne = (alsEntwurf: boolean, bisherigesDatum: string | null) => {
        const jetzt = leistungRef.current;
        const lageJetzt = { ...lage, leistung: jetzt, entwurf: alsEntwurf };
        const vorauswahl = vorauswahlDerFrage(
            lageJetzt,
            { antwort: antwortRef.current, bewusst: istBewusst(jetzt), bisherigesDatum },
        );
        setEntwurf(alsEntwurf);
        setLeistung(jetzt);
        setFragt(!!vorauswahl);
        setWahl(vorauswahl ?? LEISTUNG_WAHL_START);
        wahlRef.current = vorauswahl;
        return !!vorauswahl || nurInERechnung(lageJetzt);
    };

    const uebernehmen = (rechnungsdatum: string) => {
        // Die Wahl bleibt stehen: Scheitert das PDF, ist der Dialog noch offen und zeigt sie weiter an.
        const gewaehlt = wahlRef.current;
        const wert = gewaehlt && gewaehlteLeistungszeit(gewaehlt, rechnungsdatum);
        if (!wert || isLocked) return;
        antwortRef.current = { wahl: gewaehlt, wert };
        setzeLeistung(wert);
    };

    return {
        wahlProps: fragt ? { wert: wahl, onChange: neu => { setWahl(neu); wahlRef.current = neu; } } : null,
        hinweis: nurInERechnung(lage),
        fehler: fragt ? fehlerDerLeistungWahl(wahl) : null,
        beginne,
        uebernehmen,
    };
}
