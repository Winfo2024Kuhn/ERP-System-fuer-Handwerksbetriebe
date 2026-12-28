import { useCallback, useEffect, useRef, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import { formatDatum, formatUhrzeit } from '../../../lib/datum';
import { useNachMailSehen } from './useNachMailSehen';
import { entzieheZugang, gibZugangFrei, ladeZugang, type AnfrageZugang } from './zugangApi';
import { mailErledigt, naechsteMail, stillUebernehmen } from './zugangRegeln';

/** Wie lange der Hinweis „Mail ging nicht raus“ stehen bleibt: Der Nutzer muss danach selbst etwas tun. */
const MAIL_HINWEIS_MS = 15_000;

/**
 * An der Anfrage steht eine neue Notiz, bei `mailVerschickt` auch eine neue Mail. `imHintergrund`: ohne Klick,
 * eine wartende Mail ist erledigt. Der Nutzer arbeitet dann vielleicht gerade an etwas anderem auf der Seite.
 */
export type VerlaufGeaendert = (aenderung: { mailVerschickt: boolean; imHintergrund?: boolean }) => void;

/** Zugang, der auf der Seite zu sehen ist: Die Bezeichnung ist dann immer da. */
export type SichtbarerZugang = AnfrageZugang & { bezeichnung: string };

const sichtbar = (zugang: AnfrageZugang | null): SichtbarerZugang | null =>
    zugang?.sichtbar === true && zugang.bezeichnung ? { ...zugang, bezeichnung: zugang.bezeichnung } : null;

function meldungNachFreigabe(daten: AnfrageZugang, wort: string, email: string, tat: string): string {
    const adresse = daten.zugaenge.find(z => z.email === email);
    const datum = formatDatum(adresse?.gueltigBis);
    const uhrzeit = formatUhrzeit(adresse?.mailGeplantUm);
    const satz = `${wort} für ${email} ${tat}${datum ? ` bis ${datum}` : ''}`;
    if (daten.mailVerschickt === false) {
        return `${satz}, aber die Mail ging nicht raus. Mit „Verlängern“ geht sie noch einmal raus, oder du schreibst dem Interessenten selbst.`;
    }
    if (uhrzeit) return `${satz}. Die Mail geht um ${uhrzeit} Uhr raus.`;
    return daten.mailVerschickt ? `${satz}. Die Mail ist raus.` : `${satz}. Eine Mail war nicht vorgesehen.`;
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

    /** Eine wartende Mail ist raus oder aufgegeben: Die Seite lädt E-Mails, Mailzahl und Notizen nach. */
    const meldeErledigteMail = (jetzt: AnfrageZugang) => {
        if (mailErledigt(daten, jetzt)) onVerlaufGeaendert?.({ mailVerschickt: true, imHintergrund: true });
    };

    /** Ohne Klick oder nach einem Fehler (der Dienst kann trotzdem geschaltet haben). Scheitert es, bleibt der Stand stehen. */
    const stillNeuLaden = (): Promise<void> => {
        const nummer = neueAbfrage();
        return ladeZugang(anfrageId)
            .then(antwort => {
                if (abfrage.current !== nummer) return;
                const neu = stillUebernehmen(daten, antwort);
                setDaten(neu);
                meldeErledigteMail(neu);
            })
            .catch(() => undefined);
    };

    // Eine laufende Aktion bringt den neuen Stand selbst mit.
    useNachMailSehen(naechsteMail(daten), () => (laeuftRef.current ? Promise.resolve() : stillNeuLaden()));

    /**
     * Führt eine Aktion aus, nie zwei zugleich. `true`, wenn sie geklappt hat und die Anfrage noch offen ist.
     * Aktionen mit `beiErfolg` ändern den Zugang; scheitern sie, wird der Stand still neu geladen.
     */
    const fuehreAus = async (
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
            if (!beiErfolg) meldeErledigteMail(antwort);
            return true;
        } catch (fehler) {
            toast.error(fehlerText(fehler, ersatz));
            if (beiErfolg && abfrage.current === nummer) void stillNeuLaden();
            return false;
        } finally {
            laeuftRef.current = false;
            setBeschaeftigt(false);
        }
    };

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
