import { useCallback, useEffect, useRef, useState } from 'react';
import { useToast } from '../../ui/toast';
import { useSkontoVorgabe } from '../../../hooks/useSkontoVorgabe';
import { tiefGleich } from '../../../lib/aenderungsVerlauf';
import { fehlerText } from '../../../lib/apiFehler';
import { istSkontoDokument, werteAus, type SkontoWerte } from '../../../lib/skonto';
import { ladeKundenSkonto } from '../../../lib/skontoApi';

/** `null` = kein Skonto, `undefined` = noch nicht bekannt. */
type SkontoStand = SkontoWerte | null | undefined;

interface ServerSkonto {
    skontoProzent?: number | null;
    skontoTage?: number | null;
}

interface Parameter {
    dokumentTyp: string;
    kundeId: number | undefined;
    /** Noch nie gespeichert: Dann gilt, was für den Kunden vereinbart ist. */
    neu: boolean;
    /** Gebucht, angenommen oder storniert: Der gespeicherte Stand gilt, die Einstellung zählt nicht mehr. */
    festgeschrieben: boolean;
}

/**
 * Skonto des offenen Dokuments. `skontoRef` ist der synchrone Spiegel (wie `datumRef`) für Speichern und PDF im
 * selben Tick. Ob etwas ungespeichert ist, sagt der Vergleich mit dem zuletzt geladenen oder gespeicherten Stand:
 * Die Vorgabe des Kunden kommt erst nach dem Öffnen an und zählt nicht als Änderung.
 */
export function useDokumentSkonto({ dokumentTyp, kundeId, neu, festgeschrieben }: Parameter) {
    const toast = useToast();
    const moeglich = istSkontoDokument(dokumentTyp);
    const vorgabe = useSkontoVorgabe(moeglich && !festgeschrieben);
    const [skonto, setSkonto] = useState<SkontoStand>(undefined);
    const [gespeichert, setGespeichert] = useState<SkontoStand>(undefined);
    const skontoRef = useRef<SkontoStand>(undefined);

    /** Änderung durch den Nutzer, auch über Rückgängig und Wiederholen. */
    const setze = useCallback((neuerWert: SkontoWerte | null) => {
        skontoRef.current = neuerWert;
        setSkonto(neuerWert);
    }, []);

    const setzeGeladen = useCallback((server: ServerSkonto) => {
        const werte = werteAus(server.skontoProzent, server.skontoTage);
        setze(werte);
        setGespeichert(werte);
    }, [setze]);

    /** Nach dem Speichern. War das Skonto beim Anlegen noch nicht bekannt, gilt, was der Server eingetragen hat. */
    const merkeGespeichert = useCallback((gesendet: SkontoStand, antwort: ServerSkonto) => {
        if (gesendet === undefined && skontoRef.current === undefined) setzeGeladen(antwort);
        else setGespeichert(werteAus(antwort.skontoProzent, antwort.skontoTage));
    }, [setzeGeladen]);

    useEffect(() => {
        if (!neu || !moeglich || !kundeId) return;
        const abbruch = new AbortController();
        ladeKundenSkonto(kundeId, abbruch.signal)
            .then(({ prozent, tage }) => {
                if (abbruch.signal.aborted) return;
                const werte = werteAus(prozent, tage);
                setGespeichert(werte);
                if (skontoRef.current === undefined) setze(werte);
            })
            .catch((fehler: unknown) => {
                if (!abbruch.signal.aborted) toast.error(fehlerText(fehler, 'Das Skonto des Kunden konnte nicht geladen werden.'));
            });
        return () => abbruch.abort();
    }, [neu, moeglich, kundeId, setze, toast]);

    /** Felder fürs Speichern. Noch nicht bekannt: weglassen, dann nimmt der Server die Vorgabe. */
    const felder = useCallback(() => {
        const wert = skontoRef.current;
        if (!moeglich || wert === undefined) return {};
        return { skontoAktiv: wert !== null, skontoProzent: wert?.prozent ?? null, skontoTage: wert?.tage ?? null };
    }, [moeglich]);

    /** Kopfdaten für PDF und E-Rechnung; `null` = kein Skonto. */
    const pdfFelder = () => {
        const wert = moeglich ? skontoRef.current : null;
        return { skontoProzent: wert?.prozent ?? null, skontoTage: wert?.tage ?? null };
    };

    const modus = vorgabe?.modus ?? null;
    return {
        skonto: skonto ?? null,
        /** Wie `skonto`, aber `undefined`, solange es noch nicht geladen ist. */
        stand: skonto,
        gespeichert,
        moeglich,
        skontoRef,
        setze,
        setzeGeladen,
        merkeGespeichert,
        felder,
        pdfFelder,
        geaendert: moeglich && skonto !== undefined && !tiefGleich(skonto, gespeichert),
        modus,
        /** Zum Einschalten: die Werte aus den Einstellungen. */
        vorschlag: vorgabe ? werteAus(vorgabe.prozent, vorgabe.tage) : null,
        /** Ist Skonto ausgeschaltet, erscheint es nur, solange das Dokument noch eines trägt. */
        sichtbar: moeglich && (!!skonto || (!festgeschrieben && (!!gespeichert || (skonto === null && modus !== null && modus !== 'AUS')))),
    };
}
