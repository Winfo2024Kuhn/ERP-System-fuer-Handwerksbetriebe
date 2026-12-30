import { parseIsoDatum } from '../../../../lib/datum';
import { STUNDENART_TEXT, zugangEingetragen } from '../../../../features/monatsabschluss/datevRegeln';
import type { Konfiguration } from '../../../../features/monatsabschluss/types';
import type { ThemenGruppe } from '../../../themen/themen';
import { verfallsTagText } from './urlaubsverfall';
import type { SteuerberaterStundenart, UrlaubEintrittsjahrRegel, UrlaubsverfallRegel, ZeiterfassungStart, WareneingangEinstellung, ZeitkorrekturenRegel, ZugangStand } from './zeiterfassungApi';

/** Gespeicherter Stand je Einstellung; `null`, solange er nicht geladen ist oder nicht geladen werden konnte. */
export interface ZeiterfassungStaende {
    start: ZeiterfassungStart | null;
    resturlaub: UrlaubsverfallRegel | null;
    eintrittsjahr: UrlaubEintrittsjahrRegel | null;
    zeitkorrekturen: ZeitkorrekturenRegel | null;
    steuerberater: SteuerberaterStundenart | null;
    datev: Konfiguration | null;
    zugang: Pick<ZugangStand, 'funnelFreigegeben'> | null;
    wareneingang: WareneingangEinstellung | null;
}

export const tagText = (iso: string) =>
    parseIsoDatum(iso)?.toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' }) ?? iso;

const stundenartText = (art: SteuerberaterStundenart['stundenart']) =>
    art === null ? 'noch nicht festgelegt' : art === 'IST' ? 'Iststunden' : 'Sollstunden';

/** Themen des Reiters „Zeiterfassung“ mit ihrem Stand. Neue Einstellungen bekommen hier einen eigenen Eintrag. */
export function zeiterfassungThemen({ start, resturlaub, eintrittsjahr, zeitkorrekturen, steuerberater, datev, zugang, wareneingang }: ZeiterfassungStaende): ThemenGruppe[] {
    return [
        {
            titel: 'Arbeitszeit und Urlaub',
            eintraege: [
                { id: 'start', label: 'Start der Zeiterfassung', stand: start ? (start.eingefuehrtAm ? `seit ${tagText(start.eingefuehrtAm)}` : 'kein Datum festgelegt') : undefined },
                { id: 'resturlaub', label: 'Resturlaub', stand: resturlaub ? (resturlaub.verfaellt ? `verfällt nach dem ${verfallsTagText(resturlaub)}` : 'verfällt nicht') : undefined },
                { id: 'eintrittsjahr', label: 'Urlaub im Eintrittsjahr', stand: eintrittsjahr ? (eintrittsjahr.mehrurlaubAnteilig ? 'immer anteilig' : 'voll bei Eintritt bis 1. Juli') : undefined },
                { id: 'zeitkorrekturen', label: 'Zeiten nachträglich ändern', stand: zeitkorrekturen ? (zeitkorrekturen.nachtraeglichErlaubt ? 'auch nachträglich' : 'nur am selben Tag') : undefined },
            ],
        },
        {
            titel: 'Steuerbüro',
            eintraege: [
                { id: 'steuerberater', label: 'Stunden für den Steuerberater', stand: steuerberater ? stundenartText(steuerberater.stundenart ?? null) : undefined },
                { id: 'datev', label: 'DATEV', stand: datev ? (zugangEingetragen(datev) ? STUNDENART_TEXT[datev.stundenart].kurz : 'Nummern fehlen noch') : undefined },
            ],
        },
        {
            titel: 'Handy-App',
            eintraege: [
                { id: 'handy', label: 'Link und QR-Codes' },
                { id: 'unterwegs', label: 'Zugang von unterwegs', stand: zugang ? (zugang.funnelFreigegeben ? 'über Tailscale Funnel' : 'mit der Tailscale-App') : undefined },
                { id: 'wareneingang', label: 'Wareneingang', stand: wareneingang ? (wareneingang.erweitert ? 'erweiterte Kontrolle' : 'nur Lieferschein scannen') : undefined },
            ],
        },
    ];
}

/** Die drei Teile der DATEV-Karte. */
export type DatevTeil = 'zugang' | 'lohnarten' | 'mitarbeiter';

/** In welchem Teil der DATEV-Karte steckt der gemeldete Fehler? `null`, wenn die Meldung es nicht sagt. */
export function teilAusMeldung(meldung: string): DatevTeil | null {
    if (/Lohnart/.test(meldung)) return 'lohnarten';
    if (/Personalnummer|Mitarbeiter/.test(meldung)) return 'mitarbeiter';
    if (/Berater|Mandant/.test(meldung)) return 'zugang';
    return null;
}
