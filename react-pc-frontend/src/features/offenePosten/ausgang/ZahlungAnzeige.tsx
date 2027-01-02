import { formatDatum } from '../../../lib/datum';
import { formatEur } from '../../../lib/dezimalZahl';
import type { OffenerPosten } from '../../../types';
import { ABZUG_NAME, istDurchGutschriftErledigt } from './kundenzahlung';

/** Unter dem Betrag einer bezahlten Kundenrechnung: wann und wie viel kam, und was der Kunde abgezogen hat. */
export function ZahlungAnzeige({ rechnung }: { rechnung: OffenerPosten }) {
    const { bezahltAm, gezahltBrutto, abzugBrutto, abzugArt } = rechnung;
    const abzug = abzugBrutto && abzugArt ? { name: ABZUG_NAME[abzugArt], betrag: abzugBrutto } : null;
    const weichtAb = gezahltBrutto != null && Math.abs(gezahltBrutto - (rechnung.offenerBetrag ?? rechnung.rechnungsbetrag ?? 0)) >= 0.005;
    return (
        <div className="mt-0.5 space-y-0.5 text-xs font-normal text-slate-600 tabular-nums">
            <p>{istDurchGutschriftErledigt(rechnung) ? 'durch Gutschrift erledigt' : bezahltAm ? `bezahlt am ${formatDatum(bezahltAm)}` : 'Datum unbekannt'}</p>
            {weichtAb && <p className="text-emerald-700">gezahlt: {formatEur(gezahltBrutto)}</p>}
            {abzug && <p>{abzug.name} −{formatEur(abzug.betrag)}</p>}
        </div>
    );
}
