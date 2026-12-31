/** Spaltenraster der Positionsliste. Kopf und Zeilen teilen es, damit der Kopf beim Scrollen stehen bleiben kann. */
export const RASTER = 'grid grid-cols-[1rem_1.5rem_2rem_minmax(0,1fr)_4.5rem_5.75rem_6rem_14rem] items-center gap-x-2';

/** Was beim Ziehen einer Zeile mitwandert. */
export interface ZiehDaten {
    positionId: number;
    anzahl: number;
}
