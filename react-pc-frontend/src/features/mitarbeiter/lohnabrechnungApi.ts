/** Schreibende Aufrufe rund um Lohnabrechnungen (Nachtragen, Bearbeiten, KI-Vorschlag, „Kein Lohn“) und das Recht, Löhne zu sehen. */
import { apiAnfrage, apiJson } from '../../lib/apiFehler';
import { bruttolohnFuerApi } from './lohnNachtragen';
import type { LohnFassung } from './mitarbeiterTypen';

const BASIS = '/api/lohnabrechnungen';

export interface LohnMonat {
    mitarbeiterId: number;
    jahr: number;
    monat: number;
}

/** Bruttolohn und optional eine PDF; `seiten` (z. B. „3-4“) zählt nur mit PDF. Leer heißt „ganze PDF“ und geht nur bei einer einseitigen PDF. */
export interface LohnWerte {
    bruttolohn: number;
    datei: File | null;
    seiten?: string;
}

export type Nachtrag = LohnMonat & LohnWerte;

/** Antwort von `POST /api/lohnabrechnungen/vorschlag`; speichert nichts. */
export interface LohnVorschlag {
    kiVerfuegbar: boolean;
    seitenGesamt: number | null;
    seiten: string | null;
    bruttolohn: number | null;
    monat: number | null;
    jahr: number | null;
    gefundenerName: string | null;
    hinweis: string | null;
}

function lohnFormular(w: LohnWerte): FormData {
    const form = new FormData();
    form.append('bruttolohn', bruttolohnFuerApi(w.bruttolohn));
    if (w.datei) {
        form.append('datei', w.datei);
        if (w.seiten?.trim()) form.append('seiten', w.seiten.trim());
    }
    return form;
}

export async function trageLohnabrechnungNach(n: Nachtrag): Promise<void> {
    const form = lohnFormular(n);
    form.append('mitarbeiterId', String(n.mitarbeiterId));
    form.append('jahr', String(n.jahr));
    form.append('monat', String(n.monat));
    await apiAnfrage(BASIS, { method: 'POST', body: form }, 'Die Lohnabrechnung konnte nicht gespeichert werden.');
}

/** Bruttolohn ändern, PDF optional ersetzen. Mitarbeiter, Monat und Jahr bleiben. */
export async function aendereLohnabrechnung(id: number, w: LohnWerte): Promise<void> {
    await apiAnfrage(`${BASIS}/${encodeURIComponent(String(id))}`, { method: 'PUT', body: lohnFormular(w) },
        'Die Lohnabrechnung konnte nicht gespeichert werden.');
}

/** Lässt die KI Seiten und Bruttolohn des Mitarbeiters in der PDF suchen. */
export async function ladeLohnVorschlag(a: LohnMonat & { datei: File }, signal?: AbortSignal): Promise<LohnVorschlag> {
    const form = new FormData();
    form.append('datei', a.datei);
    form.append('mitarbeiterId', String(a.mitarbeiterId));
    form.append('jahr', String(a.jahr));
    form.append('monat', String(a.monat));
    return apiJson<LohnVorschlag>(`${BASIS}/vorschlag`, { method: 'POST', body: form, signal },
        'Die KI konnte die PDF gerade nicht auslesen.');
}

/** Frühere Fassungen einer Lohnabrechnung, neueste zuerst. */
export async function ladeLohnFassungen(id: number, signal?: AbortSignal): Promise<LohnFassung[]> {
    return apiJson<LohnFassung[]>(`${BASIS}/${encodeURIComponent(String(id))}/fassungen`, { signal },
        'Die früheren Fassungen konnten nicht geladen werden.');
}

export async function vermerkeKeinLohn(m: LohnMonat): Promise<void> {
    await apiAnfrage(`${BASIS}/kein-lohn`, {
        method: 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ mitarbeiterId: m.mitarbeiterId, jahr: m.jahr, monat: m.monat }),
    }, 'Der Vermerk „Kein Lohn“ konnte nicht gespeichert werden.');
}

export async function nimmKeinLohnZurueck(m: LohnMonat): Promise<void> {
    const parameter = new URLSearchParams({ mitarbeiterId: String(m.mitarbeiterId), jahr: String(m.jahr), monat: String(m.monat) });
    await apiAnfrage(`${BASIS}/kein-lohn?${parameter}`, { method: 'DELETE' },
        'Der Vermerk „Kein Lohn“ konnte nicht zurückgenommen werden.');
}

/** Darf der angemeldete Benutzer Löhne sehen (Admin, Geschäftsführer oder Abteilung mit Lohn-Recht)? */
export async function ladeDarfLohnSehen(signal?: AbortSignal): Promise<boolean> {
    const antwort = await apiJson<{ darfLohnSehen?: unknown }>(`${BASIS}/berechtigung`, { signal },
        'Das Recht für Lohndaten konnte nicht geprüft werden.');
    return antwort?.darfLohnSehen === true;
}
