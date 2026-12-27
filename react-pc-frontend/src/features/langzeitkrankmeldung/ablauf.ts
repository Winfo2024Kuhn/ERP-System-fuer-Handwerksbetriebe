import type { PhasenTyp } from '../../components/langzeitkrankmeldung/phasen';
import type { SchrittleisteSchritt } from '../../components/ui/schrittleiste';
import { formatDatum, parseIsoDatum } from '../../lib/datum';
import { kannUmstellen, type Krankmeldung } from './krankmeldung';

/** „Mustermann, Max“ → „Max Mustermann“; ein Name ohne Komma bleibt, wie er ist. */
export function vornameNachname(name: string): string {
    const [nachname, vorname = ''] = name.split(',').map((teil) => teil.trim());
    return `${vorname} ${nachname}`.trim();
}

export function vornameAus(name: string): string {
    return vornameNachname(name).split(' ')[0];
}

/** So viele Tage vor dem Ende der Lohnfortzahlung kündigt die Seite das Umstellen an, wie die Glocke. */
const VORLAUF_TAGE = 7;

export interface NaechsterSchritt {
    satz: string;
    /** Der eine Hauptknopf; `null`, wenn gerade nichts zu tun ist. */
    knopf: 'umstellen' | 'zurueck' | null;
    /** Hebt den Kasten hervor. */
    dringend: boolean;
}

/** Was jetzt dran ist; `null` bei abgeschlossenen und zurückgenommenen Krankmeldungen. */
export function naechsterSchritt(m: Krankmeldung, heute: string): NaechsterSchritt | null {
    if (m.status !== 'LAUFEND') return null;
    const vorname = vornameAus(m.mitarbeiterName);
    const ruhig = (satz: string): NaechsterSchritt => ({ satz, knopf: null, dringend: false });
    // Wurde früher umgestellt, endet die Lohnfortzahlung vor dem Stichtag.
    const lohnBis = formatDatum(m.phasen.find((phase) => phase.typ === 'LOHNFORTZAHLUNG')?.bisDatum ?? m.lohnfortzahlungBis);

    if (kannUmstellen(m)) {
        const satz = m.umstellungFaellig
            ? `Der Betrieb hat bis ${lohnBis} Lohn gezahlt. Jetzt zahlt die Krankenkasse.`
            : 'Heute zahlt der Betrieb zum letzten Mal Lohn. Ab morgen zahlt die Krankenkasse.';
        return { satz, knopf: 'umstellen', dringend: true };
    }
    if (heute < m.beginn) return ruhig(`Die Krankheit beginnt am ${formatDatum(m.beginn)}. Bis dahin ist nichts zu tun.`);
    if (m.aktuellePhaseTyp === 'LOHNFORTZAHLUNG') {
        const rest = m.restTageLohnfortzahlung;
        const folgtSchonEtwas = m.phasen.some((phase) => phase.typ !== 'LOHNFORTZAHLUNG');
        return rest !== null && rest <= VORLAUF_TAGE && !folgtSchonEtwas
            ? { satz: `Bald umstellen: Der Betrieb zahlt nur noch bis ${lohnBis} Lohn. Ab diesem Tag kannst du hier auf Krankengeld umstellen.`, knopf: null, dringend: true }
            : ruhig(`Nichts zu tun. Der Betrieb zahlt noch bis ${lohnBis} Lohn.`);
    }
    if (m.aktuellePhaseTyp === 'WIEDEREINGLIEDERUNG') {
        return { satz: `${vorname} kommt langsam zurück. Sobald ${vorname} wieder voll arbeitet, schließ hier ab.`, knopf: 'zurueck', dringend: false };
    }
    return ruhig(`Nichts zu tun, bis ${vorname} zurückkommt.`);
}

const SCHRITTE: { id: string; titel: string; phase?: PhasenTyp }[] = [
    { id: 'gemeldet', titel: 'Krank gemeldet' },
    { id: 'lohn', titel: 'Betrieb zahlt Lohn' },
    { id: 'krankenkasse', titel: 'Krankenkasse zahlt', phase: 'KRANKENGELD' },
    { id: 'langsam', titel: 'Langsam zurück', phase: 'WIEDEREINGLIEDERUNG' },
    { id: 'wieder-da', titel: 'Wieder da' },
];

/** Stelle des aktuellen Schritts in {@link SCHRITTE}; hinter dem letzten, wenn alles erledigt ist. */
function aktuelleStelle(m: Krankmeldung, heute: string): number {
    if (m.status === 'BEENDET') return m.ende !== null && heute <= m.ende ? 4 : 5;
    if (heute < m.beginn) return 0;
    if (m.umstellungFaellig) return 2;
    if (m.aktuellePhaseTyp === 'LOHNFORTZAHLUNG') return 1;
    return m.aktuellePhaseTyp === 'WIEDEREINGLIEDERUNG' ? 3 : 2;
}

/** Die fünf Schritte einer langen Krankheit mit ihrem Stand; leer, wenn die Krankmeldung zurückgenommen wurde. */
export function schritteFuer(m: Krankmeldung, heute: string): SchrittleisteSchritt[] {
    if (m.status === 'ABGEBROCHEN') return [];
    const aktuell = aktuelleStelle(m, heute);
    return SCHRITTE.map(({ id, titel, phase }, stelle) => {
        if (stelle === aktuell) return { id, titel, zustand: 'aktiv' };
        if (stelle > aktuell) return { id, titel, zustand: 'offen', hinweis: id === 'langsam' ? 'nur falls nötig' : undefined };
        return phase && !m.phasen.some((p) => p.typ === phase)
            ? { id, titel, zustand: 'uebersprungen', hinweis: 'nicht nötig' }
            : { id, titel, zustand: 'erledigt' };
    });
}

export type LinkZiel = { art: 'neu'; mitarbeiterId: string; beginn: string } | { art: 'meldung'; id: number };

function ganzeZahl(wert: string | null): number | null {
    return wert && /^[1-9]\d{0,14}$/.test(wert) ? Number(wert) : null;
}

/** Links aus der Glocke. Die Adresse kann jeder ändern: Unsinnige Werte bleiben leer. */
export function linkZiel(params: URLSearchParams, heute: string): LinkZiel | null {
    const id = ganzeZahl(params.get('meldungId'));
    if (id !== null) return { art: 'meldung', id };
    if (params.get('neu') !== '1') return null;
    const beginn = params.get('beginn') ?? '';
    const jahre = Number(beginn.slice(0, 4)) - Number(heute.slice(0, 4));
    return {
        art: 'neu',
        mitarbeiterId: String(ganzeZahl(params.get('mitarbeiterId')) ?? ''),
        // Grob wie der Server: höchstens 2 Jahre zurück und 1 Jahr voraus.
        beginn: parseIsoDatum(beginn) && jahre >= -2 && jahre <= 1 ? beginn : '',
    };
}
