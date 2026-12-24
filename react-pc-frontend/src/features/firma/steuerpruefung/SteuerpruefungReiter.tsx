import type { FirmaThemen } from '../firmaThemen';
import { PruefpaketThema } from './PruefpaketThema';
import { PruefungThema } from './PruefungThema';
import { useManipulationspruefung } from './useManipulationspruefung';
import { usePruefpaket } from './usePruefpaket';

/** Reiter „Steuerprüfung“: zeigt das offene Thema und behält Zeitraum und Prüfbericht beim Wechsel. */
export function SteuerpruefungReiter({ thema }: { thema: FirmaThemen['steuerpruefung'] }) {
    const paket = usePruefpaket();
    const pruefung = useManipulationspruefung();
    return thema === 'pruefpaket' ? <PruefpaketThema paket={paket} /> : <PruefungThema pruefung={pruefung} />;
}
