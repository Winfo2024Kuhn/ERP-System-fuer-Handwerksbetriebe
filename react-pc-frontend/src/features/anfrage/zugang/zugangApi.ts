import { apiJson } from '../../../lib/apiFehler';

/** Eine E-Mail-Adresse der Anfrage und ob ihr Zugang gerade frei ist. */
export interface ZugangAdresse {
    email: string;
    frei: boolean;
    /** ISO-Datum, `null` solange nicht frei. */
    gueltigBis: string | null;
    /** Zeitpunkt mit Zeitzone, zu dem die Mail mit der Anleitung rausgeht; `null` = keine Mail wartet. */
    mailGeplantUm: string | null;
}

export interface AnfrageZugang {
    /** `false`: nicht eingerichtet oder die Anfrage passt nicht dazu. Dann ist nichts zu sehen. */
    sichtbar: boolean;
    /** Wort des Betriebs für den Zugang, z. B. „Demo“. Steht nie fest im Code. */
    bezeichnung: string | null;
    /** Satz für den Nutzer, wenn der Freigabe-Dienst nicht antwortet. */
    stoerung: string | null;
    zugaenge: ZugangAdresse[];
    /** Nur nach dem Freigeben: ging die Mail sofort raus? `null` = keine sofort verschickt, evtl. wartet sie (`mailGeplantUm`). */
    mailVerschickt: boolean | null;
}

const pfad = (anfrageId: number) => `/api/anfragen/${encodeURIComponent(anfrageId)}/zugang`;

const schicke = (url: string, email: string, ersatz: string) => apiJson<AnfrageZugang>(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ email }),
}, ersatz);

export const ladeZugang = (anfrageId: number) =>
    apiJson<AnfrageZugang>(pfad(anfrageId), undefined, 'Der Zugang konnte nicht geladen werden.');

/** Freigeben und Verlängern sind derselbe Aufruf; bis wann der Zugang gilt, bestimmt der Dienst. */
export const gibZugangFrei = (anfrageId: number, email: string, ersatz: string) =>
    schicke(pfad(anfrageId), email, ersatz);

export const entzieheZugang = (anfrageId: number, email: string, ersatz: string) =>
    schicke(`${pfad(anfrageId)}/entziehen`, email, ersatz);
