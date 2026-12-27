/** Reine Uhrzeit-Regeln der Tagesansicht (ohne React, mit Test). */
import { validateTimeInput } from '../../components/ui/time-input';
import { getNextTempBookingId, istAbwesenheitTyp, type Buchung } from './kalenderTypen';

export type ZeitFeld = 'startZeit' | 'endeZeit';
/** Liefert den angezeigten Wert eines Zeitfelds (Entwurf oder gespeicherter Stand). */
export type ZeitEntwurf = (buchung: Buchung, feld: ZeitFeld) => string;
export type ZeitEntwuerfe = Record<string, string>;

export const entwurfSchluessel = (id: number, feld: ZeitFeld) => `${id}:${feld}`;

/** „HH:mm“ (auch mit Sekunden) in Minuten seit Mitternacht, ungültig = -1. */
export function parseZeit(zeit: string | null | undefined): number {
    const geprueft = validateTimeInput(zeit?.substring(0, 5) ?? '', { label: 'Uhrzeit', required: true });
    if (!geprueft.valid || !geprueft.value) return -1;
    const [h, m] = geprueft.value.split(':').map(Number);
    return h * 60 + m;
}

/** Entwurf, sonst der gespeicherte Stand ohne Sekunden. Nur Anzeige: Welche Uhrzeit mitgeschickt wird, entscheidet `speicherInhalt`. */
export function zeitEntwurfAus(entwuerfe: ZeitEntwuerfe): ZeitEntwurf {
    return (buchung, feld) => {
        const bestand = buchung[feld] ?? '';
        return entwuerfe[entwurfSchluessel(buchung.id, feld)] ??
            (buchung.id > 0 && /^\d{2}:\d{2}:\d{2}$/.test(bestand) ? bestand.substring(0, 5) : bestand);
    };
}

const minutenAlsZeit = (minuten: number) =>
    `${String(Math.floor(minuten / 60)).padStart(2, '0')}:${String(minuten % 60).padStart(2, '0')}`;

const uhrzeit = (zeit: string | null) => (zeit ? zeit.substring(0, 5) : 'offen');

/** „07:00–11:27“ bzw. „07:00–offen“ */
export const zeitraumText = (buchung: Buchung) => `${uhrzeit(buchung.startZeit)}–${uhrzeit(buchung.endeZeit)}`;

/** Ende liegt nicht nach dem Beginn (beide Zeiten gültig) – Nachtschichten werden nicht unterstützt. */
export function endeVorBeginn(buchung: Buchung, zeitEntwurf: ZeitEntwurf): boolean {
    if (istAbwesenheitTyp(buchung.typ)) return false;
    const start = parseZeit(zeitEntwurf(buchung, 'startZeit'));
    const ende = parseZeit(zeitEntwurf(buchung, 'endeZeit'));
    return start >= 0 && ende >= 0 && ende <= start;
}

/** Text für das Feld „Dauer“; über Mitternacht wird nicht gerechnet. */
export function dauerAnzeige(buchung: Buchung, zeitEntwurf: ZeitEntwurf): string {
    if (endeVorBeginn(buchung, zeitEntwurf)) return 'Ende vor Beginn';
    const start = parseZeit(zeitEntwurf(buchung, 'startZeit'));
    const ende = parseZeit(zeitEntwurf(buchung, 'endeZeit'));
    if (start < 0 || ende < 0) return '–';
    const diff = ende - start;
    return `${Math.floor(diff / 60)}:${(diff % 60).toString().padStart(2, '0')}h`;
}

/** Vorbelegung einer neuen Buchung: beginnt am Ende der letzten Buchung mit Ende. */
export function zeitenFuerNeueBuchung(buchungen: Buchung[], zeitEntwurf: ZeitEntwurf): { start: string; ende: string } {
    const mitEnde = buchungen
        .filter(b => b.endeZeit && b.endeZeit.trim() !== '' && !istAbwesenheitTyp(b.typ))
        .sort((a, b) => parseZeit(zeitEntwurf(a, 'endeZeit')) - parseZeit(zeitEntwurf(b, 'endeZeit')));
    const letzte = mitEnde[mitEnde.length - 1];
    if (!letzte) return { start: '08:00', ende: '16:00' };
    const start = zeitEntwurf(letzte, 'endeZeit').substring(0, 5);
    if (!/^\d{2}:\d{2}$/.test(start)) return { start: '08:00', ende: '16:00' };
    const minuten = parseZeit(start);
    if (minuten < 0 || minuten < 16 * 60) return { start, ende: '16:00' };
    if (minuten < 17 * 60) return { start, ende: '17:00' };
    return { start, ende: minutenAlsZeit(Math.min(23 * 60 + 59, minuten + 60)) };
}

export interface PausenSchnitt {
    buchungen: Buchung[];
    /** Gespeicherte Buchungen, die der Schnitt verändert hat. */
    geaenderteIds: number[];
    entwuerfe: ZeitEntwuerfe;
}

interface PausenSchnittEingabe {
    buchungen: Buchung[];
    pauseStart: string;
    pauseEnde: string;
    pauseId: number;
    neuePause?: Buchung;
    zeitEntwurf: ZeitEntwurf;
}

/** Zeitraum in Minuten seit Mitternacht, das Ende gehört nicht mehr dazu. */
export interface Zeitraum { start: number; ende: number }

/** Was von einem Zeitraum übrig bleibt, wenn ein anderer herausgenommen wird (0 bis 2 Teile). */
export function zeitraumOhne(zeitraum: Zeitraum, weg: Zeitraum): Zeitraum[] {
    if (weg.start >= zeitraum.ende || weg.ende <= zeitraum.start) return [zeitraum];
    return [
        { start: zeitraum.start, ende: weg.start },
        { start: weg.ende, ende: zeitraum.ende },
    ].filter(teil => teil.ende > teil.start);
}

/**
 * Verteilt eine Buchung auf mindestens einen Zeitraum: Der erste behält die ID, jeder weitere
 * wird eine neue Buchung. Unveränderte Uhrzeiten bleiben samt Sekunden stehen.
 */
export function verteileBuchung(buchung: Buchung, bisher: Zeitraum, teile: Zeitraum[]): Buchung[] {
    return teile.map((teil, index) => ({
        ...buchung,
        ...(index > 0 ? { id: getNextTempBookingId(), abgeteiltVon: buchung.id } : {}),
        ...(teil.start !== bisher.start ? { startZeit: minutenAlsZeit(teil.start) } : {}),
        ...(teil.ende !== bisher.ende ? { endeZeit: minutenAlsZeit(teil.ende) } : {}),
        dauerMinuten: teil.ende - teil.start,
        dauerFormatiert: null,
    }));
}

/**
 * Schneidet eine Pause in überlappende Arbeitszeiten ein: liegt sie mitten in einer Buchung,
 * wird diese geteilt; überlappt sie Anfang oder Ende, wird die Buchung gekürzt. Arbeit, die
 * ganz in der Pause liegt, bleibt unverändert stehen.
 */
export function schneidePauseEin({ buchungen, pauseStart, pauseEnde, pauseId, neuePause, zeitEntwurf }: PausenSchnittEingabe): PausenSchnitt {
    const pause: Zeitraum = { start: parseZeit(pauseStart), ende: parseZeit(pauseEnde) };
    const mitPause = neuePause ? [...buchungen, neuePause] : buchungen;
    if (pause.start < 0 || pause.ende <= pause.start) return { buchungen: mitPause, geaenderteIds: [], entwuerfe: {} };

    const geaenderteIds: number[] = [];
    const entwuerfe: ZeitEntwuerfe = {};
    const ergebnis = mitPause.flatMap(b => {
        if (b.id === pauseId || b.typ === 'PAUSE' || istAbwesenheitTyp(b.typ)) return [b];
        const bisher: Zeitraum = { start: parseZeit(zeitEntwurf(b, 'startZeit')), ende: parseZeit(zeitEntwurf(b, 'endeZeit')) };
        if (bisher.start < 0 || bisher.ende <= bisher.start) return [b];
        const teile = zeitraumOhne(bisher, pause);
        if (teile.length === 0 || teile[0] === bisher) return [b];

        if (b.id > 0) geaenderteIds.push(b.id);
        const neu = verteileBuchung(b, bisher, teile);
        neu.forEach((teil, index) => {
            entwuerfe[entwurfSchluessel(teil.id, 'startZeit')] = minutenAlsZeit(teile[index].start);
            entwuerfe[entwurfSchluessel(teil.id, 'endeZeit')] = minutenAlsZeit(teile[index].ende);
        });
        return neu;
    });

    const startVon = (b: Buchung) => (entwuerfe[entwurfSchluessel(b.id, 'startZeit')] || zeitEntwurf(b, 'startZeit') || b.startZeit || '').substring(0, 5);
    ergebnis.sort((a, b) => parseZeit(startVon(a)) - parseZeit(startVon(b)));
    return { buchungen: ergebnis, geaenderteIds, entwuerfe };
}
