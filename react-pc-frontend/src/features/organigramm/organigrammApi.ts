import type { ListenSeite } from '../../hooks/useNachladeListe';
import { fehlerText, KEINE_VERBINDUNG, leseFehlermeldung } from '../../lib/apiFehler';
import { holeSeite, seitenAdresse } from '../../lib/holeSeite';
import { zumSpeichern } from './karten';
import type { BekannteIds, Organigramm, OrganigrammBausteine, OrganigrammInhalt, OrganigrammStand, OrganigrammStandZeile } from './typen';

const PFAD = '/api/organigramm';
export const STAENDE_SEITE = 25;

/** Fehler mit Satz für den Nutzer, dazu Status und `code` des Servers, damit sich 409er unterscheiden lassen. */
export class OrganigrammFehler extends Error {
  readonly status: number;
  readonly code: string | null;
  constructor(message: string, status: number, code: string | null = null) {
    super(message);
    this.name = 'OrganigrammFehler';
    this.status = status;
    this.code = code;
  }
}

/** Jemand hat inzwischen gespeichert. `BELEGT` gehört nicht dazu: Da hilft es, noch einmal zu speichern. */
export const istVeraltet = (err: unknown): err is OrganigrammFehler => err instanceof OrganigrammFehler && err.status === 409 && err.code !== 'BELEGT';

async function leseCode(res: Response): Promise<string | null> {
  const daten = await res.json().catch(() => null) as { code?: unknown } | null;
  return typeof daten?.code === 'string' ? daten.code : null;
}

async function rufe(url: string, init: RequestInit | undefined, ersatz: string): Promise<Response> {
  let res: Response;
  try {
    res = await fetch(url, init);
  } catch (err) {
    if (err instanceof DOMException && err.name === 'AbortError') throw err;
    throw new OrganigrammFehler(KEINE_VERBINDUNG, 0);
  }
  if (!res.ok) {
    const code = await leseCode(res.clone());
    throw new OrganigrammFehler(await leseFehlermeldung(res, ersatz), res.status, code);
  }
  return res;
}

async function rufeJson<T>(url: string, init: RequestInit | undefined, ersatz: string): Promise<T> {
  return await (await rufe(url, init, ersatz)).json() as T;
}

const mitBody = (method: string, daten: unknown): RequestInit => ({
  method, headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(daten),
});

export const ladeOrganigramm = (signal?: AbortSignal) =>
  rufeJson<Organigramm>(PFAD, { signal }, 'Das Organigramm konnte nicht geladen werden.');

const ladeBausteine = (signal?: AbortSignal) =>
  rufeJson<OrganigrammBausteine>(`${PFAD}/bausteine`, { signal }, 'Mitarbeiter und Abteilungen konnten nicht geladen werden.');

/**
 * Erst die Bausteine, dann das Organigramm: Wer dazwischen angelegt wird, steht so schon in den offenen Änderungen,
 * fehlt aber noch in den Bausteinen. Andersherum gälte er beim nächsten Speichern ungemeldet als gesehen.
 */
export async function ladeMitBausteinen(signal?: AbortSignal): Promise<{ organigramm: Organigramm; bausteine: OrganigrammBausteine }> {
  const bausteine = await ladeBausteine(signal);
  return { bausteine, organigramm: await ladeOrganigramm(signal) };
}

export const speichereOrganigramm = (version: number, inhalt: OrganigrammInhalt, bekannt: BekannteIds) =>
  rufeJson<Organigramm>(PFAD, mitBody('PUT', { version, inhalt: zumSpeichern(inhalt), bekannt }), 'Das Organigramm konnte nicht gespeichert werden.');

/** PDF des gespeicherten Blatts, eines Stands oder, mit `inhalt`, des noch ungespeicherten Blatts. */
export async function ladeOrganigrammPdf(quelle: { inhalt: OrganigrammInhalt } | { stand: number } | 'gespeichert'): Promise<Blob> {
  const ersatz = 'Das PDF konnte nicht erstellt werden.';
  const res = quelle === 'gespeichert' ? await rufe(`${PFAD}/pdf`, undefined, ersatz)
    : 'stand' in quelle ? await rufe(`${PFAD}/staende/${encodeURIComponent(quelle.stand)}/pdf`, undefined, ersatz)
      : await rufe(`${PFAD}/pdf`, mitBody('POST', zumSpeichern(quelle.inhalt)), ersatz);
  return res.blob();
}

export const ladeStaende = (seite: number, signal?: AbortSignal): Promise<ListenSeite<OrganigrammStandZeile>> =>
  holeSeite<OrganigrammStandZeile>(seitenAdresse(`${PFAD}/staende`, {}, seite, STAENDE_SEITE), 'Die Stände konnten nicht geladen werden.', signal);

export const ladeStand = (id: number, signal?: AbortSignal) =>
  rufeJson<OrganigrammStand>(`${PFAD}/staende/${encodeURIComponent(id)}`, { signal }, 'Der Stand konnte nicht geladen werden.');

export const halteStandFest = (notiz: string) =>
  rufeJson<OrganigrammStandZeile>(`${PFAD}/staende`, mitBody('POST', { notiz: notiz.trim() }), 'Der Stand konnte nicht festgehalten werden.');

export const stelleStandWiederHer = (id: number, version: number, bekannt: BekannteIds) =>
  rufeJson<Organigramm>(`${PFAD}/staende/${encodeURIComponent(id)}/wiederherstellen`, mitBody('POST', { version, bekannt }), 'Der Stand konnte nicht wiederhergestellt werden.');

/**
 * Speichert über den Stand eines anderen hinweg. Der wird vorher festgehalten; klappt das nicht, wird nichts gespeichert.
 * `gesichert` merkt sich die schon festgehaltene Version, damit weitere Versuche nicht jedes Mal denselben Stand ablegen.
 */
export async function ueberschreibeOrganigramm(inhalt: OrganigrammInhalt, bekannt: BekannteIds, gesichert: { version: number | null }): Promise<Organigramm> {
  const { version } = await ladeOrganigramm();
  if (gesichert.version !== version) {
    try {
      await halteStandFest('Vor dem Überschreiben');
    } catch (err) {
      // Eigener Fehler ohne 409, sonst sähe es nach einem neuen Konflikt aus.
      throw new Error(`Nicht gespeichert, weil sich der andere Stand nicht festhalten ließ. ${fehlerText(err, '')}`.trim(), { cause: err });
    }
    gesichert.version = version;
  }
  return speichereOrganigramm(version, inhalt, bekannt);
}
