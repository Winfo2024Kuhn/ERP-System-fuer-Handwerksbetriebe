import { useId, type ReactNode } from 'react';
import { FileText } from 'lucide-react';
import { PdfCanvasViewer } from '../../../components/ui/PdfCanvasViewer';
import { ReiterPanel } from '../../../components/ui/reiter';
import type { KetteDokument } from '../ketteTypen';
import { BelegReiter, type BelegReiterWahl } from './BelegReiter';

interface Props<D extends Pick<KetteDokument, 'id'>> {
    titel: string;
    /** Stehen mehrere Belege zur Wahl: Reiter neben dem Titel. */
    reiter?: BelegReiterWahl<D>;
    /** Weiteres im Kopf, rechts von Titel und Reitern. */
    kopf?: ReactNode;
    children: ReactNode;
}

/** Linke oder rechte Spalte im `VergleichsFenster`. */
export function BelegSpalte<D extends Pick<KetteDokument, 'id'>>({ titel, reiter, kopf, children }: Props<D>) {
    const idPrefix = useId();
    return (
        <section aria-label={titel} className="flex flex-col min-h-0 min-w-0 bg-slate-50">
            <div className="px-4 py-2 border-b border-slate-200 bg-white flex items-center gap-2 min-h-[44px] overflow-x-auto">
                <span className="shrink-0 text-xs font-semibold uppercase tracking-wide text-slate-500 whitespace-nowrap">{titel}</span>
                {reiter && <BelegReiter idPrefix={idPrefix} {...reiter} />}
                {kopf}
            </div>
            {reiter
                ? <ReiterPanel idPrefix={idPrefix} id={String(reiter.aktivId)} className="flex-1 min-h-0">{children}</ReiterPanel>
                : <div className="flex-1 min-h-0">{children}</div>}
        </section>
    );
}

/** Der Beleg in voller Spaltenhöhe. Ohne PDF steht dort `leerText`. */
export function BelegPdf({ pdfUrl, leerText }: { pdfUrl: string | null | undefined; leerText: ReactNode }) {
    if (pdfUrl) return <PdfCanvasViewer key={pdfUrl} url={pdfUrl} className="h-full" />;
    return (
        <div className="h-full flex flex-col items-center justify-center gap-2 text-slate-400 text-sm p-6 text-center">
            <FileText className="w-10 h-10" aria-hidden="true" />
            {leerText}
        </div>
    );
}
