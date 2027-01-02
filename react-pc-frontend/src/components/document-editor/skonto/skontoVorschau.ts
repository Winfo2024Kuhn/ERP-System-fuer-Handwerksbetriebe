import { formatDatum } from '../../../lib/datum';
import { formatEur, formatProzent } from '../../../lib/dezimalZahl';
import { betragMitSkonto, skontoFrist, type SkontoWerte } from '../../../lib/skonto';

/** „2 % bei Zahlung in 10 Tagen ab Rechnungsdatum“, für Angebot und Auftragsbestätigung. */
export const skontoOhneDatum = ({ prozent, tage }: SkontoWerte): string =>
    `${formatProzent(prozent)} bei Zahlung in ${tage}\u00a0${tage === 1 ? 'Tag' : 'Tagen'} ab Rechnungsdatum`;

/** „bis 12.01.2027: 1.166,20 €“; ohne Betrag nur der letzte Tag, ohne gültiges Rechnungsdatum `null`. */
export function skontoVorschau(skonto: SkontoWerte, rechnungsdatum: string, brutto: number | null): string | null {
    const frist = skontoFrist(rechnungsdatum, skonto.tage);
    if (!frist) return null;
    const bis = `bis ${formatDatum(frist)}`;
    return brutto !== null && brutto > 0 ? `${bis}: ${formatEur(betragMitSkonto(brutto, skonto.prozent))}` : bis;
}
