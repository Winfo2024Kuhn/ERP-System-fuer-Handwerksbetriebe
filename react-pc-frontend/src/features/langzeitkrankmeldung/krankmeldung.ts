import type { Phase, PhasenTyp } from '../../components/langzeitkrankmeldung/phasen';
import { formatDatum, parseIsoDatum, plusTage } from '../../lib/datum';

export type KrankmeldungStatus = 'LAUFEND' | 'BEENDET' | 'ABGEBROCHEN';

export interface StufenplanTag {
    datum: string;
    geplanteStunden: number;
    gestempelteStunden: number;
    ueberPlan: boolean;
}

/** Eine lange Krankheit, wie sie Liste und Detail unter `/api/langzeitkrankmeldungen` liefern. */
export interface Krankmeldung {
    id: number;
    mitarbeiterId: number;
    mitarbeiterName: string;
    beginn: string;
    ende: string | null;
    status: KrankmeldungStatus;
    statusLabel: string;
    lohnfortzahlungBis: string;
    notiz: string | null;
    version: number;
    /** Läuft noch, die Lohnfortzahlung ist vorbei und kein Abschnitt folgt darauf. */
    umstellungFaellig: boolean;
    /** Typ und Name sind `null`, wenn heute kein Abschnitt gilt (abgeschlossen oder {@link umstellungFaellig}). */
    aktuellePhaseTyp: PhasenTyp | null;
    aktuellePhaseLabel: string | null;
    /** 0 am letzten Tag der Lohnfortzahlung, danach negativ. */
    restTageLohnfortzahlung: number | null;
    heuteGeplanteStunden: number | null;
    geplanteRueckkehr: string | null;
    phasen: Phase[];
    stufenplanTage?: StufenplanTag[];
}

/** „Auf Krankengeld umstellen“ gibt es ab dem letzten Tag der Lohnfortzahlung, bis ein Abschnitt darauf folgt. */
export function kannUmstellen(m: Krankmeldung): boolean {
    if (m.status !== 'LAUFEND') return false;
    if (m.umstellungFaellig) return true;
    return m.aktuellePhaseTyp === 'LOHNFORTZAHLUNG'
        && m.restTageLohnfortzahlung === 0
        && !m.phasen.some((phase) => phase.vonDatum > m.lohnfortzahlungBis);
}

/** Wie es um die Lohnfortzahlung steht, als kurzer Satz; `null`, wenn es dazu nichts zu sagen gibt. */
export function lohnfortzahlungsText(m: Krankmeldung): string | null {
    const rest = m.restTageLohnfortzahlung;
    if (m.status !== 'LAUFEND' || rest === null) return null;
    if (rest < 0) {
        // Wurde früher umgestellt, endete sie vor dem Stichtag.
        const ende = m.phasen.find((phase) => phase.typ === 'LOHNFORTZAHLUNG')?.bisDatum ?? m.lohnfortzahlungBis;
        return `Lohnfortzahlung endete am ${formatDatum(ende)}`;
    }
    // Läuft schon Krankengeld oder ein Stufenplan, wären „noch 12 Tage“ falsch.
    if (m.aktuellePhaseTyp !== 'LOHNFORTZAHLUNG') return null;
    if (rest === 0) return 'Lohnfortzahlung endet heute';
    return `Noch ${rest.toLocaleString('de-DE')} ${rest === 1 ? 'Tag' : 'Tage'} Lohnfortzahlung`;
}

/** Der Server will den letzten Krankheitstag: der Tag vor dem ersten Arbeitstag. */
export function letzterKrankheitstag(ersterArbeitstag: string): string | null {
    return plusTage(ersterArbeitstag, -1);
}

/** Heute, frühestens aber der Tag nach dem Krankheitsbeginn. */
export function ersterArbeitstagVorgabe(beginn: string, heute: string): string {
    const fruehestens = plusTage(beginn, 1) ?? heute;
    return heute > fruehestens ? heute : fruehestens;
}

/** Ein Jahr ab heute; weiter in die Zukunft nimmt der Server nichts an. */
export function spaetesterArbeitstag(heute: string): string {
    const [jahr, monat, tag] = heute.split('-');
    const inEinemJahr = `${Number(jahr) + 1}-${monat}-${tag}`;
    // Den 29.02. gibt es im Folgejahr nicht.
    return parseIsoDatum(inEinemJahr) ? inEinemJahr : `${Number(jahr) + 1}-02-28`;
}

/** Fehlertext zum Feld „Erster Arbeitstag“, `null` wenn alles passt. */
export function fehlerErsterArbeitstag(ersterArbeitstag: string, beginn: string, heute: string): string | null {
    if (!ersterArbeitstag) return 'Bitte wähl den ersten Arbeitstag.';
    if (ersterArbeitstag <= beginn) return `Der erste Arbeitstag muss nach dem ${formatDatum(beginn)} liegen, dem Beginn der Krankheit.`;
    const spaetestens = spaetesterArbeitstag(heute);
    if (ersterArbeitstag > spaetestens) return `Der erste Arbeitstag darf höchstens ein Jahr in der Zukunft liegen, spätestens am ${formatDatum(spaetestens)}.`;
    return null;
}

/** Letzter Abschnitt nach Datum, `undefined` ohne Abschnitte. */
function letzterAbschnitt(phasen: Phase[]): Phase | undefined {
    return phasen.reduce<Phase | undefined>((letzte, phase) => (!letzte || phase.vonDatum > letzte.vonDatum ? phase : letzte), undefined);
}

/**
 * Warnung, wenn beim Abschließen Krankheitstage nach der Lohnfortzahlung ohne Krankengeld blieben.
 * Es zählt der gewählte Tag, nicht heute; ist Umstellen noch nicht möglich, sagt der Text, ab wann.
 */
export function hinweisOhneKrankengeld(m: Krankmeldung, letzterTag: string | null): string | null {
    if (letzterTag === null || letzterTag <= m.lohnfortzahlungBis || letzterAbschnitt(m.phasen)?.typ !== 'LOHNFORTZAHLUNG') return null;
    const bis = formatDatum(m.lohnfortzahlungBis);
    return kannUmstellen(m)
        ? `Die Tage nach dem ${bis} sind noch nicht auf Krankengeld umgestellt. Stell zuerst um, sonst stehen sie beim Steuerbüro als normale Krankheit.`
        : `Die Lohnfortzahlung endet am ${bis}. Danach zahlt die Krankenkasse. Stell ab diesem Tag zuerst auf Krankengeld um und schließ erst dann ab, sonst stehen die Tage danach beim Steuerbüro als normale Krankheit.`;
}
