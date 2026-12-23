import type { NummernBereich, NummernRegel } from './nummernTypen';

/** Fertige Formate zur Auswahl. STANDARD und BISHER sind das Verhalten bei der Auslieferung. */
export type FormatId = 'STANDARD' | 'BISHER' | 'EINFACH' | 'JAHR' | 'MONAT' | 'KUNDE' | 'KUNDE_IM_JAHR' | 'EIGEN';

type FormatWerte = Pick<NummernRegel, 'muster' | 'zaehltNeu' | 'zaehltJe' | 'ersteZahl'>;
type FertigesFormat = Exclude<FormatId, 'STANDARD' | 'EIGEN'>;

const FORMATE: Record<FertigesFormat, FormatWerte> = {
    BISHER: { muster: '{JJJJ}/{MM}/{NR:5}', zaehltNeu: 'MONAT', zaehltJe: 'BETRIEB', ersteZahl: 1 },
    EINFACH: { muster: '{NR}', zaehltNeu: 'NIE', zaehltJe: 'BETRIEB', ersteZahl: 1 },
    JAHR: { muster: '{JJJJ}-{NR:4}', zaehltNeu: 'JAHR', zaehltJe: 'BETRIEB', ersteZahl: 1 },
    MONAT: { muster: '{JJJJ}-{MM}-{NR:4}', zaehltNeu: 'MONAT', zaehltJe: 'BETRIEB', ersteZahl: 1 },
    KUNDE: { muster: '{JJJJ}-{KN}-{NR}', zaehltNeu: 'JAHR', zaehltJe: 'KUNDE', ersteZahl: 1 },
    KUNDE_IM_JAHR: { muster: '{JJJJ}/{MM}/{KJ:3}{NR:2}', zaehltNeu: 'JAHR', zaehltJe: 'KUNDE', ersteZahl: 0 },
};

const FERTIGE = Object.keys(FORMATE) as FertigesFormat[];

const passtZuBereich = (id: FertigesFormat, bereich: NummernBereich) => id !== 'BISHER' || bereich === 'DOKUMENT';

export function formatOptionen(bereich: NummernBereich, jahr: number): { value: FormatId; label: string }[] {
    const namen: Record<FertigesFormat, string> = {
        BISHER: `Bisheriges Format (${jahr}/11/00042)`,
        EINFACH: 'Einfach hochzählen (42)',
        JAHR: `Mit Jahr (${jahr}-0042)`,
        MONAT: `Mit Jahr und Monat (${jahr}-11-0042)`,
        KUNDE: `Mit Kundennummer (${jahr}-10023-1)`,
        KUNDE_IM_JAHR: `Kunde im Jahr + laufende Zahl (${jahr}/11/09600)`,
    };
    const standard: { value: FormatId; label: string }[] = bereich === 'DOKUMENT' ? [] : [{
        value: 'STANDARD',
        label: bereich === 'AUFTRAG' ? `Wie bisher (${jahr}/11/09600)` : 'Keine eigene Nummer (wie bisher)',
    }];
    return [
        ...standard,
        ...FERTIGE.filter((id) => passtZuBereich(id, bereich)).map((id) => ({ value: id, label: namen[id] })),
        { value: 'EIGEN', label: 'Eigenes Muster' },
    ];
}

/** Welches fertige Format eine gespeicherte Regel ist. Weicht etwas ab, ist es ein eigenes Muster. */
export function formatVon(regel: NummernRegel): FormatId {
    if (regel.format === 'STANDARD') return 'STANDARD';
    return FERTIGE.find((id) => {
        const f = FORMATE[id];
        return passtZuBereich(id, regel.bereich)
            && f.muster === regel.muster && f.zaehltNeu === regel.zaehltNeu
            && f.zaehltJe === regel.zaehltJe && f.ersteZahl === regel.ersteZahl;
    }) ?? 'EIGEN';
}

/** Regel mit dem gewählten Format. Texte davor und dahinter bleiben stehen. */
export function mitFormat(regel: NummernRegel, id: FormatId): NummernRegel {
    if (id === 'STANDARD') return { ...regel, format: 'STANDARD' };
    if (id === 'EIGEN') {
        if (regel.format === 'MUSTER') return regel;
        return { ...regel, format: 'MUSTER', ...FORMATE[regel.bereich === 'AUFTRAG' ? 'KUNDE_IM_JAHR' : 'JAHR'] };
    }
    return {
        ...regel,
        format: 'MUSTER',
        ...FORMATE[id],
        folgedokumenteUebernehmen: regel.bereich === 'DOKUMENT' && id !== 'BISHER',
    };
}
