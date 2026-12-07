import type { ListenSeite } from '../../hooks/useNachladeListe';
import { apiJson } from '../../lib/apiFehler';
import { holeSeite, seitenAdresse } from '../../lib/holeSeite';
import type { Beleg } from '../../types';

const BASIS = '/api/buchhaltung/belege';

/** So viele Belege kommen je Seite. */
export const BELEGE_SEITENGROESSE = 50;

/** Längste Suche, die der Server annimmt. */
export const BELEG_SUCHE_MAX = 100;

/** `eingang` = zu prüfen (NEU), `alle` = alles außer Verworfenem. Andere Ansichten lehnt der Server mit 400 ab. */
export type BelegAnsicht = 'eingang' | 'alle';

export function ladeBelegSeite(ansicht: BelegAnsicht, suche: string, seite: number, signal?: AbortSignal): Promise<ListenSeite<Beleg>> {
    return holeSeite<Beleg>(seitenAdresse(BASIS, { ansicht, suche }, seite, BELEGE_SEITENGROESSE),
        'Die Belege konnten nicht geladen werden.', signal);
}

/** Zahl der Belege im Eingang (zu prüfen) für die Zahl am Reiter. */
export async function ladeEingangAnzahl(signal?: AbortSignal): Promise<number> {
    const daten = await apiJson<{ anzahl?: unknown }>(`${BASIS}/anzahl-eingang`, { signal }, 'Die Zahl der offenen Belege konnte nicht geladen werden.');
    return typeof daten?.anzahl === 'number' ? daten.anzahl : 0;
}

/** Ein Beleg mit allen Angaben, z. B. zum Öffnen aus dem Kassenbuch oder über `?belegId=`. */
export function ladeBeleg(id: number, signal?: AbortSignal): Promise<Beleg> {
    return apiJson<Beleg>(`${BASIS}/${encodeURIComponent(String(id))}`, { signal }, 'Der Beleg konnte nicht geöffnet werden.');
}
