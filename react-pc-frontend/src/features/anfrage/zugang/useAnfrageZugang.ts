import { useCallback, useEffect, useRef, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import { formatDatum } from '../../../lib/datum';
import { entzieheZugang, gibZugangFrei, ladeZugang, type AnfrageZugang } from './zugangApi';

/** Wie lange der Hinweis „Mail ging nicht raus“ stehen bleibt: Der Nutzer muss danach selbst etwas tun. */
const MAIL_HINWEIS_MS = 15_000;

/** Nach einer Aktion steht eine neue Notiz an der Anfrage, bei `mailVerschickt` auch eine neue Mail. */
export type VerlaufGeaendert = (aenderung: { mailVerschickt: boolean }) => void;

/** Zugang, der auf der Seite zu sehen ist: Die Bezeichnung ist dann immer da. */
export type SichtbarerZugang = AnfrageZugang & { bezeichnung: string };

const sichtbar = (zugang: AnfrageZugang | null): SichtbarerZugang | null =>
    zugang?.sichtbar === true && zugang.bezeichnung ? { ...zugang, bezeichnung: zugang.bezeichnung } : null;

function meldungNachFreigabe(daten: AnfrageZugang, wort: string, email: string, tat: string): string {
    const datum = formatDatum(daten.zugaenge.find(z => z.email === email)?.gueltigBis);
    const satz = `${wort} für ${email} ${tat}${datum ? ` bis ${datum}` : ''}`;
    if (daten.mailVerschickt === null) return `${satz}. Eine Mail war nicht vorgesehen.`;
    return daten.mailVerschickt
        ? `${satz}. Die Mail ist raus.`
        : `${satz}, aber die Mail ging nicht raus. Mit „Verlängern“ geht sie noch einmal raus, oder du schreibst dem Interessenten selbst.`;
}

/**
 * Zugang zu einer Anfrage: laden, freigeben, verlängern, entziehen. Scheitert das erste Laden, bleibt alles
 * still und unsichtbar, denn die Funktion ist für die meisten Betriebe aus. `datenStand` ändert sich, sobald
 * Titel oder E-Mail-Adressen der Anfrage andere sind; dann wird neu gefragt.
 * Je Anfrage eine eigene Instanz (`key`): Antworten nach dem Verlassen ändern nichts mehr an der Seite.
 */
export function useAnfrageZugang(anfrageId: number, datenStand: string, onVerlaufGeaendert?: VerlaufGeaendert) {
    const toast = useToast();
    const [daten, setDaten] = useState<AnfrageZugang | null>(null);
    const [beschaeftigt, setBeschaeftigt] = useState(false);
    const laeuftRef = useRef(false);
    /** Nummer der jüngsten Abfrage; Antworten älterer Abfragen gelten nicht mehr. */
    const abfrage = useRef(0);
    const neueAbfrage = useCallback(() => ++abfrage.current, []);

    useEffect(() => {
        const nummer = neueAbfrage();
        ladeZugang(anfrageId)
            .catch(() => null)
            .then(antwort => { if (abfrage.current === nummer) setDaten(antwort); });
        return () => { neueAbfrage(); };
    }, [anfrageId, datenStand, neueAbfrage]);

    /**
     * Nach einem Fehler: Der Dienst kann trotzdem schon geschaltet haben. Klappt das Laden nicht oder meldet es
     * nur eine Störung (dann gelten alle Adressen als nicht frei), bleibt der bekannte Stand stehen.
     */
    const stillNeuLaden = useCallback(() => {
        const nummer = neueAbfrage();
        ladeZugang(anfrageId)
            .then(antwort => {
                if (abfrage.current !== nummer) return;
                setDaten(bisher => (antwort.stoerung && bisher && !bisher.stoerung ? bisher : antwort));
            })
            .catch(() => undefined);
    }, [anfrageId, neueAbfrage]);

    /**
     * Führt eine Aktion aus, nie zwei zugleich. `true`, wenn sie geklappt hat und die Anfrage noch offen ist.
     * Aktionen mit `beiErfolg` ändern den Zugang; scheitern sie, wird der Stand still neu geladen.
     */
    const fuehreAus = useCallback(async (
        aktion: () => Promise<AnfrageZugang>, ersatz: string, beiErfolg?: (antwort: AnfrageZugang) => void,
    ): Promise<boolean> => {
        if (laeuftRef.current) return false;
        laeuftRef.current = true;
        setBeschaeftigt(true);
        const nummer = neueAbfrage();
        try {
            const antwort = await aktion();
            beiErfolg?.(antwort);
            if (abfrage.current !== nummer) return false;
            setDaten(antwort);
            return true;
        } catch (fehler) {
            toast.error(fehlerText(fehler, ersatz));
            if (beiErfolg && abfrage.current === nummer) stillNeuLaden();
            return false;
        } finally {
            laeuftRef.current = false;
            setBeschaeftigt(false);
        }
    }, [toast, neueAbfrage, stillNeuLaden]);

    const zugang = sichtbar(daten);
    const wort = zugang?.bezeichnung ?? '';

    const freigeben = async (email: string, verlaengern: boolean): Promise<boolean> => {
        const tat = verlaengern ? 'verlängert' : 'freigegeben';
        const ersatz = `${wort} konnte nicht ${tat} werden. Bitte gleich noch einmal versuchen.`;
        let mailVerschickt = false;
        const geklappt = await fuehreAus(() => gibZugangFrei(anfrageId, email, ersatz), ersatz, antwort => {
            mailVerschickt = antwort.mailVerschickt === true;
            const text = meldungNachFreigabe(antwort, wort, email, tat);
            if (antwort.mailVerschickt === false) toast.warning(text, MAIL_HINWEIS_MS);
            else toast.success(text);
        });
        if (geklappt) onVerlaufGeaendert?.({ mailVerschickt });
        return geklappt;
    };

    const entziehen = async (email: string): Promise<void> => {
        const ersatz = `${wort} konnte nicht entzogen werden. Bitte gleich noch einmal versuchen.`;
        const geklappt = await fuehreAus(() => entzieheZugang(anfrageId, email, ersatz), ersatz,
            () => toast.success(`${wort} für ${email} entzogen.`));
        if (geklappt) onVerlaufGeaendert?.({ mailVerschickt: false });
    };

    const erneutVersuchen = () => fuehreAus(() => ladeZugang(anfrageId), 'Der Zugang konnte nicht geladen werden.');

    return { zugang, beschaeftigt, freigeben, entziehen, erneutVersuchen };
}

export type ZugangSteuerung = Omit<ReturnType<typeof useAnfrageZugang>, 'zugang'> & { zugang: SichtbarerZugang };
