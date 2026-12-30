/** IDs von Reiter-Knopf und zugehörigem Bereich. Beide verweisen per ARIA aufeinander. */
export function reiterIds(idPrefix: string, id: string) {
    return { reiter: `${idPrefix}-reiter-${id}`, panel: `${idPrefix}-panel-${id}` };
}

/** Wohin eine Taste in einer Reiterleiste führt: Pfeile im Kreis, Pos1 und Ende. `null`: andere Taste. */
export function reiterZiel(taste: string, index: number, anzahl: number): number | null {
    switch (taste) {
        case 'ArrowRight': return (index + 1) % anzahl;
        case 'ArrowLeft': return (index - 1 + anzahl) % anzahl;
        case 'Home': return 0;
        case 'End': return anzahl - 1;
        default: return null;
    }
}
