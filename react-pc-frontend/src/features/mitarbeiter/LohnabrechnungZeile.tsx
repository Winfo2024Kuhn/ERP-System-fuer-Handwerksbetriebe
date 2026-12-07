import { Download, Eye, File, Pencil } from 'lucide-react';
import { formatEur } from '../../lib/dezimalZahl';
import { lohnabrechnungTitel } from './lohnabrechnungListe';
import type { Lohnabrechnung } from './mitarbeiterTypen';
import { VonHandMarke } from './VonHandMarke';

const ICON_KNOPF = 'p-2 text-slate-500 hover:text-rose-600 hover:bg-rose-50 rounded transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500';

/** Eine Lohnabrechnung im Reiter: Monat, Beträge, Stift „bearbeiten“ und (mit PDF) Ansehen/Herunterladen. */
export function LohnabrechnungZeile({ la, onVorschau, onBearbeiten }: { la: Lohnabrechnung; onVorschau: () => void; onBearbeiten: () => void }) {
    return (
        // min-w-0 auch außen: Grid-Item von „grid gap-2“, sonst sprengt ein langer Dateiname die Spalte.
        <div className="flex items-center justify-between p-3 bg-white border border-slate-100 rounded-lg hover:border-rose-100 hover:shadow-sm transition-colors group min-w-0">
            <div className="flex items-center gap-3 min-w-0 flex-1">
                <div className="p-2 bg-slate-100 rounded text-slate-500 group-hover:text-rose-600 group-hover:bg-rose-50 transition-colors shrink-0">
                    <File className="w-5 h-5" />
                </div>
                <div className="min-w-0 flex-1">
                    <p className="flex flex-wrap items-center gap-x-2 gap-y-1 font-medium text-slate-900 break-words">
                        {lohnabrechnungTitel(la)}
                        <VonHandMarke status={la.status} />
                        {!!la.anzahlFassungen && (
                            <span className="text-xs font-normal text-slate-500">
                                {la.anzahlFassungen} {la.anzahlFassungen === 1 ? 'frühere Fassung' : 'frühere Fassungen'}
                            </span>
                        )}
                    </p>
                    <p className="text-xs text-slate-500 break-words">
                        {la.bruttolohn != null && (
                            <span className="font-medium text-slate-700">
                                Brutto: {formatEur(la.bruttolohn)}
                            </span>
                        )}
                        {la.nettolohn != null && (
                            <span className="font-medium text-slate-700">
                                {la.bruttolohn != null && ' • '}Netto: {formatEur(la.nettolohn)}
                            </span>
                        )}
                        {la.bruttolohn == null && la.nettolohn == null && (la.originalDateiname ?? 'Ohne Betrag')}
                    </p>
                </div>
            </div>
            <div className="flex gap-2 shrink-0">
                <button type="button" onClick={onBearbeiten} className={ICON_KNOPF} title="Lohnabrechnung bearbeiten" aria-label="Lohnabrechnung bearbeiten">
                    <Pencil aria-hidden className="w-4 h-4" />
                </button>
                {la.hatPdf && la.downloadUrl && (
                    <>
                        <button type="button" onClick={onVorschau} className={ICON_KNOPF} title="PDF ansehen" aria-label="PDF ansehen">
                            <Eye aria-hidden className="w-4 h-4" />
                        </button>
                        <a href={la.downloadUrl} target="_blank" rel="noopener noreferrer" className={ICON_KNOPF}
                            title="PDF herunterladen" aria-label="PDF herunterladen">
                            <Download aria-hidden className="w-4 h-4" />
                        </a>
                    </>
                )}
            </div>
        </div>
    );
}
