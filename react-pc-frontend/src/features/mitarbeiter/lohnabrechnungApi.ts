/** Schreibende Aufrufe rund um Lohnabrechnungen (Nachtragen, „Kein Lohn“) und das Recht, Löhne zu sehen. */
import { apiAnfrage, apiJson } from '../../lib/apiFehler';
import { bruttolohnFuerApi } from './lohnNachtragen';

const BASIS = '/api/lohnabrechnungen';

export interface LohnMonat {
    mitarbeiterId: number;
    jahr: number;
    monat: number;
}

export interface Nachtrag extends LohnMonat {
    bruttolohn: number;
    datei: File | null;
}

export async function trageLohnabrechnungNach(n: Nachtrag): Promise<void> {
    const form = new FormData();
    form.append('mitarbeiterId', String(n.mitarbeiterId));
    form.append('jahr', String(n.jahr));
    form.append('monat', String(n.monat));
    form.append('bruttolohn', bruttolohnFuerApi(n.bruttolohn));
    if (n.datei) form.append('datei', n.datei);
    await apiAnfrage(BASIS, { method: 'POST', body: form }, 'Die Lohnabrechnung konnte nicht gespeichert werden.');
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

/** Darf der angemeldete Benutzer Löhne sehen (Admin oder Geschäftsführer)? */
export async function ladeDarfLohnSehen(signal?: AbortSignal): Promise<boolean> {
    const antwort = await apiJson<{ darfLohnSehen?: unknown }>(`${BASIS}/berechtigung`, { signal },
        'Das Recht für Lohndaten konnte nicht geprüft werden.');
    return antwort?.darfLohnSehen === true;
}
