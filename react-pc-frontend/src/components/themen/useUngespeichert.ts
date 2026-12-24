import { createContext, useCallback, useContext, useEffect, useId, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { useConfirm } from '../ui/confirm-dialog';

/** Wohin es geht: anderes Thema im selben Reiter, anderer Reiter oder ganz andere Seite. */
export type VerlassenArt = 'thema' | 'reiter' | 'seite';

export interface UngespeichertOptionen {
    /** Wird gerade gespeichert? Dann wartet der Wechsel auf das Ende, statt nach dem „Verwerfen“ zu fragen. */
    speichert?: boolean;
    /** Woran die Änderungen hängen, für die Rückfrage: „den Bankdaten“ → „Die Änderungen an den Bankdaten …“. */
    was?: string;
    /**
     * Räumt den Entwurf weg, wenn der Nutzer „Verwerfen“ wählt. Nötig, wenn er
     * nicht in der Karte selbst liegt und den Wechsel sonst überleben würde.
     */
    verwerfen?: () => void;
    /** Der Entwurf liegt über den Themen und geht beim Themenwechsel nicht verloren: Dann wird dort nicht gefragt. */
    bleibtBeiThemenwechsel?: boolean;
}

type Anmeldungen = Map<string, () => UngespeichertOptionen>;

/** Ein Klick, Link oder „Zurück“, der einen Wechsel will. */
interface Ausloeser {
    art: VerlassenArt;
}

/** Ein angehaltener Wechsel. Weitere Auslöser hängen sich an: eine Rückfrage, und höchstens einer darf weiter. */
interface Anfrage {
    ausloeser: Ausloeser[];
    /** Wer weiter darf, `null` = der Nutzer bleibt. */
    gewinner: Promise<Ausloeser | null>;
    /** Beendet das Warten auf ein laufendes Speichern: `true` = fertig, `false` = der Nutzer bleibt hier. */
    warteEnde?: (weiter: boolean) => void;
}

export interface UngespeichertWache {
    /** Irgendwo auf der Seite gibt es Ungespeichertes, oder ein Wechsel ist angehalten. */
    offen: boolean;
    /** Ein Wechsel wartet, bis das laufende Speichern fertig ist. */
    wartet: boolean;
    /** Bricht das Warten ab: Der Nutzer bleibt, gespeichert wird weiter. */
    hierBleiben: () => void;
    /**
     * Fragt nur, wenn dabei etwas verloren ginge. `true` = weiter. Ohne Offenes kommt die Antwort sofort.
     * Wird noch gespeichert, kommt sie erst danach: bei Erfolg ohne Rückfrage, sonst mit.
     * Wollen mehrere zugleich weg, bekommt nur einer `true`: der Seitenwechsel, sonst der zuletzt gewählte.
     * `signal` zieht einen Wechsel zurück, den der Router inzwischen aufgegeben hat.
     */
    darfVerlassen: (art: VerlassenArt, signal?: AbortSignal) => boolean | Promise<boolean>;
    anmelden: (id: string, optionen: () => UngespeichertOptionen) => () => void;
}

export const UngespeichertContext = createContext<UngespeichertWache | null>(null);

const REICHWEITE: Record<VerlassenArt, number> = { thema: 0, reiter: 1, seite: 2 };

/** Das weiteste Ziel aller Auslöser: Danach richtet sich, was verloren ginge. */
const weiteste = ({ ausloeser }: Anfrage) =>
    ausloeser.reduce<VerlassenArt>((bisher, { art }) => (REICHWEITE[art] > REICHWEITE[bisher] ? art : bisher), 'thema');

/** Verlässt jemand die Seite, zählt nur das: Ein Themenwechsel über den Router würde den Seitenwechsel abbrechen. */
const waehleGewinner = (anfrage: Anfrage) =>
    anfrage.ausloeser.filter(({ art }) => art === 'seite' || weiteste(anfrage) !== 'seite').at(-1) ?? null;

/**
 * Die eine Stelle je Seite, die Ungespeichertes kennt und vor dem Verlassen
 * fragt. Die Seite ruft `darfVerlassen` vor jedem Reiter- und Themenwechsel
 * auf und legt `UngespeichertBereich` um ihren Inhalt.
 */
export function useUngespeichertWache(): UngespeichertWache {
    const confirm = useConfirm();
    const anmeldungen = useRef<Anmeldungen>(new Map());
    const laufend = useRef<Anfrage | null>(null);
    const [angemeldet, setAngemeldet] = useState(false);
    /** `weiter`: Der Seitenwechsel ist erlaubt. Die Sperre muss stehen bleiben, bis er durch ist. */
    const [halt, setHalt] = useState<'wartet' | 'weiter' | null>(null);

    const betroffene = useCallback((art: VerlassenArt) =>
        [...anmeldungen.current.values()].map((o) => o()).filter((o) => art !== 'thema' || !o.bleibtBeiThemenwechsel), []);

    /** Fertig gespeichert oder niemand will mehr weg? Erst nach dem Commit prüfen: Beim Neu-Anmelden oder Ersetzen fehlt der Eintrag für einen Moment. */
    const pruefeWartende = useCallback(() => queueMicrotask(() => {
        const anfrage = laufend.current;
        if (anfrage?.ausloeser.length === 0) anfrage.warteEnde?.(false);
        else if (anfrage?.warteEnde && !betroffene(weiteste(anfrage)).some((o) => o.speichert)) anfrage.warteEnde(true);
    }), [betroffene]);

    const anmelden = useCallback((id: string, optionen: () => UngespeichertOptionen) => {
        const alle = anmeldungen.current;
        alle.set(id, optionen);
        setAngemeldet(true);
        pruefeWartende();
        return () => {
            alle.delete(id);
            setAngemeldet(alle.size > 0);
            pruefeWartende();
        };
    }, [pruefeWartende]);

    // Verschwindet die Seite während des Wartens, gibt es nichts mehr zu wechseln.
    useEffect(() => () => laufend.current?.warteEnde?.(false), []);

    const entscheide = useCallback(async (anfrage: Anfrage): Promise<boolean> => {
        while (anfrage.ausloeser.length > 0) {
            const offene = betroffene(weiteste(anfrage));
            if (offene.length === 0) return true;
            if (offene.some((o) => o.speichert)) {
                setHalt('wartet');
                const fertig = await new Promise<boolean>((resolve) => { anfrage.warteEnde = resolve; });
                anfrage.warteEnde = undefined;
                if (!fertig) return false;
                continue;
            }
            setHalt(null);
            const was = offene.length === 1 ? offene[0].was : undefined;
            const weiter = await confirm({
                title: 'Änderungen verwerfen?',
                message: was ? `Die Änderungen an ${was} sind noch nicht gespeichert.` : 'Deine Änderungen sind noch nicht gespeichert.',
                confirmLabel: 'Verwerfen', cancelLabel: 'Abbrechen', variant: 'warning', standardFokus: 'abbrechen',
            });
            if (!weiter) return false;
            // Neu lesen: Bis zur Antwort kann eine Karte gespeichert haben, ihr alter Entwurf darf nicht zurückkommen.
            const art = weiteste(anfrage);
            const nochOffen = betroffene(art);
            // Noch einmal von vorn, wenn wieder gespeichert wird oder ein weiteres Ziel dazukam, das mehr verwirft.
            if (nochOffen.some((o) => o.speichert) || nochOffen.length > offene.length) continue;
            if (anfrage.ausloeser.length === 0) return false;
            // Beim Seitenwechsel verschwindet die Seite samt Entwurf; vorher umzubauen würde den Wechsel stören.
            if (art !== 'seite') nochOffen.forEach((o) => o.verwerfen?.());
            return true;
        }
        return false;
    }, [betroffene, confirm]);

    const darfVerlassen = useCallback((art: VerlassenArt, signal?: AbortSignal): boolean | Promise<boolean> => {
        if (!laufend.current && betroffene(art).length === 0) return true;
        const ich: Ausloeser = { art };
        let anfrage = laufend.current;
        if (anfrage) {
            anfrage.ausloeser.push(ich);
        } else {
            const neue: Anfrage = { ausloeser: [ich], gewinner: Promise.resolve(null) };
            anfrage = neue;
            laufend.current = neue;
            neue.gewinner = entscheide(neue).then((weiter) => {
                laufend.current = null;
                const gewinner = weiter ? waehleGewinner(neue) : null;
                setHalt(gewinner?.art === 'seite' ? 'weiter' : null);
                return gewinner;
            });
        }
        const { ausloeser, gewinner } = anfrage;
        signal?.addEventListener('abort', () => {
            ausloeser.splice(ausloeser.indexOf(ich), 1);
            pruefeWartende();
        }, { once: true });
        return gewinner.then((g) => g === ich);
    }, [betroffene, entscheide, pruefeWartende]);

    const hierBleiben = useCallback(() => laufend.current?.warteEnde?.(false), []);

    const offen = angemeldet || halt !== null;
    const wartet = halt === 'wartet';
    return useMemo(() => ({ offen, wartet, hierBleiben, darfVerlassen, anmelden }), [offen, wartet, hierBleiben, darfVerlassen, anmelden]);
}

/**
 * Meldet einen geänderten Entwurf an. Karten mit `KartenFuss` brauchen das nicht selbst. Ohne `UngespeichertBereich` wirkungslos.
 * Eine Karte, die selbst speichert, gibt `speichert` mit: Dann bleibt sie bis zum Ende angemeldet.
 */
export function useUngespeichert(geaendert: boolean, optionen: UngespeichertOptionen = {}) {
    const id = useId();
    const anmelden = useContext(UngespeichertContext)?.anmelden;
    const speichert = !!optionen.speichert;
    const aktuell = useRef(optionen);
    useLayoutEffect(() => { aktuell.current = optionen; });
    useEffect(() => {
        if (!(geaendert || speichert) || !anmelden) return;
        return anmelden(id, () => aktuell.current);
    }, [geaendert, speichert, anmelden, id]);
}
