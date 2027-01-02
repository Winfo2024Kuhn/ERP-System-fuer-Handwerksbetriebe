/** Aufrufe von `/api/werkstoffzeugnisse`. Fehler kommen als `Error` mit dem Satz des Servers. */
import { apiAnfrage, apiJson, KEINE_VERBINDUNG, leseFehlermeldung } from '../../lib/apiFehler';
import { ladeDateiHerunter } from '../../lib/dateiDownload';
import { holeSeite, SeitenFehler, seitenAdresse } from '../../lib/holeSeite';
import type { ListenSeite } from '../../hooks/useNachladeListe';
import type { AufteilungAnfrage, MaterialAnfrage, OffenerVorschlag, PositionOhneZeugnis, PositionRef, ProjektZeugnis, Suchtreffer, Teil, Zeile, Zeugnis } from './zeugnisTypen';

const BASIS = '/api/werkstoffzeugnisse';
const JSON_KOPF = { 'Content-Type': 'application/json' };
const SEITE_PROJEKT = 50;
const SEITE_LISTE = 25;
const SEITE_SUCHE = 20;
/** Grenzen der Suche beim Server. */
export const SUCHE_AB = 2;
export const SUCHE_BIS = 200;

export interface ProjektZeugnisse {
    zeugnisse: ListenSeite<ProjektZeugnis>;
    offeneVorschlaege: number;
    /** Neu ausgelesene Rechnungen des Projekts, deren Aufteilung noch zu speichern ist. */
    rechnungenNeuAufteilen?: number;
    /** `null` = kein Recht auf Rechnungen, dann gibt es diese Ansicht nicht. */
    positionenOhneZeugnis: number | null;
    darfBearbeiten: boolean;
}

/** Zeugnisse eines Projekts; `null` ohne Recht (dann gibt es den Bereich nicht). */
export async function ladeProjektZeugnisse(projektId: number, seite: number, signal: AbortSignal): Promise<ProjektZeugnisse | null> {
    const ersatz = 'Die Werkstoffzeugnisse konnten nicht geladen werden.';
    const res = await fetch(seitenAdresse(`${BASIS}/projekt/${projektId}`, {}, seite, SEITE_PROJEKT), { signal }).catch((err: unknown) => {
        if (signal.aborted) throw err;
        throw new SeitenFehler(KEINE_VERBINDUNG, 0);
    });
    if (res.status === 403) return null;
    if (!res.ok) throw new SeitenFehler(await leseFehlermeldung(res, ersatz), res.status);
    const daten = await res.json().catch(() => null) as ProjektZeugnisse | null;
    if (!Array.isArray(daten?.zeugnisse?.eintraege)) throw new SeitenFehler(ersatz, res.status);
    return daten;
}

export const ladeOffene = (projektId: number, seite: number, signal: AbortSignal) =>
    holeSeite<OffenerVorschlag>(seitenAdresse(`${BASIS}/projekt/${projektId}/offen`, {}, seite, SEITE_LISTE), 'Die Vorschläge konnten nicht geladen werden.', signal);

export const ladeOhneZeugnis = (projektId: number, seite: number, signal: AbortSignal) =>
    holeSeite<PositionOhneZeugnis>(seitenAdresse(`${BASIS}/projekt/${projektId}/ohne-zeugnis`, {}, seite, SEITE_LISTE), 'Die Positionen ohne Zeugnis konnten nicht geladen werden.', signal);

export const sucheZeugnisse = (q: string, projektId: number, seite: number, signal: AbortSignal) =>
    holeSeite<Suchtreffer>(seitenAdresse(`${BASIS}/suche`, { q, projektId }, seite, SEITE_SUCHE), 'Die Suche hat nicht geklappt.', signal);

export const fuegeTeilZumProjektHinzu = (projektId: number, teilId: number) =>
    apiAnfrage(`${BASIS}/projekt/${projektId}/teile`, { method: 'POST', headers: JSON_KOPF, body: JSON.stringify({ teilId }) }, 'Das Zeugnis konnte nicht hinzugefügt werden.');

export const entferneTeilVomProjekt = (projektId: number, teilId: number) =>
    apiAnfrage(`${BASIS}/projekt/${projektId}/teile/${teilId}`, { method: 'DELETE' }, 'Das Zeugnis konnte nicht entfernt werden.');

export const ladeAlleAlsPdf = (projektId: number) =>
    ladeDateiHerunter(`${BASIS}/projekt/${projektId}/pdf`, 'Zeugnisse.pdf', 'Die Zeugnisse konnten nicht zusammengestellt werden.');

export const ladeZeugnis = (dokumentId: number, signal?: AbortSignal) =>
    apiJson<Zeugnis>(`${BASIS}/${dokumentId}`, { signal }, 'Das Werkstoffzeugnis konnte nicht geladen werden.');

export const ladePositionen = (zeileId: number, suche: string, seite: number, signal: AbortSignal) =>
    holeSeite<PositionRef>(seitenAdresse(`${BASIS}/zeilen/${zeileId}/positionen`, { suche }, seite, SEITE_LISTE), 'Die Positionen konnten nicht geladen werden.', signal);

/** Entscheidung von Hand; eine leere Liste heißt „gehört zu keiner Position“. */
export const speichereZuordnung = (zeileId: number, positionIds: number[]) =>
    apiJson<Zeile>(`${BASIS}/zeilen/${zeileId}/zuordnung`, { method: 'PUT', headers: JSON_KOPF, body: JSON.stringify({ positionIds }) }, 'Die Zuordnung konnte nicht gespeichert werden.');

/** Nimmt die Entscheidung von Hand zurück, das Programm ordnet wieder selbst zu. */
export const ordneAutomatischZu = (zeileId: number) =>
    apiJson<Zeile>(`${BASIS}/zeilen/${zeileId}/zuordnung`, { method: 'DELETE' }, 'Die Zuordnung konnte nicht zurückgesetzt werden.');

/** Neues Material in einem Teil oder eine von Hand eingetragene Zeile. */
export interface MaterialZiel {
    teil: Teil;
    /** `null` = neu eintragen. */
    zeile: Zeile | null;
}

export const speichereMaterial = ({ teil, zeile }: MaterialZiel, material: MaterialAnfrage) => {
    const [method, url] = zeile ? ['PUT', `${BASIS}/zeilen/${zeile.id}`] : ['POST', `${BASIS}/teile/${teil.id}/zeilen`];
    return apiJson<Zeile>(url, { method, headers: JSON_KOPF, body: JSON.stringify(material) }, 'Das Material konnte nicht gespeichert werden.');
};

export const loescheMaterial = (zeileId: number) =>
    apiAnfrage(`${BASIS}/zeilen/${zeileId}`, { method: 'DELETE' }, 'Das Material konnte nicht gelöscht werden.');

const AUFTEILUNG_KONFLIKT = 'Das Zeugnis wurde inzwischen geändert. Deine Eingaben stehen noch da. Prüf sie und speichere noch einmal, oder verwirf sie und mach mit dem neuen Stand weiter.';

/** Speichert die Aufteilung. `konflikt` ist der Satz des Servers bei 409 (veraltet, nicht aufteilbar oder wird gerade gelesen). */
export async function speichereAufteilung(dokumentId: number, anfrage: AufteilungAnfrage): Promise<{ zeugnis: Zeugnis } | { konflikt: string }> {
    const res = await fetch(`${BASIS}/${dokumentId}/aufteilung`, { method: 'PUT', headers: JSON_KOPF, body: JSON.stringify(anfrage) })
        .catch(() => { throw new Error(KEINE_VERBINDUNG); });
    if (res.status === 409) return { konflikt: await leseFehlermeldung(res, AUFTEILUNG_KONFLIKT) };
    if (!res.ok) throw new Error(await leseFehlermeldung(res, 'Die Aufteilung konnte nicht gespeichert werden.'));
    return { zeugnis: await res.json() as Zeugnis };
}
