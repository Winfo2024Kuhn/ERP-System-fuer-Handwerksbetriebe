import { htmlAlsZeilen } from '../../../lib/htmlKlartext';

/**
 * Einziger Weg für Klartext an die E-Mail-KI (zitierte Mail, Stichworte). Jeder Block und jede
 * Tabellenzelle bekommt eine eigene Zeile: Klebt „MüllerHauptstr. 5“ zusammen, erkennt das Backend
 * Namen und Adressen nicht und kann sie nicht austauschen.
 */
export const klartextFuerKi = (html: string | null) => htmlAlsZeilen(html, { zellen: 'zeile' });
