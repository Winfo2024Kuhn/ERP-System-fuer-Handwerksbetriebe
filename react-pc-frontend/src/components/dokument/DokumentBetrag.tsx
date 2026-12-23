import { formatEur } from '../../lib/dezimalZahl';
import type { AusgangsGeschaeftsDokument } from '../../types';

/** Betrag auf der Karte eines Ausgangsdokuments: netto und brutto, ohne Umsatzsteuer nur der eine Betrag. */
export function DokumentBetrag({ dokument }: { dokument: Pick<AusgangsGeschaeftsDokument, 'betragNetto' | 'betragBrutto' | 'mwstSatz'> }) {
    const { betragNetto, betragBrutto, mwstSatz } = dokument;
    if (betragNetto == null) return null;
    return (
        <>
            <p className="text-lg font-bold text-slate-900">{formatEur(betragNetto)}</p>
            <p className="text-xs text-slate-400">{mwstSatz === 0 ? 'ohne Umsatzsteuer' : 'netto'}</p>
            {mwstSatz !== 0 && betragBrutto != null && (
                <>
                    <p className="text-sm font-semibold text-slate-600 mt-0.5">{formatEur(betragBrutto)}</p>
                    <p className="text-xs text-slate-400">brutto</p>
                </>
            )}
        </>
    );
}
