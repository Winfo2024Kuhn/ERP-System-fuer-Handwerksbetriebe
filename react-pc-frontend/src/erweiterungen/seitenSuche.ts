import { matchRoutes } from 'react-router-dom';
import type { ErweiterungsSeite } from './typen';

/** Die Seite, die der Router unter dieser Adresse öffnet (feste Pfade vor Parametern, Groß- und Kleinschreibung zählt). */
export function seiteFuer(seiten: ErweiterungsSeite[], adresse: string): ErweiterungsSeite | undefined {
    const routen = seiten.map((seite, index) => ({ id: String(index), path: seite.pfad, caseSensitive: true }));
    const treffer = matchRoutes(routen, adresse)?.at(-1);
    return treffer && seiten[Number(treffer.route.id)];
}
