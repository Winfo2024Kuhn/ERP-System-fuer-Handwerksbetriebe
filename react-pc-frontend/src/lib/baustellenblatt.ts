export type BaustellenblattArt = 'projekt' | 'anfrage';

/** Adresse des Baustellenblatt-PDFs (Kopfdaten + Karo) für ein Projekt oder eine Anfrage. */
export function baustellenblattPfad(art: BaustellenblattArt, id: number): string {
    const bereich = art === 'projekt' ? 'projekte' : 'anfragen';
    return `/api/${bereich}/${encodeURIComponent(String(id))}/baustellenblatt.pdf`;
}
