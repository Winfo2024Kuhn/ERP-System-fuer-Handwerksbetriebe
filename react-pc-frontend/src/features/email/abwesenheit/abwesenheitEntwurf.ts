import { parseIsoDatum } from '../../../lib/datum';
import { htmlToText } from '../../../lib/htmlSanitizer';
import type { Abwesenheit, AbwesenheitAnfrage, BetriebAnfrage, BetriebsAbwesenheit, Vorschlag, Zeitraum } from './abwesenheitApi';
import { zeitraumText } from './abwesenheitTexte';
import { ohneAltenTitel } from './platzhalter';

/** Was im Formular steht. Die letzten drei Felder nutzt nur der Betrieb. */
export interface AbwesenheitEntwurf extends Zeitraum {
    id: number | null;
    aktiv: boolean;
    betreff: string;
    nachricht: string;
    signaturAnhaengen: boolean;
    titel: string;
    allePostfaecher: boolean;
    postfachIds: number[];
    /** Alter Eintrag ohne Postfach (Standard-Konto): darf so gespeichert bleiben. */
    altOhnePostfach?: boolean;
}

/** Neue Abwesenheit: Bis auf Von und Bis kann alles so bleiben. */
export const neuerEntwurf = (vorschlag: Vorschlag, teil: Partial<AbwesenheitEntwurf> = {}): AbwesenheitEntwurf => ({
    id: null, von: '', bis: '', aktiv: true, ...vorschlag, signaturAnhaengen: true, titel: '', allePostfaecher: false, postfachIds: [], ...teil,
});

export const ausEintrag = ({ id, von, bis, aktiv, betreff, nachricht, signaturAnhaengen }: Abwesenheit): AbwesenheitEntwurf => ({
    id, von, bis, aktiv, betreff, nachricht, signaturAnhaengen, titel: '', allePostfaecher: false, postfachIds: [],
});

export const ausBetriebsEintrag = (e: BetriebsAbwesenheit): AbwesenheitEntwurf => ({
    ...ausEintrag(e), titel: e.titel, allePostfaecher: e.allePostfaecher, postfachIds: e.postfaecher.map((p) => p.id),
    altOhnePostfach: !e.allePostfaecher && e.postfaecher.length === 0,
});

/** Neue Abwesenheit mit dem Text einer früheren. */
export const entwurfMitText = ({ betreff, nachricht, signaturAnhaengen }: Abwesenheit, teil: Partial<AbwesenheitEntwurf> = {}): AbwesenheitEntwurf =>
    neuerEntwurf({ betreff: ohneAltenTitel(betreff), nachricht: ohneAltenTitel(nachricht) }, { signaturAnhaengen, ...teil });

export const personAnfrage = ({ id, von, bis, aktiv, betreff, nachricht, signaturAnhaengen }: Omit<AbwesenheitEntwurf, 'titel' | 'allePostfaecher' | 'postfachIds'>): AbwesenheitAnfrage => ({
    id, von, bis, aktiv, betreff: betreff.trim() || null, nachricht, signaturAnhaengen,
});

export const betriebAnfrage = (e: AbwesenheitEntwurf): BetriebAnfrage => ({
    ...personAnfrage(e), titel: e.titel.trim() || null, allePostfaecher: e.allePostfaecher, postfachIds: e.allePostfaecher ? [] : e.postfachIds,
});

const beruehrt = (a: Zeitraum, b: Zeitraum) => a.von <= b.bis && b.von <= a.bis;

export const findeUeberschneidung = <T extends Zeitraum>(eintraege: T[], zeitraum: Zeitraum): T | undefined => eintraege.find((e) => beruehrt(e, zeitraum));

/** Fehler je Feld. `offen` ist der erste Grund, warum noch nicht gespeichert werden kann. */
export interface EntwurfFehler {
    bis?: string;
    nachricht?: string;
    postfaecher?: string;
    offen: string | null;
}

interface PruefKontext {
    heute: string;
    /** Weitere Abwesenheiten derselben Person: Zwei eingeschaltete dürfen sich nicht überschneiden. */
    andere?: Abwesenheit[];
    betrieb?: boolean;
}

/** Prüft wie der Server, mit denselben Sätzen, damit Fehler schon beim Ausfüllen am Feld stehen. */
export function pruefeEntwurf(e: AbwesenheitEntwurf, { heute, andere = [], betrieb = false }: PruefKontext): EntwurfFehler {
    const fehler: Omit<EntwurfFehler, 'offen'> = {};
    const doppelt = e.aktiv ? findeUeberschneidung(andere.filter((a) => a.aktiv && a.id !== e.id), e) : undefined;
    if (e.von && e.bis) {
        if (e.bis < e.von) fehler.bis = 'Das Ende liegt vor dem Beginn. Bitte prüf die Daten.';
        else if (e.aktiv && e.bis < heute) fehler.bis = 'Dieser Zeitraum ist schon vorbei. Bitte wähl ein Ende ab heute.';
        else if (doppelt) fehler.bis = `In diesem Zeitraum gibt es schon eine Abwesenheit (${zeitraumText(doppelt.von, doppelt.bis)}). Bitte ändere diese oder wähl andere Tage.`;
    }
    if (betrieb && !e.allePostfaecher && e.postfachIds.length === 0 && !e.altOhnePostfach) fehler.postfaecher = 'Bitte wähl mindestens ein Postfach aus.';
    if (!htmlToText(e.nachricht).trim()) fehler.nachricht = 'Bitte schreib eine Nachricht.';
    const ohneDatum = e.von && e.bis ? null : 'Bitte gib an, von wann bis wann du abwesend bist.';
    return { ...fehler, offen: ohneDatum ?? fehler.bis ?? fehler.postfaecher ?? fehler.nachricht ?? null };
}

/** Zeitraum aus der Adresse (Vorschlag der Glocke). Falsche oder vergangene Daten zählen nicht. */
export function liesZeitraum(params: URLSearchParams, heute: string): Zeitraum | null {
    const von = params.get('von') ?? '';
    const bis = params.get('bis') ?? '';
    if (!parseIsoDatum(von) || !parseIsoDatum(bis) || bis < von || bis < heute) return null;
    return { von, bis };
}
