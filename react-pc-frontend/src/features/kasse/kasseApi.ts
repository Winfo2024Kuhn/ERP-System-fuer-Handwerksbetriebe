import type { Beleg, BelegAnhang, KasseEinstellung, Kassenbuch } from '../../types';
import { alsJson, kasseJson } from './anfrage';
import type { AbschlussVorschau, FehlbetragQuelle, GehaltErgebnis, KasseUebersicht, OffeneAusgangsrechnung } from './kasseTypen';
import { monatsGrenzen, type Monat } from './monat';

/** Alle Zugriffe der Seite „Kasse“ an einer Stelle. */

const BASIS = '/api/buchhaltung';
const jahrUndMonat = (monat: Monat) => ({ jahr: Number(monat.slice(0, 4)), monat: Number(monat.slice(5)) });

export const ladeUebersicht = (signal?: AbortSignal) =>
    kasseJson<KasseUebersicht>(`${BASIS}/kasse/uebersicht`, { signal }, 'Die Kasse konnte nicht geladen werden.');

export function ladeKassenbuch(monat: Monat, signal?: AbortSignal) {
    return kasseJson<Kassenbuch>(`${BASIS}/kassenbuch?${new URLSearchParams(monatsGrenzen(monat))}`, { signal }, 'Das Kassenbuch konnte nicht geladen werden.');
}

export const ladeKassenstand = (signal?: AbortSignal) =>
    kasseJson<{ saldo: number; mindestbestand: number }>(`${BASIS}/kasse/saldo`, { signal }, 'Der Kassenstand konnte nicht geladen werden.');

export type BuchungsArt = 'GELD_EINGENOMMEN' | 'GELD_AUSGEGEBEN' | 'VON_BANK_GEHOLT' | 'ZUR_BANK_GEBRACHT' | 'EIGENES_GELD_EINGELEGT' | 'GELD_PRIVAT_ENTNOMMEN';

export interface BuchungsAnfrage {
    art: BuchungsArt;
    belegDatum: string;
    betragBrutto: number;
    mwstSatz?: number | null;
    gegenpartei?: string | null;
    beschreibung?: string | null;
    sachkontoId?: number | null;
    ausgangsrechnungId?: number | null;
    /** Der Betrieb verlangt den Rest der Rechnung nicht mehr; nötig, wenn ihn kein Skonto deckt. */
    restErlassen?: boolean;
    keinBelegVorhanden?: boolean;
    grundOhneBeleg?: string | null;
    projektId?: number;
    kostenstelleId?: number;
}

export function bucheBargeld(anfrage: BuchungsAnfrage, datei: File | null = null) {
    const daten = new FormData();
    daten.append('daten', new Blob([JSON.stringify(anfrage)], { type: 'application/json' }));
    if (datei) daten.append('datei', datei);
    return kasseJson<Beleg>(`${BASIS}/kassenbuch/buchungen`, { method: 'POST', body: daten }, 'Die Buchung konnte nicht gespeichert werden.');
}

export const ladeOffeneRechnungen = (signal?: AbortSignal) =>
    kasseJson<OffeneAusgangsrechnung[]>(`${BASIS}/kassenbuch/offene-ausgangsrechnungen`, { signal }, 'Die offenen Rechnungen konnten nicht geladen werden.');

export const uebergibGehalt = (monat: Monat, datum: string, fehlbetragQuelle: FehlbetragQuelle | null) =>
    kasseJson<GehaltErgebnis>(`${BASIS}/kasse/ehegattengehalt/uebergabe`, alsJson('POST', { monat, datum, fehlbetragQuelle }), 'Das Gehalt konnte nicht eingetragen werden.');

export const ueberweiseGehalt = (monat: Monat, datum: string) =>
    kasseJson<{ monat: Monat; datum: string }>(`${BASIS}/kasse/ehegattengehalt/ueberweisung`, alsJson('POST', { monat, datum }), 'Das Gehalt konnte nicht eingetragen werden.');

export function haengeAn(belegId: number, datei: File) {
    const daten = new FormData();
    daten.append('datei', datei);
    return kasseJson<BelegAnhang>(`${BASIS}/belege/${belegId}/anhaenge`, { method: 'POST', body: daten }, 'Die Datei konnte nicht angehängt werden.');
}

export const ladeEinstellung = (signal?: AbortSignal) =>
    kasseJson<KasseEinstellung>(`${BASIS}/kasse/einstellung`, { signal }, 'Die Kassen-Einstellungen konnten nicht geladen werden.');

export const ladeVorschau = (monat: Monat, signal?: AbortSignal) =>
    kasseJson<AbschlussVorschau>(`${BASIS}/kassenbuch/abschluss/vorschau?${new URLSearchParams(Object.entries(jahrUndMonat(monat)).map(([k, v]) => [k, String(v)]))}`, { signal }, 'Der Monat konnte nicht geprüft werden.');

export const schliesseMonatAb = (monat: Monat, bemerkung: string) =>
    kasseJson<unknown>(`${BASIS}/kassenbuch/abschluss`, alsJson('POST', { ...jahrUndMonat(monat), bemerkung: bemerkung.trim() || null }), 'Der Monat konnte nicht abgeschlossen werden.');

export const ladeErwartet = (stichtag: string, signal?: AbortSignal) =>
    kasseJson<{ stichtag: string; rechnerischerBestand: number }>(`${BASIS}/kassenbuch/zaehlungen/erwartet?stichtag=${encodeURIComponent(stichtag)}`, { signal }, 'Der Kassenstand konnte nicht geladen werden.');

export const speichereZaehlung = (zaehlung: { stichtag: string; stueckelung: Record<string, number>; bemerkung: string | null; differenzBuchen: boolean }) =>
    kasseJson<unknown>(`${BASIS}/kassenbuch/zaehlungen`, alsJson('POST', zaehlung), 'Die Zählung konnte nicht gespeichert werden.');

export const speichereEinstellung = (einstellung: Record<string, unknown>) =>
    kasseJson<unknown>(`${BASIS}/kasse/einstellung`, alsJson('PUT', einstellung), 'Die Kassen-Einstellungen konnten nicht gespeichert werden.');
