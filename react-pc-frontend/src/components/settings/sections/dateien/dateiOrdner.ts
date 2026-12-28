import { apiAnfrage, apiJson } from '../../../../lib/apiFehler';
import type { ThemenGruppe } from '../../../themen/themen';

const PFAD = '/api/settings/datei-ordner';

export interface DateiOrdner {
    pfad: string;
    networkUrl: string;
    /** Adresse der Ordner-Freigabe aus dem ERP-Paket, `null` ohne. */
    containerFreigabe: string | null;
    /** Der Ordner auf dem Server, auf den die Freigabe zeigt. Nur dann passen die Links zu den Dateien. */
    containerFreigabePfad: string | null;
    /** Läuft das Programm auf einem Windows-Rechner? Nur dort helfen Windows-Freigabe und Laufwerke. */
    windowsServer: boolean;
}

/** Ältere Server kennen die Felder nicht – fehlt eines oder ist es leer, gilt es als nicht vorhanden. */
function alsText(wert: unknown): string | null {
    return typeof wert === 'string' && wert.trim() ? wert.trim() : null;
}

/** Netzwerk-Adressen unter Windows unterscheiden nicht zwischen Groß- und Kleinschreibung. */
export function gleicheAdresse(a: string, b: string): boolean {
    return a.trim().toLowerCase() === b.trim().toLowerCase();
}

/** Ordner auf dem Server: Groß-/Kleinschreibung zählt, ein Schrägstrich am Ende nicht. */
function ohneSchraegstrichAmEnde(pfad: string): string {
    let ende = pfad.length;
    while (ende > 0 && (pfad[ende - 1] === '/' || pfad[ende - 1] === '\\')) ende--;
    return pfad.slice(0, ende);
}

function gleicherOrdner(a: string, b: string): boolean {
    return ohneSchraegstrichAmEnde(a.trim()) === ohneSchraegstrichAmEnde(b.trim());
}

export function leseDateiOrdner(daten: Partial<Record<keyof DateiOrdner, unknown>> | null): DateiOrdner {
    const containerFreigabe = alsText(daten?.containerFreigabe);
    return {
        pfad: typeof daten?.pfad === 'string' ? daten.pfad : '',
        networkUrl: typeof daten?.networkUrl === 'string' ? daten.networkUrl : '',
        containerFreigabe,
        containerFreigabePfad: containerFreigabe ? alsText(daten?.containerFreigabePfad) : null,
        // Ältere Server melden es nicht: dann gilt wie bisher Windows.
        windowsServer: daten?.windowsServer !== false,
    };
}

export const ladeDateiOrdner = (signal: AbortSignal): Promise<DateiOrdner> =>
    apiJson<Parameters<typeof leseDateiOrdner>[0]>(PFAD, { signal }, 'Datei-Ordner konnte nicht geladen werden.').then(leseDateiOrdner);

export async function speichereDateiOrdner(ordner: DateiOrdner): Promise<DateiOrdner> {
    const { pfad, networkUrl } = ordner;
    await apiAnfrage(PFAD, {
        method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ pfad, networkUrl }),
    }, 'Datei-Ordner konnte nicht gespeichert werden.');
    // Der Server schneidet Leerzeichen am Rand ab.
    return { ...ordner, pfad: pfad.trim(), networkUrl: networkUrl.trim() };
}

/** Gibt die Freigabe einen anderen Ordner frei als den, in dem das Programm ablegt? */
export function abweichenderOrdner({ pfad, containerFreigabePfad }: DateiOrdner): { freigegeben: string; programm: string } | null {
    return containerFreigabePfad && pfad.trim() && !gleicherOrdner(pfad, containerFreigabePfad)
        ? { freigegeben: containerFreigabePfad, programm: pfad.trim() }
        : null;
}

/** Nur Netzwerk-Adressen wie `\\\\server\\zeichnungen` taugen für das Hilfsprogramm. */
export const istNetzwerkAdresse = (adresse: string): boolean => adresse.trim().startsWith('\\\\');

/** Themen des Reiters „Dateien“. `gespeichert` ist der Stand auf dem Server, nicht der Entwurf. */
export function dateiThemen(gespeichert: DateiOrdner | null, ungespeichert: boolean): ThemenGruppe[] {
    return [{
        eintraege: [
            {
                id: 'ablageort',
                label: 'Ablageort',
                stand: gespeichert ? gespeichert.pfad.trim() || 'kein Ordner eingetragen' : undefined,
                kennzeichen: ungespeichert ? { art: 'punkt', text: 'Ungespeicherte Änderungen' } : undefined,
            },
            {
                id: 'oeffnen',
                label: 'Dateien am PC öffnen',
                stand: gespeichert ? (istNetzwerkAdresse(gespeichert.networkUrl) ? 'Hilfsprogramm kann eingerichtet werden' : 'erst Netzwerk-Adresse eintragen') : undefined,
            },
        ],
    }];
}
