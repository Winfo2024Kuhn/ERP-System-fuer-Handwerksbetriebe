import type { SortingStrategy } from '@dnd-kit/sortable';

/**
 * Sortier-Strategie ohne Verschieben: Beim Ziehen bleiben alle Karten stehen,
 * eine rose Einfügelinie zeigt, wo die Karte landet (siehe SortableBlock).
 * So bleibt der Platz am Ursprung als ruhiger Platzhalter, auch wenn die Karte
 * in einen anderen Bauabschnitt wandert.
 */
export const KEINE_VERSCHIEBUNG: SortingStrategy = () => null;
