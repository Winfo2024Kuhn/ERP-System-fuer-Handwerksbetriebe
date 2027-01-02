import { gueltigeErweiterungen, pruefeErweiterungen } from './pruefen';
import type { Erweiterung, ErweiterungsFund } from './typen';

/**
 * Sammelstelle: Jeder Ordner hier mit einer `index.tsx` ist eine Erweiterung. Im Core gibt es keine,
 * ein Betrieb legt seine beim Bau dazu.
 */
const MODULE = import.meta.glob<unknown>('./*/index.tsx', { eager: true, import: 'default' });

export const ERWEITERUNGS_FUNDE: ErweiterungsFund[] = Object.entries(MODULE)
    .map(([datei, erweiterung]) => ({ ordner: datei.split('/')[1], erweiterung }));

/** Alle brauchbaren Erweiterungen. Fehlerhafte fehlen, der Grund steht in der Browser-Konsole. */
export const ERWEITERUNGEN: Erweiterung[] = gueltigeErweiterungen(ERWEITERUNGS_FUNDE);

for (const fehler of pruefeErweiterungen(ERWEITERUNGS_FUNDE)) console.error(fehler);
