import type { VorjahresRest } from '../../lib/urlaubstage';

/** Stundenkonto und Resturlaub eines Mitarbeiters in einem Jahr. */
export interface JahresSaldo {
    urlaub: {
        jahresanspruch: number;
        genommen: number;
        geplant: number;
        verbleibend: number;
        /** Resturlaub aus dem Vorjahr, der in dieses Jahr übertragen wurde. */
        uebertragVorjahr?: number;
        /** Herkunft des Anspruchs (Eintrittsjahr, gesetzlicher Mindesturlaub). */
        anspruchArt?: string | null;
        eintrittsdatum?: string | null;
    } & VorjahresRest;
    gesamt: {
        istStunden: number;
        sollStunden: number;
        saldo: number;
    };
    /** Nur im Browser: für wen und welches Jahr geladen. */
    mitarbeiterId: number;
    jahr: number;
}

export function istVollstaendigerJahresSaldo(data: unknown): data is { gesamt: object; urlaub: object } {
    const saldo = data as { gesamt?: unknown; urlaub?: unknown } | null;
    return !!saldo && typeof saldo.gesamt === 'object' && saldo.gesamt !== null
        && typeof saldo.urlaub === 'object' && saldo.urlaub !== null;
}
