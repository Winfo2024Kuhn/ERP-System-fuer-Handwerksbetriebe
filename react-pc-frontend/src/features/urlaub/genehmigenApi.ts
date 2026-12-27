import type { ListenSeite } from '../../hooks/useNachladeListe';
import { holeSeite, seitenAdresse } from '../../lib/holeSeite';
import type { AntragStatus, AntragTyp } from './meinUrlaubApi';

/** Anträge aller Mitarbeiter. Der Server gibt sie nur Admins. */

const BASIS = '/api/urlaub/antraege';
const SEITENGROESSE = 25;

export interface Urlaubsantrag {
    id: number;
    mitarbeiterId: number;
    mitarbeiterName: string;
    jahresUrlaub: number | null;
    typ: AntragTyp;
    von: string;
    bis: string;
    bemerkung: string | null;
    status: AntragStatus;
    /** Genehmigt, aber der Mitarbeiter möchte zurückziehen. Entschieden wird das oben bei den Anfragen. */
    rueckzugBeantragt: boolean;
    /** Nur bei offenen Krankheitsanträgen über 0: Dann braucht das Genehmigen die Antwort, ob ein Attest vorliegt. */
    urlaubstageImZeitraum: number;
}

/** Ein genehmigter Antrag, den der Mitarbeiter zurückziehen möchte. Bis zur Entscheidung bleibt er genehmigt. */
export interface Rueckzugsanfrage {
    id: number;
    mitarbeiterId: number;
    mitarbeiterName: string;
    typ: AntragTyp;
    von: string;
    bis: string;
    bemerkung: string | null;
    rueckzugBeantragtAm: string;
    schonBegonnen: boolean;
}

export type Entscheidung = 'approve' | 'reject' | 'storno' | 'rueckzug/genehmigen' | 'rueckzug/ablehnen';

export const ladeAntraege = (status: AntragStatus, seite: number, signal?: AbortSignal): Promise<ListenSeite<Urlaubsantrag>> =>
    holeSeite(seitenAdresse(`${BASIS}/seite`, { status }, seite, SEITENGROESSE), 'Die Anträge konnten nicht geladen werden.', signal);

export const ladeRueckzuege = (seite: number, signal?: AbortSignal): Promise<ListenSeite<Rueckzugsanfrage>> =>
    holeSeite(seitenAdresse(`${BASIS}/rueckzuege`, {}, seite, SEITENGROESSE), 'Die Anfragen zum Zurückziehen konnten nicht geladen werden.', signal);

/** `urlaubZurueck` nur beim Genehmigen von Krankheit im Urlaub: `true`, wenn ein Attest vorliegt. */
export const entscheidungUrl = (id: number, entscheidung: Entscheidung, urlaubZurueck?: boolean) =>
    `${BASIS}/${encodeURIComponent(id)}/${entscheidung}${urlaubZurueck === undefined ? '' : `?urlaubZurueck=${urlaubZurueck}`}`;
