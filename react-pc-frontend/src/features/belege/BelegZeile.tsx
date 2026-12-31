import { AlertTriangle, ArrowRight, CircleCheck, FileText, Loader2, Receipt } from 'lucide-react';
import { StatusChip } from '../../components/ui/status-chip';
import { formatDatum } from '../../lib/datum';
import { formatEur } from '../../lib/dezimalZahl';
import type { Beleg } from '../../types';
import { belegBetrag, belegName, kiLiest } from './belegName';
import { BELEGART_TEXT, belegartVon, istRechnung, PLATZ_TEXT } from './pruefen/platz';

/** Eine Zeile der Belegliste: wer, was, wann, wie viel und wohin der Beleg nach dem Prüfen kommt. */
export function BelegZeile({ beleg, onClick }: { beleg: Beleg; onClick: () => void }) {
    const art = belegartVon(beleg.dokumentTyp, beleg.lieferantId);
    const ungeprueft = beleg.status === 'NEU';
    const betrag = belegBetrag(beleg);
    const Symbol = art === 'BELEG' ? Receipt : FileText;
    const bezahlt = beleg.platz === 'RECHNUNGEN_UND_OFFENE_POSTEN' ? 'Noch nicht bezahlt' : beleg.zahlungsart;
    return (
        <button type="button" onClick={onClick}
            className="flex w-full items-start gap-3 px-4 py-3.5 text-left transition-colors hover:bg-slate-50 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-inset focus-visible:ring-rose-500 sm:gap-4">
            <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-slate-100 text-slate-700"><Symbol className="h-5 w-5" aria-hidden="true" /></span>
            <span className="min-w-0 flex-1">
                <span className="flex flex-wrap items-center gap-x-2 gap-y-1">
                    <span className="min-w-0 font-medium text-slate-900 [overflow-wrap:anywhere]">{belegName(beleg)}</span>
                    {kiLiest(beleg) ? <span className="inline-flex items-center gap-1 text-xs text-slate-600"><Loader2 className="h-3.5 w-3.5 motion-safe:animate-spin" aria-hidden="true" />KI liest gerade</span>
                    : ungeprueft && istRechnung(art) && !beleg.lieferantId ? <StatusChip art="achtung" symbol={AlertTriangle}>Lieferant fehlt</StatusChip>
                    : beleg.storniertDurchBelegId != null ? <StatusChip art="neutral">Storniert</StatusChip>
                    : !ungeprueft && <StatusChip art="gut" symbol={CircleCheck}>Geprüft</StatusChip>}
                </span>
                <span className="mt-0.5 flex flex-wrap gap-x-3 text-sm text-slate-600">
                    <span className="[overflow-wrap:anywhere]">{BELEGART_TEXT[art] ?? 'Beleg'}{beleg.belegNummer && ` ${beleg.belegNummer}`}</span>
                    <span className="tabular-nums">{formatDatum(beleg.belegDatum) || 'Datum fehlt'}</span>
                    {bezahlt && <span>{bezahlt}</span>}
                </span>
                {ungeprueft && beleg.platz && <span className="mt-1 flex items-center gap-1 text-sm text-slate-700"><ArrowRight className="h-4 w-4 shrink-0 text-slate-500" aria-hidden="true" />Danach in: {PLATZ_TEXT[beleg.platz]}</span>}
            </span>
            <span className="shrink-0 text-right">
                <span className="block font-semibold tabular-nums text-slate-900">{betrag === null ? 'Betrag fehlt' : formatEur(betrag)}</span>
                {beleg.aufteilungsModus === 'TEILWEISE' ? <span className="block text-xs text-slate-600">nur Firmenanteil</span>
                    : beleg.mwstSatz != null && <span className="block text-xs text-slate-600">MwSt {beleg.mwstSatz} %</span>}
            </span>
        </button>
    );
}
