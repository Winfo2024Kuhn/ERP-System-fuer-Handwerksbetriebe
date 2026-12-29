import { formatMenge, type DokumentPosition } from '../../components/zuordnung/positionen';
import { formatBetrag } from '../../lib/dezimalZahl';

/** Leeres als Strich. */
export const strich = (wert: string | null | undefined) => (wert && wert.trim() ? wert : '–');

export function mengeMitEinheit(position: DokumentPosition): string {
    if (position.menge == null) return '–';
    const menge = formatMenge(position.menge);
    return position.mengeneinheit ? `${menge} ${position.mengeneinheit}` : menge;
}

export function euro(wert: number | null | undefined): string {
    const text = formatBetrag(wert);
    return text === '–' ? text : `${text} €`;
}

/** Graue Zeile unter der Bezeichnung: Werkstoff, Charge und Abmessung, auf Wunsch mit der Artikelnummer davor. */
export function positionsZusatz(position: DokumentPosition, mitArtikelnummer: boolean): string {
    const teil = (name: string, wert: string | null | undefined) => (wert?.trim() ? `${name} ${wert.trim()}` : null);
    return [
        mitArtikelnummer ? teil('Art.-Nr.', position.externeArtikelnummer) : null,
        teil('Werkstoff', position.werkstoff),
        teil('Charge', position.charge),
        teil('Abmessung', position.abmessung),
    ].filter(Boolean).join(' · ');
}
