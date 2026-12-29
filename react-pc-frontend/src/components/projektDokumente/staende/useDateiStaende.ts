import { useCallback, useEffect, useRef, useState } from 'react';
import { useConfirm } from '../../ui/confirm-dialog';
import { useToast } from '../../ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import { formatDatumUhrzeit } from '../../../lib/datum';
import { ausschaltenFrage, wiederherstellenFrage, type DateiStaende, type DateiStand } from './dateiStaende';
import { ladeStaende, ladeStandHerunter, schalteStaende, stelleStandWiederHer } from './dateiStaendeApi';

/** Was gerade läuft; solange sind alle Knöpfe gesperrt. */
export interface StaendeVorgang {
    art: 'einschalten' | 'ausschalten' | 'wiederherstellen' | 'herunterladen';
    standId?: number;
}

interface Optionen {
    dokumentId: number;
    /** Gespeicherter Name der Datei im Ordner. */
    dateiname: string;
    /** Name, den der Nutzer kennt. */
    anzeigeName: string;
    /** Meldet nach jeder Antwort, ob Stände aufgehoben werden (Zeichen an der Karte). Stabile Funktion. */
    onAktiv: (dokumentId: number, aktiv: boolean) => void;
}

const FEHLER = 'Das hat nicht geklappt. Bitte versuch es erneut.';
/** Meldungen wie „Datei ist noch geöffnet“ brauchen etwas mehr Zeit zum Lesen. */
const FEHLER_DAUER_MS = 10_000;
const FEHLER_SCHLUESSEL = 'datei-staende-fehler';

/** Frühere Stände einer Datei: laden, ein- und ausschalten, herunterladen, wiederherstellen. */
export function useDateiStaende({ dokumentId, dateiname, anzeigeName, onAktiv }: Optionen) {
    const toast = useToast();
    const confirm = useConfirm();
    const [daten, setDaten] = useState<DateiStaende | null>(null);
    const [fehler, setFehler] = useState<string | null>(null);
    const [vorgang, setVorgang] = useState<StaendeVorgang | null>(null);
    /** Nummer der letzten Abfrage; Antworten älterer Abfragen werden verworfen. */
    const abfrage = useRef(0);

    const zeige = useCallback((neu: DateiStaende) => {
        setDaten(neu);
        setFehler(null);
        onAktiv(dokumentId, neu.aktiv);
    }, [dokumentId, onAktiv]);

    /** `still`: Schlägt das Nachladen fehl, bleibt die gezeigte Liste ohne weitere Meldung stehen. */
    const hole = useCallback((still: boolean) => {
        const nummer = abfrage.current + 1;
        abfrage.current = nummer;
        return ladeStaende(dateiname)
            .then(neu => { if (abfrage.current === nummer) zeige(neu); })
            .catch(err => {
                if (still || abfrage.current !== nummer) return;
                const text = fehlerText(err, FEHLER);
                setFehler(text);
                toast.error(text);
            });
    }, [dateiname, zeige, toast]);

    useEffect(() => {
        void hole(false);
        return () => { abfrage.current += 1; };
    }, [hole]);

    const neuLaden = () => {
        setFehler(null);
        return hole(false);
    };

    const schreibe = async (neuerVorgang: StaendeVorgang, aufruf: () => Promise<DateiStaende>, erfolg: string) => {
        setVorgang(neuerVorgang);
        toast.schliessen(FEHLER_SCHLUESSEL);
        try {
            const neu = await aufruf();
            abfrage.current += 1;
            zeige(neu);
            toast.success(erfolg);
        } catch (err) {
            toast.error(fehlerText(err, FEHLER), { dauerMs: FEHLER_DAUER_MS, schluessel: FEHLER_SCHLUESSEL });
            // Vielleicht hat sich inzwischen etwas geändert, z. B. ist der Stand schon weggefallen.
            await hole(true);
        } finally {
            setVorgang(null);
        }
    };

    const einschalten = () => schreibe({ art: 'einschalten' }, () => schalteStaende(dateiname, true), 'Frühere Stände werden jetzt aufgehoben.');

    const ausschalten = async () => {
        if (!await confirm(ausschaltenFrage(anzeigeName))) return;
        await schreibe({ art: 'ausschalten' }, () => schalteStaende(dateiname, false), 'Stände gelöscht. Die Datei ist noch da.');
    };

    const wiederherstellen = async (stand: DateiStand) => {
        if (!await confirm(wiederherstellenFrage(anzeigeName, stand.gespeichertAm))) return;
        await schreibe(
            { art: 'wiederherstellen', standId: stand.id },
            () => stelleStandWiederHer(dateiname, stand.id),
            `Stand vom ${formatDatumUhrzeit(stand.gespeichertAm)} wiederhergestellt.`,
        );
    };

    const herunterladen = async (stand: DateiStand) => {
        setVorgang({ art: 'herunterladen', standId: stand.id });
        try {
            await ladeStandHerunter(dateiname, stand.id, anzeigeName);
        } catch (err) {
            toast.error(fehlerText(err, FEHLER));
        } finally {
            setVorgang(null);
        }
    };

    return { daten, fehler, vorgang, neuLaden, einschalten, ausschalten, wiederherstellen, herunterladen };
}
