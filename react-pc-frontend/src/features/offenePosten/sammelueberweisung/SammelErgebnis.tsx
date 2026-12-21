import { CheckCircle2, FileDown } from 'lucide-react';
import { formatDatum } from '../../../lib/datum';
import { anzahlUndSumme } from './sammelRechnung';
import type { SammelExport } from './useSammelueberweisung';

/** Schritt 2: Datei ist gespeichert, nächster Schritt im Onlinebanking, Frage nach „bezahlt“. */
export function SammelErgebnis({ stand, onNochmal }: { stand: SammelExport; onNochmal: () => void }) {
    return (
        <div className="space-y-4">
            <div className="flex items-start gap-3 rounded-lg border border-emerald-200 bg-emerald-50 px-4 py-3">
                <CheckCircle2 aria-hidden className="mt-0.5 h-5 w-5 shrink-0 text-emerald-600" />
                <div className="min-w-0 space-y-1 text-sm">
                    <p className="font-semibold text-emerald-900">Datei gespeichert</p>
                    <p className="break-all font-mono text-emerald-900">{stand.dateiname}</p>
                    <p className="text-emerald-800 tabular-nums">
                        {`${anzahlUndSumme(stand.posten.length, stand.summe)} · Ausführung am ${formatDatum(stand.ausfuehrungsdatum)}`}
                    </p>
                </div>
            </div>
            <p className="text-sm text-slate-700">
                Lade sie im Onlinebanking hoch und gib sie dort frei. Erst dann geht das Geld raus.
            </p>
            <button
                type="button"
                onClick={onNochmal}
                className="inline-flex items-center gap-1.5 rounded text-sm font-medium text-rose-700 hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
            >
                <FileDown aria-hidden className="h-4 w-4" />
                Datei noch einmal herunterladen
            </button>
            <div className="rounded-lg bg-slate-50 px-4 py-3">
                <p className="text-base font-semibold text-slate-900">Jetzt als bezahlt markieren?</p>
                <p className="mt-1 text-sm text-slate-600">
                    {`Die Rechnungen bekommen den Betrag aus der Datei und als Zahltag den ${formatDatum(stand.ausfuehrungsdatum)}. Gibst du die Überweisung erst später frei, wähle „Später“ und setze den Haken dann in der Liste.`}
                </p>
            </div>
        </div>
    );
}
