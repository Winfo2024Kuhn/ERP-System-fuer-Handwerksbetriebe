import type { EinstellungenSpeichern } from '../../../../features/telefon/api';
import type { Anrufbeantworter, TelefonEinstellungen, TelefonVerbindungstest } from '../../../../features/telefon/types';

const STANDARD_ADRESSE = 'fritz.box';
const STANDARD_MONATE = 12;

export interface AbAuswahl extends Anrufbeantworter {
    gewaehlt: boolean;
}

/** Was im Formular steht. Nicht gewählte Nummern und Anrufbeantworter sind nur ein Angebot der FRITZ!Box. */
export interface FritzboxEntwurf {
    aktiv: boolean;
    host: string;
    benutzer: string;
    /** Leer heißt „so lassen“: Das gespeicherte Passwort kommt nie vom Server zurück. */
    passwort: string;
    nummern: { nummer: string; gewaehlt: boolean }[];
    anrufbeantworter: AbAuswahl[];
    monateAnrufe: string;
    monateNachrichten: string;
}

/** Ganze Zahl in [min, max] aus einem Texteingabefeld, sonst null. */
export function ganzeZahl(eingabe: string, min: number, max: number): number | null {
    if (!/^\d+$/.test(eingabe.trim())) return null;
    const zahl = Number(eingabe.trim());
    return zahl >= min && zahl <= max ? zahl : null;
}

export function entwurfAus(daten: TelefonEinstellungen): FritzboxEntwurf {
    return {
        aktiv: daten.aktiv,
        host: daten.host?.trim() || STANDARD_ADRESSE,
        benutzer: daten.benutzer ?? '',
        passwort: '',
        nummern: (daten.geschaeftsnummern ?? []).map((nummer) => ({ nummer, gewaehlt: true })),
        anrufbeantworter: (daten.anrufbeantworter ?? []).map(({ index, name }) => ({ index, name, gewaehlt: true })).sort((a, b) => a.index - b.index),
        monateAnrufe: String(daten.aufbewahrungAnrufeMonate || STANDARD_MONATE),
        monateNachrichten: String(daten.aufbewahrungSprachnachrichtenMonate || STANDARD_MONATE),
    };
}

/** Ergänzt, was die FRITZ!Box beim Verbindungstest meldet. Ohne bisherige Auswahl wird alles angehakt. */
export function mitGemeldeten(entwurf: FritzboxEntwurf, { eigeneNummern, anrufbeantworter }: Pick<TelefonVerbindungstest, 'eigeneNummern' | 'anrufbeantworter'>): FritzboxEntwurf {
    const nummernGewaehlt = entwurf.nummern.some((n) => n.gewaehlt);
    const abGewaehlt = entwurf.anrufbeantworter.some((ab) => ab.gewaehlt);
    const neueNummern = [...new Set(eigeneNummern ?? [])].filter((n) => !entwurf.nummern.some((alt) => alt.nummer === n));
    // Gewählte Namen haben Vorrang, die hat der Betrieb bewusst vergeben.
    const behalten = entwurf.anrufbeantworter.filter((ab) => ab.gewaehlt);
    const neueAbs = (anrufbeantworter ?? []).filter((ab) => !behalten.some((alt) => alt.index === ab.index));
    return {
        ...entwurf,
        nummern: nummernGewaehlt
            ? [...entwurf.nummern, ...neueNummern.map((nummer) => ({ nummer, gewaehlt: false }))]
            : [...entwurf.nummern.map((n) => n.nummer), ...neueNummern].map((nummer) => ({ nummer, gewaehlt: (eigeneNummern ?? []).includes(nummer) })),
        anrufbeantworter: [...behalten, ...neueAbs.map(({ index, name }) => ({ index, name, gewaehlt: !abGewaehlt }))].sort((a, b) => a.index - b.index),
    };
}

/** Was vor dem Speichern noch fehlt, oder `null`. */
export function pruefeEntwurf(entwurf: FritzboxEntwurf): string | null {
    if (entwurf.aktiv && !entwurf.host.trim()) return 'Trag die Adresse der FRITZ!Box ein, meist „fritz.box“.';
    if (ganzeZahl(entwurf.monateAnrufe, 1, 120) === null || ganzeZahl(entwurf.monateNachrichten, 1, 120) === null) {
        return 'Aufbewahrung bitte als ganze Zahl zwischen 1 und 120 Monaten angeben.';
    }
    const ohneName = entwurf.anrufbeantworter.find((ab) => ab.gewaehlt && !ab.name.trim());
    return ohneName ? `Gib dem Anrufbeantworter ${ohneName.index + 1} einen Namen.` : null;
}

export function fuerServer(entwurf: FritzboxEntwurf): EinstellungenSpeichern {
    return {
        aktiv: entwurf.aktiv,
        host: entwurf.host.trim(),
        benutzer: entwurf.benutzer.trim(),
        passwort: entwurf.passwort || null,
        geschaeftsnummern: entwurf.nummern.filter((n) => n.gewaehlt).map((n) => n.nummer),
        anrufbeantworter: entwurf.anrufbeantworter.filter((ab) => ab.gewaehlt).map(({ index, name }) => ({ index, name: name.trim() })),
        aufbewahrungAnrufeMonate: Number(entwurf.monateAnrufe),
        aufbewahrungSprachnachrichtenMonate: Number(entwurf.monateNachrichten),
    };
}

/** Gleich, wenn dasselbe gespeichert würde. */
export const gleicherEntwurf = (a: FritzboxEntwurf, b: FritzboxEntwurf) => JSON.stringify(fuerServer(a)) === JSON.stringify(fuerServer(b));

export const istGeaendert = (entwurf: FritzboxEntwurf, stand: TelefonEinstellungen) => !gleicherEntwurf(entwurf, entwurfAus(stand));
