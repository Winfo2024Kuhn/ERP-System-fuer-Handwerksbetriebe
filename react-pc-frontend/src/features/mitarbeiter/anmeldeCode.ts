import { apiJson } from '../../lib/apiFehler';
import { MITARBEITER_API } from './mitarbeiterTypen';

/** Antwort von `GET`/`POST /api/mitarbeiter/{id}/anmelde-code`. */
export interface AnmeldeCodeStand {
    vorhanden: boolean;
    /** Der Server kann den Code entschlüsseln und als QR-Code ausgeben. */
    anzeigbar: boolean;
    code: string | null;
}

/**
 * Was der QR-Dialog zeigt:
 * - `keiner`: noch kein Code, Leerzustand mit „Code erstellen“.
 * - `anzeigbar`: QR-Code, Code zum Abtippen, Herunterladen.
 * - `verborgen`: Code ist da, lässt sich aber nicht mehr anzeigen (sicher gespeichert).
 * - `einmalig`: gerade erstellt, jetzt einmal als Text sichtbar, später nicht mehr.
 */
export type AnmeldeCodeZustand = 'keiner' | 'anzeigbar' | 'verborgen' | 'einmalig';

export function anmeldeCodeZustand(stand: AnmeldeCodeStand): AnmeldeCodeZustand {
    if (!stand.vorhanden) return 'keiner';
    const hatCode = !!stand.code?.trim();
    if (!hatCode) return 'verborgen';
    return stand.anzeigbar ? 'anzeigbar' : 'einmalig';
}

const adresse = (mitarbeiterId: number) => `${MITARBEITER_API}/${mitarbeiterId}/anmelde-code`;

/** Holt den Code erst beim Öffnen des Dialogs; die Mitarbeiterliste enthält ihn nicht. */
export function ladeAnmeldeCode(mitarbeiterId: number, signal: AbortSignal): Promise<AnmeldeCodeStand> {
    return apiJson<AnmeldeCodeStand>(adresse(mitarbeiterId), { cache: 'no-store', signal }, 'Code konnte nicht geladen werden.');
}

/** Erstellt einen neuen Code; der bisherige gilt danach sofort nicht mehr. */
export function erstelleAnmeldeCode(mitarbeiterId: number): Promise<AnmeldeCodeStand> {
    return apiJson<AnmeldeCodeStand>(adresse(mitarbeiterId), { method: 'POST' }, 'Neuer Code konnte nicht erstellt werden.');
}

/**
 * PNG des QR-Codes (nur, wenn der Code anzeigbar ist). `fassung` zählt die in diesem Dialog
 * neu erstellten Codes: Die Adresse ändert sich, damit der Browser das neue Bild lädt statt
 * des alten aus dem Zwischenspeicher. Der Code selbst kommt nie in die Adresse.
 */
export const qrBildAdresse = (mitarbeiterId: number, groesse: number, fassung = 0) =>
    `${MITARBEITER_API}/${mitarbeiterId}/qr-code?width=${groesse}&height=${groesse}${fassung > 0 ? `&v=${fassung}` : ''}`;
