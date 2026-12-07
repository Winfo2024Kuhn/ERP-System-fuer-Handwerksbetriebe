/** Sammel-PDF vom Steuerberater: KI-Vorschlag für alle Abrechnungen darin und gemeinsames Speichern. */
import { apiAnfrage, apiJson } from '../../lib/apiFehler';
import type { MonatJahr } from '../mitarbeiter/lohnNachtragen';

const BASIS = '/api/lohnabrechnungen/sammel';

/** Eine Abrechnung, die die KI in der Sammel-PDF gefunden hat. `mitarbeiterId` ist `null`, wenn der Name nicht passt. */
export interface SammelZuordnungVorschlag {
    mitarbeiterId: number | null;
    gefundenerName: string | null;
    seiten: string | null;
    bruttolohn: number | null;
    /** Für den Monat gibt es bei diesem Mitarbeiter schon eine Abrechnung mit Bruttolohn. */
    schonVorhanden: boolean;
}

/** Antwort von `POST /api/lohnabrechnungen/sammel/vorschlag`; speichert nichts. */
export interface SammelVorschlag {
    kiVerfuegbar: boolean;
    seitenGesamt: number | null;
    monat: number | null;
    jahr: number | null;
    hinweis: string | null;
    zuordnungen: SammelZuordnungVorschlag[];
}

export interface SammelZuordnung {
    mitarbeiterId: number;
    seiten: string;
    bruttolohn: number;
}

/** Lässt die KI alle Abrechnungen der PDF suchen; Monat und Jahr helfen, wenn die PDF sie nicht nennt. */
export async function ladeSammelVorschlag(datei: File, zeitraum: MonatJahr | null, signal?: AbortSignal): Promise<SammelVorschlag> {
    const form = new FormData();
    form.append('datei', datei);
    if (zeitraum) {
        form.append('jahr', String(zeitraum.jahr));
        form.append('monat', String(zeitraum.monat));
    }
    return apiJson<SammelVorschlag>(`${BASIS}/vorschlag`, { method: 'POST', body: form, signal },
        'Die KI konnte die PDF gerade nicht auslesen.');
}

/** Speichert alle Zuordnungen zusammen oder gar keine; jede bekommt nur ihre Seiten der PDF. */
export async function speichereSammel(a: MonatJahr & { datei: File; zuordnungen: SammelZuordnung[] }): Promise<void> {
    const form = new FormData();
    form.append('datei', a.datei);
    form.append('jahr', String(a.jahr));
    form.append('monat', String(a.monat));
    form.append('zuordnungen', JSON.stringify(a.zuordnungen));
    await apiAnfrage(BASIS, { method: 'POST', body: form }, 'Die Lohnabrechnungen konnten nicht gespeichert werden.');
}
