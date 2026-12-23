import { useCallback, useEffect, useRef, useState } from 'react';
import { ladeNaechsteAuftragsnummer, pruefeAuftragsnummer } from './auftragsnummerApi';
import { aufManuell, mitVorschlag, nummerAus, startStand, type AuftragsnummerStand } from './auftragsnummerStand';

const LADEFEHLER = 'Die nächste Auftragsnummer konnte nicht geladen werden. Trag sie von Hand ein oder öffne das Fenster noch einmal.';

interface Kunde {
    id: number | string;
    name: string;
}

interface Optionen {
    isOpen: boolean;
    /** Projekt, das bearbeitet wird; ohne wird ein neues angelegt. */
    projekt?: { id: number; auftragsnummer: string } | null;
    kunde: Kunde | null;
}

/**
 * Auftragsnummer im Projekt-Dialog.
 *
 * Neues Projekt: Der Server schlägt die Nummer vor und passt sie an den Kunden an. Bei eigenem
 * Muster ist sie nur eine Vorschau, vergeben wird beim Speichern (`automatisch`).
 * Bearbeiten: Es gilt immer die bestehende Nummer, egal in welchem Format. Sie wird nie
 * durch einen Vorschlag ersetzt, nur durch eine Eingabe des Nutzers.
 */
export function useAuftragsnummer({ isOpen, projekt, kunde }: Optionen) {
    const bestehend = projekt?.auftragsnummer ?? '';
    const [stand, setStand] = useState<AuftragsnummerStand>(() => startStand(bestehend));
    const [fehler, setFehler] = useState<string | null>(null);
    const [prueft, setPrueft] = useState(false);
    // Erst die erste Antwort sagt, ob ein eigenes Muster gilt und welches Feld zur manuellen Vergabe gehört.
    const [geantwortet, setGeantwortet] = useState(false);
    // Laufende Nummer des jüngsten Vorschlags; ältere Antworten werden verworfen.
    const letzteAnfrage = useRef(0);

    const kundeId = kunde?.id || null;
    const kundeName = kunde?.name;

    // Beim Öffnen, Schließen oder Wechsel des Projekts von vorn beginnen (Zustand beim Rendern anpassen).
    const [offenFuer, setOffenFuer] = useState({ isOpen, projekt });
    if (offenFuer.isOpen !== isOpen || offenFuer.projekt !== projekt) {
        setOffenFuer({ isOpen, projekt });
        setStand(startStand(bestehend));
        setFehler(null);
        setGeantwortet(false);
    }

    const vorschlagen = useCallback((id?: number | string | null, name?: string) => {
        const meine = ++letzteAnfrage.current;
        ladeNaechsteAuftragsnummer(id)
            .catch((err: unknown) => {
                console.error('Fehler beim Laden der Auftragsnummer:', err);
                return null;
            })
            .then((daten) => {
                if (meine !== letzteAnfrage.current) return;
                setGeantwortet(true); // auch nach einem Fehler, damit der Dialog nie blockiert
                setFehler(daten ? null : LADEFEHLER);
                setStand((alt) => (daten ? mitVorschlag(alt, daten, name) : { ...alt, hinweis: null }));
            });
    }, []);

    // Ein Vorschlag für ein neues Projekt darf nicht mehr in einem inzwischen geöffneten anderen landen.
    const brauchtVorschlag = isOpen && !bestehend;
    useEffect(() => {
        if (brauchtVorschlag) return;
        letzteAnfrage.current += 1;
    }, [brauchtVorschlag, projekt]);

    // Nummer passend zum Kunden vorschlagen. Von Hand vergebene Nummern bleiben unangetastet.
    const { manuell } = stand;
    useEffect(() => {
        if (!brauchtVorschlag || manuell) return;
        vorschlagen(kundeId, kundeName);
    }, [brauchtVorschlag, manuell, kundeId, kundeName, vorschlagen]);

    const aendern = useCallback((teil: Partial<AuftragsnummerStand>) => {
        setStand((alt) => ({ ...alt, ...teil }));
        setFehler(null);
    }, []);

    const setManuell = useCallback((an: boolean) => {
        // Ein noch laufender Vorschlag darf die Eingabe nicht mehr ersetzen.
        if (an) letzteAnfrage.current += 1;
        // Zurück auf automatisch: bestehende Nummer wieder zeigen; bei neuen Projekten lädt der Effekt oben neu.
        setStand((alt) => (an ? aufManuell(alt) : bestehend ? startStand(bestehend) : { ...alt, manuell: false }));
        setFehler(null);
    }, [bestehend]);

    const nummer = nummerAus(stand);
    const vergibtServer = stand.art === 'ganz' && !projekt && !stand.manuell;

    /** Prüft, ob die Nummer frei ist; `false` = vergeben, die Meldung steht dann in `fehler`. */
    const pruefen = async (): Promise<boolean> => {
        if (!nummer || vergibtServer || nummer === bestehend) {
            setFehler(null);
            return true;
        }
        setPrueft(true);
        const meldung = await pruefeAuftragsnummer(nummer, projekt?.id);
        setFehler(meldung);
        setPrueft(false);
        return meldung === null;
    };

    /** Felder für den Speichern-Aufruf; ohne eigenes Muster wie bisher nur die Nummer. */
    const payload = stand.art === 'ganz' && !projekt
        ? { auftragsnummer: nummer, auftragsnummerAutomatisch: vergibtServer }
        : { auftragsnummer: nummer };

    return { stand, nummer, fehler, prueft, laedt: brauchtVorschlag && !geantwortet, vergibtServer, payload, aendern, setManuell, pruefen };
}

export type AuftragsnummerSteuerung = ReturnType<typeof useAuftragsnummer>;
