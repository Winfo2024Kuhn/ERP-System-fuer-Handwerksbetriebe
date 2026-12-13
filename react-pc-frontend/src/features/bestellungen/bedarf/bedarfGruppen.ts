import type { Bestellung, LieferantGruppe } from './bedarfTypen';

/** Fasst offene Positionen je Lieferant zusammen (ohne ID nach Namen), sortiert nach Name. */
export function gruppiereNachLieferant(bestellungen: Bestellung[]): LieferantGruppe[] {
    const gruppiert: Record<string, LieferantGruppe> = {};
    bestellungen.forEach(b => {
        const key = b.lieferantId != null
            ? `lieferant-${b.lieferantId}`
            : `ohne-${(b.lieferantName || 'lieferant').toLowerCase()}`;
        if (!gruppiert[key]) {
            gruppiert[key] = {
                lieferantId: b.lieferantId || null,
                lieferantName: b.lieferantName || 'Ohne Lieferant',
                items: [],
            };
        }
        gruppiert[key].items.push(b);
    });
    return Object.values(gruppiert).sort((a, b) => a.lieferantName.localeCompare(b.lieferantName, 'de-DE'));
}

export const gesamtKilogramm = (items: Bestellung[]): number =>
    items.reduce((summe, b) => summe + (b.kilogramm || 0), 0);

/** Anzahl verschiedener Projekte in den Positionen. */
export const projektAnzahl = (items: Bestellung[]): number =>
    new Set(items.map(item => item.projektId).filter((id): id is number => !!id)).size;

export const formatKg = (kg: number): string =>
    kg.toLocaleString('de-DE', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
