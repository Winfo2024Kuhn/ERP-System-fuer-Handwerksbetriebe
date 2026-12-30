import { parseErrorMessage } from '../../settingsApi';
import type { Konfiguration } from '../../../../features/monatsabschluss/types';

/**
 * Schnittstelle des Reiters Einstellungen → Zeiterfassung.
 *
 * <p>Alle Endpunkte sind nur für Admins. Fehler kommen als `{ message }` in
 * Handwerker-Sprache und werden unverändert angezeigt.</p>
 */

/** Ab wann der Betrieb Zeiten in diesem Programm erfasst. `null` = keine Grenze. */
export interface ZeiterfassungStart {
    eingefuehrtAm: string | null;
}

/** Verfällt übertragener Resturlaub – und an welchem Tag im Folgejahr? Voreinstellung 31.03. */
export interface UrlaubsverfallRegel {
    verfaellt: boolean;
    tag: number;
    monat: number;
}

/** Urlaub im Eintrittsjahr: `true` = Vertragsurlaub auch bei Eintritt bis 01.07. zwölfteln (laut Vertrag/Tarif). */
export interface UrlaubEintrittsjahrRegel {
    mehrurlaubAnteilig: boolean;
}

/** Dürfen Mitarbeiter ohne Admin-Recht im Zeitkalender auch Zeiten ändern, die nicht von heute sind? */
export interface ZeitkorrekturenRegel {
    nachtraeglichErlaubt: boolean;
}

/** Welche Stunden das Report Centre dem Steuerberater schickt. `null` = noch nie gewählt (dann Soll). */
export interface SteuerberaterStundenart {
    stundenart: 'SOLL' | 'IST' | null;
}

/**
 * Wie die Handys von unterwegs an die Zeiterfassung kommen: mit der Tailscale-App (Standard) oder über
 * Tailscale Funnel ohne App. Ist der Funnel nicht freigegeben, weist das ERP solche Anfragen ab.
 */
export interface ZugangStand {
    funnelFreigegeben: boolean;
    letzteFunnelAnfrage: string | null;
    letzteFunnelAnfrageAbgewiesen: boolean;
}

/** Wareneingang am Handy: nur Lieferschein scannen (Voreinstellung) oder jede Position mit der Bestellung vergleichen? */
export interface WareneingangEinstellung {
    erweitert: boolean;
}

/** Mitarbeiter für die Personalnummern-Tabelle. */
export interface MitarbeiterEintrag {
    id: number;
    name: string;
    aktiv: boolean;
}

const VERBINDUNG = 'Verbindung zum Server fehlgeschlagen.';
export const DATEV_KONFLIKT = 'Die DATEV-Einstellungen wurden geändert. Bitte neu laden.';

/** Fehler mit HTTP-Status, damit die Karte einen Versionskonflikt (409) erkennt. */
export class EinstellungenFehler extends Error {
    readonly status: number;

    constructor(message: string, status: number) {
        super(message);
        this.status = status;
    }
}

async function anfrage<T>(url: string, fallback: string, init?: RequestInit): Promise<T> {
    let res: Response;
    try {
        res = await fetch(url, init);
    } catch {
        throw new EinstellungenFehler(VERBINDUNG, 0);
    }
    if (!res.ok) {
        const ersatz = res.status === 409 ? DATEV_KONFLIKT
            : res.status === 403 ? 'Diese Einstellungen dürfen nur Admins ändern.'
                : fallback;
        throw new EinstellungenFehler(await parseErrorMessage(res, ersatz), res.status);
    }
    return res.json() as Promise<T>;
}

function schreiben(body: unknown): RequestInit {
    return { method: 'PUT', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body) };
}

export const zeiterfassungApi = {
    ladeStart: () =>
        anfrage<ZeiterfassungStart>('/api/settings/zeiterfassung', 'Der Start der Zeiterfassung konnte nicht geladen werden.'),
    speichereStart: (eingefuehrtAm: string | null) =>
        anfrage<ZeiterfassungStart>('/api/settings/zeiterfassung', 'Der Start der Zeiterfassung konnte nicht gespeichert werden.', schreiben({ eingefuehrtAm })),
    ladeUrlaubsverfall: () =>
        anfrage<UrlaubsverfallRegel>('/api/settings/urlaubsverfall', 'Die Regel für Resturlaub konnte nicht geladen werden.'),
    speichereUrlaubsverfall: (regel: UrlaubsverfallRegel) =>
        anfrage<UrlaubsverfallRegel>('/api/settings/urlaubsverfall', 'Die Regel für Resturlaub konnte nicht gespeichert werden.', schreiben(regel)),
    ladeUrlaubEintrittsjahr: () =>
        anfrage<UrlaubEintrittsjahrRegel>('/api/settings/urlaub-eintrittsjahr', 'Die Regel für den Urlaub im Eintrittsjahr konnte nicht geladen werden.'),
    speichereUrlaubEintrittsjahr: (regel: UrlaubEintrittsjahrRegel) =>
        anfrage<UrlaubEintrittsjahrRegel>('/api/settings/urlaub-eintrittsjahr', 'Die Regel für den Urlaub im Eintrittsjahr konnte nicht gespeichert werden.', schreiben(regel)),
    ladeZeitkorrekturen: () =>
        anfrage<ZeitkorrekturenRegel>('/api/settings/zeitkorrekturen', 'Die Regel für nachträgliche Zeiten konnte nicht geladen werden.'),
    speichereZeitkorrekturen: (regel: ZeitkorrekturenRegel) =>
        anfrage<ZeitkorrekturenRegel>('/api/settings/zeitkorrekturen', 'Die Regel für nachträgliche Zeiten konnte nicht gespeichert werden.', schreiben(regel)),
    ladeSteuerberaterStundenart: () =>
        anfrage<SteuerberaterStundenart>('/api/settings/steuerberater-stundenart', 'Die Stunden für den Steuerberater konnten nicht geladen werden.'),
    speichereSteuerberaterStundenart: (stundenart: 'SOLL' | 'IST') =>
        anfrage<SteuerberaterStundenart>('/api/settings/steuerberater-stundenart', 'Die Stunden für den Steuerberater konnten nicht gespeichert werden.', schreiben({ stundenart })),
    ladeZugang: () =>
        anfrage<ZugangStand>('/api/settings/zeiterfassung-zugang', 'Die Einstellung konnte nicht geladen werden.'),
    speichereZugang: (funnelFreigegeben: boolean) =>
        anfrage<ZugangStand>('/api/settings/zeiterfassung-zugang', 'Speichern fehlgeschlagen.', schreiben({ funnelFreigegeben })),
    ladeWareneingang: () =>
        anfrage<WareneingangEinstellung>('/api/einstellungen/wareneingang', 'Die Einstellung für den Wareneingang konnte nicht geladen werden.'),
    speichereWareneingang: (einstellung: WareneingangEinstellung) =>
        anfrage<WareneingangEinstellung>('/api/einstellungen/wareneingang', 'Die Einstellung für den Wareneingang konnte nicht gespeichert werden.', schreiben(einstellung)),
    ladeDatev: () =>
        anfrage<Konfiguration>('/api/settings/datev', 'Die DATEV-Einstellungen konnten nicht geladen werden.'),
    speichereDatev: (konfiguration: Konfiguration) =>
        anfrage<Konfiguration>('/api/settings/datev', 'Die DATEV-Einstellungen konnten nicht gespeichert werden.', schreiben(konfiguration)),
    /** Wie im Monatsabschluss: alle Mitarbeiter, Name aus Vor- und Nachname. Deaktivierte stehen am Ende. */
    ladeMitarbeiter: async (): Promise<MitarbeiterEintrag[]> => {
        const liste = await anfrage<{ id: number; vorname: string; nachname: string; aktiv?: boolean | null }[]>(
            '/api/mitarbeiter', 'Die Mitarbeiter konnten nicht geladen werden.');
        return liste
            .map(m => ({ id: m.id, name: `${m.vorname} ${m.nachname}`.trim(), aktiv: m.aktiv !== false }))
            .sort((a, b) => Number(b.aktiv) - Number(a.aktiv));
    },
};
