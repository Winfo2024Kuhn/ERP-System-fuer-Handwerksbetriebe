import type { KundenSortFeld, SortRichtung, TopKundeDto } from './erfolgsanalyseTypen';

const ANZAHL = 10;

/** Sortiert eine Kopie der Kundenliste und nimmt die ersten zehn. */
export function sortiereTopKunden(kunden: TopKundeDto[], feld: KundenSortFeld, richtung: SortRichtung): TopKundeDto[] {
    const wert = (k: TopKundeDto): number | string => (feld === 'kundenName' ? k.kundenName.toLowerCase() : k[feld]);
    const faktor = richtung === 'asc' ? 1 : -1;
    return [...kunden]
        .sort((a, b) => {
            const va = wert(a);
            const vb = wert(b);
            if (va < vb) return -faktor;
            if (va > vb) return faktor;
            return 0;
        })
        .slice(0, ANZAHL);
}
