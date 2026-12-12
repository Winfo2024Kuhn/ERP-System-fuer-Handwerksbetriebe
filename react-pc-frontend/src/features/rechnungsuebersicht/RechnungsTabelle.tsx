import type { ReactNode } from 'react';
import { Check, FileText, RefreshCw } from 'lucide-react';
import { Card } from '../../components/ui/card';

/** Rahmen einer Rechnungstabelle mit den Zuständen Laden und Leer. */
export function RechnungsTabelle({ laedt, leer, leerText, kopf, children }: {
    laedt: boolean; leer: boolean; leerText: string; kopf: ReactNode; children: ReactNode;
}) {
    if (laedt) {
        return (
            <Card className="p-8 text-center text-slate-500 border-0 shadow-sm rounded-xl" aria-busy>
                <RefreshCw className="w-6 h-6 mx-auto mb-2 motion-safe:animate-spin text-rose-400" aria-hidden />
                <p className="text-sm">Lade Rechnungen …</p>
            </Card>
        );
    }
    if (leer) {
        return (
            <Card className="p-8 text-center border-0 shadow-sm rounded-xl">
                <FileText className="w-10 h-10 mx-auto mb-2 text-slate-300" aria-hidden />
                <p className="text-sm font-medium text-slate-600">{leerText}</p>
                <p className="text-xs mt-1 text-slate-500">Passen Sie die Filter an.</p>
            </Card>
        );
    }
    return (
        <Card className="overflow-hidden border-0 shadow-sm rounded-xl">
            <div className="overflow-x-auto">
                <table className="w-full">
                    <thead><tr className="bg-slate-50 border-b border-slate-200">{kopf}</tr></thead>
                    <tbody className="divide-y divide-slate-100">{children}</tbody>
                </table>
            </div>
        </Card>
    );
}

export function AuswahlKaestchen({ checked, onChange, label }: { checked: boolean; onChange: () => void; label: string }) {
    return (
        <input
            type="checkbox"
            checked={checked}
            onChange={onChange}
            aria-label={label}
            className="h-4 w-4 rounded border-slate-300 text-rose-600 focus:ring-rose-500"
        />
    );
}

export function BezahltChip({ bezahlt }: { bezahlt: boolean }) {
    return bezahlt ? (
        <span className="inline-flex items-center gap-1 px-2 py-1 rounded-full bg-green-100 text-green-700 text-xs font-medium">
            <Check className="w-3 h-3" aria-hidden /> Ja
        </span>
    ) : (
        <span className="inline-flex items-center px-2 py-1 rounded-full bg-amber-100 text-amber-700 text-xs font-medium">
            Offen
        </span>
    );
}

/** Rundes PDF-Symbol: öffnet die Vorschau oder steht gestrichelt da, wenn es keine Datei gibt. */
export function DokumentKnopf({ pdfUrl, onOeffnen }: { pdfUrl: string | null; onOeffnen: () => void }) {
    if (!pdfUrl) {
        return (
            <span className="inline-flex h-9 w-9 items-center justify-center rounded-full border border-dashed border-slate-200 text-slate-300" title="Keine PDF-Datei vorhanden">
                <FileText className="w-5 h-5" aria-hidden />
            </span>
        );
    }
    return (
        <button
            type="button"
            onClick={onOeffnen}
            className="inline-flex h-9 w-9 items-center justify-center rounded-full border border-slate-200 bg-white text-slate-600 transition-colors hover:border-rose-200 hover:text-rose-600"
            title="Rechnung öffnen"
            aria-label="Rechnung öffnen"
        >
            <FileText className="w-5 h-5" aria-hidden />
        </button>
    );
}
