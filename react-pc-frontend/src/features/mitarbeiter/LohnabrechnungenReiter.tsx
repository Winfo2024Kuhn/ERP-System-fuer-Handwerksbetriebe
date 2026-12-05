import { useState } from 'react';
import { Download, Eye, File, Loader2, Plus, Receipt } from 'lucide-react';
import DocumentPreviewModal from '../../components/DocumentPreviewModal';
import { Button } from '../../components/ui/button';
import { Select } from '../../components/ui/select-custom';
import { formatEur } from '../../lib/dezimalZahl';
import { filtereLohnabrechnungen, jahrOptionen, lohnabrechnungTitel, MONAT_OPTIONEN, nachJahrGruppiert } from './lohnabrechnungListe';
import type { Lohnabrechnung } from './mitarbeiterTypen';
import type { LohnabrechnungenDaten } from './useLohnabrechnungen';
import { LohnabrechnungNachtragenDialog } from './LohnabrechnungNachtragenDialog';
import { vormonat } from './lohnNachtragen';
import { VonHandMarke } from './VonHandMarke';

interface Props {
    daten: LohnabrechnungenDaten;
    mitarbeiter: { id: number; name: string };
}

/**
 * Reiter „Lohnabrechnungen“ am Mitarbeiter (Admins und Geschäftsführer): Filter,
 * Liste nach Jahren, PDF-Vorschau und „Lohnabrechnung nachtragen“.
 */
export function LohnabrechnungenReiter({ daten, mitarbeiter }: Props) {
    const { lohnabrechnungen, laedt, filterJahr, setFilterJahr, filterMonat, setFilterMonat, neuLaden } = daten;
    const [vorschau, setVorschau] = useState<Lohnabrechnung | null>(null);
    const [nachtragenOffen, setNachtragenOffen] = useState(false);
    const gefiltert = filtereLohnabrechnungen(lohnabrechnungen, filterJahr, filterMonat);

    return (
        <div className="space-y-4">
            <div className="flex flex-col sm:flex-row justify-between sm:items-center gap-3 border-b pb-4">
                <h3 className="text-lg font-semibold flex items-center gap-2">
                    <Receipt className="w-5 h-5 text-rose-600" />
                    Lohnabrechnungen
                </h3>
                <div className="flex flex-wrap gap-2">
                    <Button variant="outline" size="sm" className="h-10" onClick={() => setNachtragenOffen(true)}>
                        <Plus aria-hidden className="w-4 h-4" />
                        Lohnabrechnung nachtragen
                    </Button>
                    <Select
                        aria-label="Monat filtern"
                        options={MONAT_OPTIONEN}
                        value={filterMonat}
                        onChange={setFilterMonat}
                        className="w-40"
                    />
                    <Select
                        aria-label="Jahr filtern"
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
                        <p className="text-sm mt-1">Lohnabrechnungen kommen automatisch aus den E-Mails des Steuerberaters. Fehlt eine, können Sie sie hier nachtragen.</p>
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

            {nachtragenOffen && (
                <LohnabrechnungNachtragenDialog
                    mitarbeiter={mitarbeiter}
                    vorgabe={vormonat(new Date())}
                    onGespeichert={neuLaden}
                    onSchliessen={() => setNachtragenOffen(false)}
                />
            )}

            {vorschau?.hatPdf && vorschau.downloadUrl && (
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
                    <p className="flex flex-wrap items-center gap-x-2 gap-y-1 font-medium text-slate-900 break-words">
                        {lohnabrechnungTitel(la)}
                        <VonHandMarke status={la.status} />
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
            {la.hatPdf && la.downloadUrl && (
                <div className="flex gap-2 shrink-0">
                    <button
                        onClick={onVorschau}
                        className="p-2 text-slate-400 hover:text-rose-600 hover:bg-rose-50 rounded transition-colors"
                        title="PDF ansehen"
                        aria-label="PDF ansehen"
                    >
                        <Eye aria-hidden className="w-4 h-4" />
                    </button>
                    <a
                        href={la.downloadUrl}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="p-2 text-slate-400 hover:text-rose-600 hover:bg-rose-50 rounded transition-colors"
                        title="PDF herunterladen"
                        aria-label="PDF herunterladen"
                    >
                        <Download aria-hidden className="w-4 h-4" />
                    </a>
                </div>
            )}
        </div>
    );
}
