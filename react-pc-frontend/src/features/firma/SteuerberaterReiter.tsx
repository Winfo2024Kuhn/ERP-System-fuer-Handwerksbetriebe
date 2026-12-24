import { BwaListe } from './BwaListe';
import { LohnabrechnungenListe } from './LohnabrechnungenListe';
import { SteuerberaterKontakteListe } from './SteuerberaterKontakteListe';
import type { FirmaThemen } from './firmaThemen';
import type { useSteuerberaterKontakte } from './useSteuerberaterKontakte';
import type { useSteuerberaterUnterlagen } from './useSteuerberaterUnterlagen';

interface Props {
    thema: FirmaThemen['steuerberater'];
    kontakte: ReturnType<typeof useSteuerberaterKontakte>;
    unterlagen: ReturnType<typeof useSteuerberaterUnterlagen>;
}

/** Reiter „Steuerberater“: zeigt das offene Thema. */
export function SteuerberaterReiter({ thema, kontakte, unterlagen }: Props) {
    switch (thema) {
        case 'kontakte': return (
            <SteuerberaterKontakteListe
                steuerberater={kontakte.steuerberater}
                onNeu={kontakte.neuAnlegen}
                onBearbeiten={kontakte.bearbeiten}
                onLoeschen={sb => void kontakte.loeschen(sb)}
            />
        );
        case 'lohnabrechnungen': return <LohnabrechnungenListe unterlagen={unterlagen} steuerberater={kontakte.steuerberater} />;
        case 'bwa': return <BwaListe unterlagen={unterlagen} />;
    }
}
