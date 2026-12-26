import type { ListenSeite } from '../../hooks/useNachladeListe';
import { apiJson } from '../../lib/apiFehler';
import { holeSeite, seitenAdresse } from '../../lib/holeSeite';
import type { VorjahresRest } from '../../lib/urlaubstage';

/** Eigener Urlaub. Um wen es geht, weiß der Server aus der Anmeldung, nie aus einem Parameter. */

const BASIS = '/api/mein-urlaub';
const SEITENGROESSE = 25;

export type AntragTyp = 'URLAUB' | 'ZEITAUSGLEICH' | 'FORTBILDUNG' | 'KRANKHEIT';
export type AntragStatus = 'OFFEN' | 'GENEHMIGT' | 'ABGELEHNT' | 'STORNIERT';

export interface MeinUrlaub extends VorjahresRest {
    mitarbeiterZugeordnet: boolean;
    jahr: number;
    /** `null` ohne Mitarbeiter und bei der Geschäftsführung (kein Kontingent). */
    verbleibend: number | null;
}

/**
 * Wie sich der Antrag zurückziehen lässt: sofort, nur mit Zustimmung eines Admins oder schon
 * beantragt. `null` = gar nicht (abgelehnt oder storniert).
 */
export type Rueckzug = 'SOFORT' | 'MIT_GENEHMIGUNG' | 'BEANTRAGT';

export interface MeinAntrag {
    id: number;
    typ: AntragTyp;
    von: string;
    bis: string;
    status: AntragStatus;
    bemerkung: string | null;
    rueckzug: Rueckzug | null;
    abwesenheitVorschlagen: boolean;
}

export interface UrlaubsVorschau {
    arbeitstage: number;
    /** Resturlaub vor diesem Antrag; `null` ohne Kontingent. */
    verbleibend: number | null;
    reicht: boolean;
}

export interface AntragEingabe {
    typ: AntragTyp;
    von: string;
    bis: string;
    bemerkung: string;
}

export const ladeMeinUrlaub = (signal?: AbortSignal) => apiJson<MeinUrlaub>(BASIS, { signal }, 'Resturlaub konnte nicht geladen werden.');

export const ladeMeineAntraege = (status: AntragStatus | null, seite: number, signal?: AbortSignal): Promise<ListenSeite<MeinAntrag>> =>
    holeSeite(seitenAdresse(`${BASIS}/antraege`, { status }, seite, SEITENGROESSE), 'Deine Anträge konnten nicht geladen werden.', signal);

export const ladeVorschau = (von: string, bis: string, signal?: AbortSignal) =>
    apiJson<UrlaubsVorschau>(`${BASIS}/vorschau?von=${encodeURIComponent(von)}&bis=${encodeURIComponent(bis)}`, { signal }, 'Die Urlaubstage konnten nicht berechnet werden.');

export const stelleAntrag = ({ bemerkung, ...rest }: AntragEingabe) =>
    apiJson<MeinAntrag>(`${BASIS}/antraege`, {
        method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify({ ...rest, bemerkung: bemerkung.trim() || null }),
    }, 'Der Antrag konnte nicht gestellt werden.');

export const zieheZurueck = (id: number) =>
    apiJson<MeinAntrag>(`${BASIS}/antraege/${encodeURIComponent(id)}/zurueckziehen`, { method: 'POST' }, 'Der Antrag konnte nicht zurückgezogen werden.');
