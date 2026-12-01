import { useState } from 'react';
import { Download, Eye, File, Loader2, Receipt } from 'lucide-react';
import DocumentPreviewModal from '../../components/DocumentPreviewModal';
import { Select } from '../../components/ui/select-custom';
import { formatEur } from '../../lib/dezimalZahl';
import { filtereLohnabrechnungen, jahrOptionen, lohnabrechnungTitel, MONAT_OPTIONEN, nachJahrGruppiert } from './lohnabrechnungListe';
import type { Lohnabrechnung } from './mitarbeiterTypen';
import type { LohnabrechnungenDaten } from './useLohnabrechnungen';

/** Reiter „Lohnabrechnungen“ am Mitarbeiter (nur Admins): Filter, Liste nach Jahren, PDF-Vorschau. */
export function LohnabrechnungenReiter({ daten }: { daten: LohnabrechnungenDaten }) {
    const { lohnabrechnungen, laedt, filterJahr, setFilterJahr, filterMonat, setFilterMonat } = daten;
    const [vorschau, setVorschau] = useState<Lohnabrechnung | null>(null);
    const gefiltert = filtereLohnabrechnungen(lohnabrechnungen, filterJahr, filterMonat);

    return (
        <div className="space-y-4">
            <div className="flex flex-col sm:flex-row justify-between sm:items-center gap-3 border-b pb-4">
                <h3 className="text-lg font-semibold flex items-center gap-2">
                    <Receipt className="w-5 h-5 text-rose-600" />
                    Lohnabrechnungen
                </h3>
                <div className="flex gap-2">
                    <Select
                        options={MONAT_OPTIONEN}
                        value={filterMonat}
                        onChange={setFilterMonat}
                        className="w-40"
                    />
                    <Select
                        options={jahrOptionen(lohnabrechnungen)}
                        value={filterJahr}
                        onChange={setFilterJahr}
                        className="w-32"
                    />
                </div>
            </div>

            {laedt ? (
                <div className="text-center py-12 text-slate-500">
                    <Loader2 className="w-8 h-8 mx-auto mb-3 animate-spin text-rose-600" />
                    <p>Lade Lohnabrechnungen...</p>
                </div>
            ) : gefiltert.length === 0 ? (
                <div className="text-center py-12 text-slate-500 bg-slate-50 rounded-lg border border-dashed border-slate-200">
                    <Receipt className="w-12 h-12 mx-auto mb-3 text-slate-300" />
                    <p>{lohnabrechnungen.length === 0 ? 'Keine Lohnabrechnungen vorhanden' : 'Keine Lohnabrechnungen für diesen Filter'}</p>
                    {lohnabrechnungen.length === 0 && (
                        <p className="text-xs mt-1">Lohnabrechnungen werden automatisch aus Steuerberater-E-Mails importiert</p>
                    )}
                </div>
            ) : (
                <div className="space-y-6">
                    {nachJahrGruppiert(gefiltert).map(({ jahr, eintraege }) => (
                        <div key={jahr}>
                            <h4 className="text-sm font-semibold text-slate-500 uppercase tracking-wide mb-3">
                                {jahr}
                            </h4>
                            <div className="grid gap-2">
                                {eintraege.map(la => <LohnabrechnungZeile key={la.id} la={la} onVorschau={() => setVorschau(la)} />)}
                            </div>
                        </div>
                    ))}
                </div>
            )}

            {vorschau && (
                <DocumentPreviewModal
                    doc={{ url: vorschau.downloadUrl, title: `Lohnabrechnung ${lohnabrechnungTitel(vorschau)}` }}
                    isPdf={true}
                    onClose={() => setVorschau(null)}
                />
            )}
        </div>
    );
}

function LohnabrechnungZeile({ la, onVorschau }: { la: Lohnabrechnung; onVorschau: () => void }) {
    return (
        // Task 11 (Abschnitt 7): {la.originalDateiname} erscheint als Rückfalltext,
        // wenn weder Brutto- noch Nettolohn bekannt sind, und ist ein unteilbares Wort.
        // min-w-0 auch auf diesem äußeren <div> nötig: Grid-Item von "grid gap-2"
        // (siehe Kommentar in DokumenteReiter).
        <div className="flex items-center justify-between p-3 bg-white border border-slate-100 rounded-lg hover:border-rose-100 hover:shadow-sm transition-colors group min-w-0">
            <div className="flex items-center gap-3 min-w-0 flex-1">
                <div className="p-2 bg-slate-100 rounded text-slate-500 group-hover:text-rose-600 group-hover:bg-rose-50 transition-colors shrink-0">
                    <File className="w-5 h-5" />
                </div>
                <div className="min-w-0 flex-1">
                    <p className="font-medium text-slate-900 break-words">
                        {lohnabrechnungTitel(la)}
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
                        {la.bruttolohn == null && la.nettolohn == null && la.originalDateiname}
                    </p>
                </div>
            </div>
            <div className="flex gap-2 shrink-0">
                <button
                    onClick={onVorschau}
                    className="p-2 text-slate-400 hover:text-rose-600 hover:bg-rose-50 rounded transition-colors"
                    title="PDF ansehen"
                >
                    <Eye className="w-4 h-4" />
                </button>
                <a
                    href={la.downloadUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="p-2 text-slate-400 hover:text-rose-600 hover:bg-rose-50 rounded transition-colors"
                    title="PDF herunterladen"
                >
                    <Download className="w-4 h-4" />
                </a>
            </div>
        </div>
    );
}
