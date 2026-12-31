import type { BelegZuordnung } from '../../types';

/** Projekt oder Kostenstelle, auf die eine Barausgabe zu 100 % geht. */
export interface Kostenziel {
    art: 'projekt' | 'kostenstelle';
    id: number;
    name: string;
}

/** Gespeicherte Zuordnung; mehrere Anteile haben kein einzelnes Ziel. */
export function kostenzielAus(zuordnung: BelegZuordnung | null | undefined): Kostenziel | null {
    if (zuordnung?.projektId) return { art: 'projekt', id: zuordnung.projektId, name: zuordnung.projektName ?? 'Projekt' };
    if (zuordnung?.kostenstelleId) return { art: 'kostenstelle', id: zuordnung.kostenstelleId, name: zuordnung.kostenstelleName ?? 'Kostenstelle' };
    return null;
}

/** Felder für den Server; ohne Ziel leer, das heißt „Zuordnung entfernen“. */
export function kostenzielFelder(ziel: Kostenziel | null): { projektId?: number; kostenstelleId?: number } {
    if (!ziel) return {};
    return ziel.art === 'projekt' ? { projektId: ziel.id } : { kostenstelleId: ziel.id };
}

/** Anzeige in Zeilen und Seitenfenstern. */
export function zuordnungText(zuordnung: BelegZuordnung | null | undefined): string {
    if (zuordnung && zuordnung.anzahl > 1) return `Auf ${zuordnung.anzahl} verteilt`;
    return kostenzielAus(zuordnung)?.name ?? 'Noch offen, in Bestellungen';
}
