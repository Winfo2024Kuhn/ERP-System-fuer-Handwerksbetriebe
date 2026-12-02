import type { LieferantProjektAnteil } from '../../../types';
import { formatEur } from '../../../lib/dezimalZahl';
import { formatDecimalInput } from '../../../lib/numberInput';

/** „100 % · 29,51 €“ – was davon bekannt ist. */
export function anteilText(anteil: Pick<LieferantProjektAnteil, 'prozent' | 'berechneterBetrag'>): string {
    return [
        anteil.prozent != null ? `${formatDecimalInput(anteil.prozent)} %` : null,
        anteil.berechneterBetrag != null ? formatEur(anteil.berechneterBetrag) : null,
    ].filter(Boolean).join(' · ');
}
