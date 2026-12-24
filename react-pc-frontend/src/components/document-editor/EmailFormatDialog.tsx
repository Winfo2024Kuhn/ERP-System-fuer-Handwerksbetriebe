import { useId, type ReactNode } from 'react';
import { FileText, Shield, X, Loader2, type LucideIcon } from 'lucide-react';
import { Button } from '../ui/button';

export type PdfFormat = 'pdf' | 'zugferd';

interface EmailFormatDialogProps {
    isOpen: boolean;
    onClose: () => void;
    onSelect: (format: PdfFormat) => void;
    loading: boolean;
    /** Rechnungen: normales PDF oder E-Rechnung. Sonst gibt es nur die Fragen und einen Knopf. */
    mitERechnung: boolean;
    /** Knopf ohne Formatwahl, z. B. „PDF herunterladen“. */
    weiterText: string;
    title?: string;
    description?: string;
    pdfLabel?: string;
    loadingText?: string;
    /** Fragen zu Datum und Leistungsdatum über der Formatwahl. */
    datumWahl?: ReactNode;
    /** Warum es gerade nicht weitergeht (z. B. Datum fehlt). */
    gesperrtGrund?: string | null;
}

/** Erstes Fenster vor dem Herunterladen und Mailen: Fragen zum Datum, bei Rechnungen dazu das Format. */
export function EmailFormatDialog({ isOpen, onClose, onSelect, loading, mitERechnung, weiterText, title, description, pdfLabel, loadingText, datumWahl, gesperrtGrund }: EmailFormatDialogProps) {
    const titelId = useId();
    if (!isOpen) return null;
    const gesperrt = loading || !!gesperrtGrund;
    const karte = { gesperrt, grund: gesperrtGrund };

    return (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 backdrop-blur-sm">
            <div role="dialog" aria-modal="true" aria-labelledby={titelId} className="bg-white rounded-xl shadow-2xl w-full max-w-md mx-4 max-h-[calc(100vh-2rem)] overflow-y-auto" onClick={e => e.stopPropagation()}>
                {/* Header */}
                <div className="flex items-center justify-between px-5 py-4 border-b border-slate-100">
                    <h3 id={titelId} className="text-base font-semibold text-slate-900">{title || 'Dokument per E-Mail senden'}</h3>
                    <button onClick={onClose} disabled={loading} aria-label="Schließen" title="Schließen" className="text-slate-400 hover:text-slate-600 transition-colors">
                        <X className="w-4 h-4" />
                    </button>
                </div>

                {/* Content */}
                <div className="p-5 space-y-3">
                    {datumWahl}

                    {mitERechnung && (
                        <>
                            <p className="text-sm text-slate-500">
                                {description || 'Wähle das Format für den PDF-Anhang:'}
                            </p>
                            <FormatKarte {...karte} Icon={FileText} titel="Standard PDF"
                                text={pdfLabel || 'PDF-Datei als E-Mail-Anhang versenden'} onClick={() => onSelect('pdf')} />
                            <FormatKarte {...karte} Icon={Shield} titel="ZUGFeRD PDF"
                                text="PDF mit maschinenlesbaren Rechnungsdaten (EN 16931)" onClick={() => onSelect('zugferd')} />
                        </>
                    )}
                </div>

                {/* Footer */}
                <div className="flex justify-between items-center px-5 py-3 border-t border-slate-100 bg-slate-50/50">
                    {loading ? (
                        <div className="flex items-center gap-2 text-sm text-rose-600">
                            <Loader2 className="w-4 h-4 animate-spin" />
                            <span>{loadingText || 'PDF wird generiert…'}</span>
                        </div>
                    ) : (
                        <div />
                    )}
                    <div className="flex gap-2">
                        <Button variant="outline" size="sm" onClick={onClose} disabled={loading}>
                            Abbrechen
                        </Button>
                        {!mitERechnung && (
                            <Button size="sm" onClick={() => onSelect('pdf')} disabled={gesperrt} title={gesperrtGrund ?? undefined}>
                                {weiterText}
                            </Button>
                        )}
                    </div>
                </div>
            </div>
        </div>
    );
}

interface FormatKarteProps {
    Icon: LucideIcon;
    titel: string;
    text: string;
    onClick: () => void;
    gesperrt: boolean;
    grund?: string | null;
}

function FormatKarte({ Icon, titel, text, onClick, gesperrt, grund }: FormatKarteProps) {
    return (
        <button
            onClick={onClick}
            disabled={gesperrt}
            title={grund ?? undefined}
            className="w-full flex items-start gap-4 p-4 rounded-lg border border-slate-200 hover:border-rose-300 hover:bg-rose-50/50 transition-colors text-left group disabled:opacity-50 disabled:cursor-not-allowed disabled:hover:border-slate-200 disabled:hover:bg-white"
        >
            <div className="flex-shrink-0 w-10 h-10 rounded-lg bg-slate-100 group-hover:bg-rose-100 flex items-center justify-center transition-colors">
                <Icon className="w-5 h-5 text-slate-500 group-hover:text-rose-600 transition-colors" />
            </div>
            <div className="flex-1 min-w-0">
                <div className="font-medium text-slate-900 text-sm">{titel}</div>
                <div className="text-xs text-slate-500 mt-0.5">{text}</div>
            </div>
        </button>
    );
}
