import { MinijobGrenzenKarte } from '../../../components/firma/MinijobGrenzenKarte';
import type { FirmaThemen } from '../firmaThemen';
import { GewerkeThema } from './GewerkeThema';
import { KrankenkassenThema } from './KrankenkassenThema';
import { SvSaetzeThema } from './SvSaetzeThema';
import type { LohnStammdaten } from './useLohnStammdaten';

/** Reiter „Lohn-Stammdaten“: zeigt das offene Thema. */
export function LohnStammdatenReiter({ thema, lohn }: { thema: FirmaThemen['lohn-stammdaten']; lohn: LohnStammdaten }) {
    switch (thema) {
        case 'krankenkassen': return <KrankenkassenThema liste={lohn.krankenkassen} />;
        case 'sv-saetze': return <SvSaetzeThema liste={lohn.svSaetze} />;
        case 'minijob': return <MinijobGrenzenKarte />;
        case 'gewerke': return <GewerkeThema liste={lohn.gewerke} />;
    }
}
