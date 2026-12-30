import type { FirmaThemen } from '../firmaThemen';
import { OrganigrammUebersicht } from './OrganigrammUebersicht';
import { PositionenThema } from './PositionenThema';

/** Reiter „Organigramm“: Vorschau mit Weg in den Editor und die Liste der Positionen. */
export function OrganigrammReiter({ thema }: { thema: FirmaThemen['organigramm'] }) {
    return thema === 'positionen' ? <PositionenThema /> : <OrganigrammUebersicht />;
}
