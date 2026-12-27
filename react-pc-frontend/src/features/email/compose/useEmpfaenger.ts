import { useMemo, useState } from 'react';
import { EINZELVERSAND_MAX_EMPFAENGER, einzelneEmpfaenger, type EinzelversandErgebnis } from '../einzelversand';
import { enthaeltEmpfaenger, fuegeEmpfaengerHinzu, tauscheEmpfaenger, zerlegeEmpfaenger } from '../empfaengerListe';

/** Zu wem die Mail gerade gehört; erst mit `bereit` steht der Vorschlag fest. */
export interface EmpfaengerKunde {
    /** Verknüpfter Vorgang, z. B. `PROJEKT-42`; leer ohne Verknüpfung. */
    vorgang: string;
    /** Kunde, ersatzweise der Vorgang, wenn sein Kunde nicht bekannt ist; leer, wenn beides fehlt. */
    kunde: string;
    /** Adresse der Hauptperson, sonst die erste des Kunden; leer, wenn keine hinterlegt ist. */
    vorschlag: string;
    /** Vorgang und Ansprechpartner sind geladen (oder das Laden ist gescheitert). */
    bereit: boolean;
}

interface EmpfaengerOptionen {
    initialRecipient: string;
    initialCc?: string[];
    /** Antwort: Empfänger steht fest, Einzelversand gibt es nicht. */
    replyEmailId?: number;
    /** Ist eine Antwort schon beim Öffnen bekannt? Dann wird nichts automatisch vorgeschlagen. */
    istAntwortBeimOeffnen: boolean;
    /** Adresse, die der Aufrufer selbst aus den Kundendaten vorschlägt; steht sie in `initialRecipient`, gilt sie als Vorschlag. */
    startVorschlag: string | undefined;
    kunde: EmpfaengerKunde;
    markDirty: () => void;
}

/**
 * Empfänger des Formulars: An, CC und Einzelversand („jeder bekommt eine eigene
 * Mail“). Solange der Empfänger nur vorgeschlagen ist, zieht ein Wechsel der
 * Zuordnung ihn mit; sobald der Nutzer tippt, bleibt seine Eingabe stehen. Die Auswahl
 * „Ansprechpartner“ und ein Wechsel zu einem anderen Kunden tauschen nur Adressen, die
 * das Programm eingetragen hat. Antworten und gespeicherte Empfänger eines Entwurfs bleiben
 * beim Kundenwechsel stehen; beim Entwurf bittet `empfaengerPruefen` um einen Blick darauf.
 */
export function useEmpfaenger({ initialRecipient, initialCc, replyEmailId, istAntwortBeimOeffnen, startVorschlag, kunde, markDirty }: EmpfaengerOptionen) {
    const [recipient, setRecipient] = useState<string>(initialRecipient || '');
    const [ccRecipients, setCcRecipients] = useState<string[]>(() => initialCc?.filter(c => c.trim()) ?? []);
    const [showCc, setShowCc] = useState(() => (initialCc?.some(c => c.trim()) ?? false));
    const [empfaengerAutomatisch, setEmpfaengerAutomatisch] = useState<boolean>(
        !istAntwortBeimOeffnen && (!initialRecipient || initialRecipient === startVorschlag));
    /** Zuletzt vom Programm eingetragene Adresse; leer, wenn sie der Nutzer entfernt hat. */
    const [programmAdresse, setProgrammAdresse] = useState(empfaengerAutomatisch ? initialRecipient : '');
    /** Der Nutzer hat eine Person gewählt: Beim selben Kunden überschreibt kein Vorschlag ihre Adresse. */
    const [personGewaehlt, setPersonGewaehlt] = useState(false);
    /** Entwurf mit gespeichertem Empfänger: Der zählt als vom Nutzer eingetragen. */
    const [entwurfMitEmpfaenger, setEntwurfMitEmpfaenger] = useState(false);
    /** Empfänger eines Entwurfs, die noch vom vorigen Kunden stammen können. */
    const [zuPruefen, setZuPruefen] = useState<{ vonKunde: string; adressen: string[] } | null>(null);
    /** Zählt jeden Wechsel zu einem anderen Kunden; damit verfällt die Personenwahl. */
    const [kundenwechsel, setKundenwechsel] = useState({ nr: 0, anredeTauschen: false });
    /** Im An-Feld ist eine Adresse getippt, aber noch kein Kärtchen (wird es beim Klick auf Senden). */
    const [anEntwurfVorhanden, setAnEntwurfVorhanden] = useState(false);
    /** `null` = automatisch (an ab zwei Empfängern ohne CC), sonst die bewusste Wahl des Anwenders. */
    const [einzelversandWahl, setEinzelversandWahl] = useState<boolean | null>(null);
    /** Ergebnis des letzten Einzelversands mit Teil- oder Totalfehler. */
    const [einzelversandErgebnis, setEinzelversandErgebnis] = useState<EinzelversandErgebnis | null>(null);

    // Ohne Doppelte gezählt – so wie die Kärtchen sie zeigen und das Backend sie verschickt.
    const anEmpfaenger = useMemo(() => fuegeEmpfaengerHinzu([], einzelneEmpfaenger(recipient)), [recipient]);
    const ccEingetragen = ccRecipients.some(c => c.trim());
    // Einzelversand gibt es nicht bei Antworten – die gehen an genau den Verlauf.
    const einzelversandMoeglich = !replyEmailId;
    // Mehrere Empfänger sollen sich nicht versehentlich gegenseitig sehen (Datenschutz).
    // Wer CC einträgt, will eine gemeinsame Mail – dann schaltet sich nichts von selbst ein.
    const einzelversand = einzelversandWahl ?? (anEmpfaenger.length >= 2 && !ccEingetragen);
    const einzelversandAktiv = einzelversandMoeglich && einzelversand;
    const zuVieleEmpfaenger = einzelversandAktiv && anEmpfaenger.length > EINZELVERSAND_MAX_EMPFAENGER;

    // Zu welchem Kunden Empfänger und Anrede zuletzt abgeglichen sind. Neue Daten zählen erst, wenn
    // alles geladen ist: Sonst stünde kurz (oder für immer) die Adresse des vorigen Kunden im Feld.
    const [stand, setStand] = useState({ vorgang: kunde.vorgang, kunde: '', vorschlag: '' });
    const vorschlagEintragen = () => { setRecipient(kunde.vorschlag); setProgrammAdresse(kunde.vorschlag); };

    /** Anderer Kunde: Was das Programm für den vorigen eingetragen hat, geht raus, auch ohne neue Adresse. */
    const kundeWechseln = () => {
        // Im Entwurf gilt Gespeichertes als vom Nutzer: Die Anrede wechselt nur, wenn er hier eine Person gewählt hat.
        setKundenwechsel({ nr: kundenwechsel.nr + 1, anredeTauschen: !entwurfMitEmpfaenger || personGewaehlt });
        setPersonGewaehlt(false);
        const an = zerlegeEmpfaenger(recipient);
        const programmStehtDrin = !!programmAdresse && enthaeltEmpfaenger(an, programmAdresse);
        if (empfaengerAutomatisch) vorschlagEintragen();
        else if (programmStehtDrin) {
            setRecipient(tauscheEmpfaenger(recipient, [programmAdresse], kunde.vorschlag));
            setProgrammAdresse(kunde.vorschlag);
        }
        if (!entwurfMitEmpfaenger) return;
        const bleiben = an.filter(eintrag => !programmStehtDrin || !enthaeltEmpfaenger([programmAdresse], eintrag));
        const von = zuPruefen?.vonKunde ?? stand.kunde;
        setZuPruefen(von === kunde.kunde ? null : { vonKunde: von, adressen: bleiben });
    };

    if (kunde.bereit && kunde.kunde
        && (kunde.kunde !== stand.kunde || kunde.vorgang !== stand.vorgang || kunde.vorschlag !== stand.vorschlag)) {
        setStand({ vorgang: kunde.vorgang, kunde: kunde.kunde, vorschlag: kunde.vorschlag });
        const vorherUnbekannt = !stand.kunde && (!stand.vorgang || stand.vorgang === kunde.vorgang);
        // Antworten gehen an den Verlauf: Empfänger, CC und Anrede ändern sich nie mit der Zuordnung.
        if (!replyEmailId) {
            if (kunde.kunde !== stand.kunde && !vorherUnbekannt) kundeWechseln();
            else if (empfaengerAutomatisch && !personGewaehlt && kunde.vorschlag) vorschlagEintragen();
        }
    }
    /** Nach einem Wechsel der Zuordnung ist noch offen, an wen die Mail geht: nicht senden. */
    const kundeLaedt = !replyEmailId && !kunde.bereit && !!stand.vorgang && kunde.vorgang !== stand.vorgang;
    /** Im Entwurf steht nach einem Kundenwechsel noch jemand, der für den vorigen Kunden eingetragen war. */
    const empfaengerPruefen = !!zuPruefen?.adressen.some(adresse => enthaeltEmpfaenger(anEmpfaenger, adresse));

    const empfaengerAendern = (wert: string) => {
        markDirty();
        setEmpfaengerAutomatisch(false);
        setRecipient(wert);
        if (!enthaeltEmpfaenger(zerlegeEmpfaenger(wert), programmAdresse)) setProgrammAdresse('');
    };

    /**
     * Empfänger aus einem gespeicherten Entwurf: steht fest, kein Vorschlag ersetzt ihn. Ohne
     * Empfänger schlägt das Programm wie bei einer neuen Mail vor. `vorgang` gehört zum Entwurf.
     */
    const ausEntwurf = (wert: string, vorgang: string) => {
        const leer = !wert.trim();
        setRecipient(wert);
        setEmpfaengerAutomatisch(leer);
        setEntwurfMitEmpfaenger(!leer);
        setProgrammAdresse('');
        setStand({ vorgang, kunde: '', vorschlag: '' });
    };

    /**
     * Person im Dropdown gewählt: Ihre Adresse ersetzt den Vorschlag bzw. die Adresse der
     * vorigen Person, eigene Eingaben bleiben. Ohne Adresse bleibt der Empfänger, wie er ist.
     */
    const adresseWaehlen = (adresse: string | null, vorige: string | null | undefined) => {
        markDirty();
        setPersonGewaehlt(true);
        if (!adresse) return;
        setRecipient(tauscheEmpfaenger(recipient, [programmAdresse, vorige ?? ''].filter(Boolean), adresse));
        setProgrammAdresse(adresse);
    };

    const ccAus = () => { setShowCc(false); setCcRecipients([]); };

    const einzelversandUmschalten = (an: boolean) => {
        markDirty();
        setEinzelversandWahl(an);
        setEinzelversandErgebnis(null);
        // Beim Einzelversand gibt es keine Kopie-Empfänger.
        if (an) ccAus();
    };

    return {
        recipient, empfaengerAendern, ausEntwurf, adresseWaehlen, kundenwechsel, kundeLaedt, empfaengerPruefen,
        ccRecipients, setCcRecipients, showCc, setShowCc, ccAus,
        anEntwurfVorhanden, setAnEntwurfVorhanden, anEmpfaenger,
        einzelversand, einzelversandMoeglich, einzelversandAktiv, zuVieleEmpfaenger,
        setEinzelversandWahl, einzelversandUmschalten, einzelversandErgebnis, setEinzelversandErgebnis,
    };
}

export type Empfaenger = ReturnType<typeof useEmpfaenger>;
