import { formatEur } from '../lib/dezimalZahl';
import { cn } from '../lib/utils';

const istZahl = (v: number | null | undefined): v is number => typeof v === 'number' && Number.isFinite(v);

interface Props {
    netto: number | null | undefined;
    brutto: number | null | undefined;
    /** `normal` für Tabellenzellen, `gross` für Kacheln. */
    groesse?: 'normal' | 'gross';
    className?: string;
}

/**
 * Betrag „netto groß, brutto klein darunter“ (Nutzerentscheid 12.12.2026): Der Betrieb rechnet
 * netto, der Bruttobetrag steht nur zur Kontrolle klein und grau darunter. Fehlt netto (Altdaten),
 * wird brutto zum Hauptwert und als „brutto“ gekennzeichnet; fehlt beides, steht „–“. Ohne
 * Umsatzsteuer (netto = brutto, z. B. Kleinunternehmer oder § 13b) steht der Betrag nur einmal da.
 * Vorzeichen (Gutschrift, Storno) werden unverändert übernommen. Rechtsbündig mit `tabular-nums`.
 */
export function BetragNettoBrutto({ netto, brutto, groesse = 'normal', className }: Props) {
    const hauptKlasse = groesse === 'gross' ? 'text-base font-bold text-slate-900' : 'text-sm font-semibold text-slate-900';
    const hatNetto = istZahl(netto);
    const hatBrutto = istZahl(brutto);

    if (!hatNetto && !hatBrutto) {
        return <span className={cn('block text-right text-sm text-slate-500', className)}>–</span>;
    }
    if (!hatNetto) {
        return (
            <span className={cn('block text-right whitespace-nowrap', className)}>
                <span className={cn('tabular-nums', hauptKlasse)}>{formatEur(brutto as number)}</span>
                {' '}<span className="text-xs text-slate-500">brutto</span>
            </span>
        );
    }
    return (
        <span className={cn('block text-right whitespace-nowrap', className)}>
            <span className={cn('block tabular-nums', hauptKlasse)}>{formatEur(netto)}</span>
            {hatBrutto && formatEur(brutto) !== formatEur(netto) && <span className="block text-xs text-slate-500 tabular-nums">{formatEur(brutto)} brutto</span>}
        </span>
    );
}
