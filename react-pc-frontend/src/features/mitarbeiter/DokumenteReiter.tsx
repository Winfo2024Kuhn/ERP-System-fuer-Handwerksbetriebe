import { useState, type ChangeEvent } from 'react';
import { Eye, File, FileText, Upload } from 'lucide-react';
import DocumentPreviewModal from '../../components/DocumentPreviewModal';
import { ImageViewer } from '../../components/ui/image-viewer';
import type { MitarbeiterDokument } from './mitarbeiterTypen';

const istBild = (d: MitarbeiterDokument) => d.dateityp?.startsWith('image/');
const datum = (wert: string) => new Date(wert).toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' });

interface Props {
    dokumente: MitarbeiterDokument[];
    /** Hochladen nur Admins; ansehen darf jeder. */
    darfAendern: boolean;
    onHochladen: (datei: File) => void;
}

/** Reiter „Dokumente“ am Mitarbeiter: Liste, Hochladen, Vorschau (Bilder im ImageViewer, sonst DocumentPreviewModal). */
export function DokumenteReiter({ dokumente, darfAendern, onHochladen }: Props) {
    const [vorschau, setVorschau] = useState<MitarbeiterDokument | null>(null);
    const bilder = dokumente.filter(d => istBild(d) && d.url);

    const dateiGewaehlt = (e: ChangeEvent<HTMLInputElement>) => {
        if (!e.target.files?.length) return;
        onHochladen(e.target.files[0]);
    };

    return (
        <div className="space-y-4">
            <div className="flex justify-between items-center border-b pb-4">
                <h3 className="text-lg font-semibold flex items-center gap-2">
                    <FileText className="w-5 h-5 text-rose-600" />
                    Dokumente
                </h3>
                {darfAendern && (
                    <div className="relative">
                        <input
                            type="file"
                            id="file-upload"
                            className="hidden"
                            onChange={dateiGewaehlt}
                        />
                        <label
                            htmlFor="file-upload"
                            className="flex items-center gap-2 px-4 py-2 bg-slate-100 hover:bg-slate-200 text-slate-700 rounded-md cursor-pointer transition-colors font-medium text-sm"
                        >
                            <Upload className="w-4 h-4" /> Datei hochladen
                        </label>
                    </div>
                )}
            </div>

            {dokumente.length === 0 ? (
                <div className="text-center py-12 text-slate-500 bg-slate-50 rounded-lg border border-dashed border-slate-200">
                    <File className="w-12 h-12 mx-auto mb-3 text-slate-300" />
                    <p>Keine Dokumente vorhanden</p>
                </div>
            ) : (
                <div className="grid gap-2">
                    {dokumente.map((doc) => (
                        // Task 11 (Abschnitt 7): {doc.originalDateiname} ist der
                        // realistischste Fall der ganzen Fehlerklasse -- Unterstriche
                        // sind nach UAX #14 KEINE Umbruchstelle, ein Dateiname ist ein
                        // einziges unteilbares Wort. Gleiches Muster wie die
                        // Seitenspalte (MitarbeiterSeitenInfo): min-w-0 (flex-1) auf jeder
                        // Ebene, die sonst min-width: auto behaelt, break-words am Wert,
                        // shrink-0 auf Icon und Knopfblock. min-w-0 auch auf DIESEM
                        // aeusseren <div> noetig -- es ist selbst ein Grid-Item von
                        // "grid gap-2", und Grid-Items behalten denselben
                        // min-width:auto-Fallstrick wie Flex-Items (nachgemessen: ohne
                        // dieses min-w-0 blieb der Ueberstand trotz min-w-0/break-words
                        // an den inneren Ebenen unveraendert bei 313px/145px).
                        <div key={doc.id} className="flex items-center justify-between p-3 bg-white border border-slate-100 rounded-lg hover:border-rose-100 hover:shadow-sm transition-colors group min-w-0">
                            <div className="flex items-center gap-3 min-w-0 flex-1">
                                <div className="p-2 bg-slate-100 rounded text-slate-500 group-hover:text-rose-600 group-hover:bg-rose-50 transition-colors shrink-0">
                                    <File className="w-5 h-5" />
                                </div>
                                <div className="min-w-0 flex-1">
                                    <p className="font-medium text-slate-900 break-words">{doc.originalDateiname}</p>
                                    <p className="text-xs text-slate-500">
                                        {datum(doc.uploadDatum)} • {(doc.dateigroesse / 1024).toFixed(0)} KB
                                    </p>
                                </div>
                            </div>
                            <div className="flex gap-2 shrink-0">
                                {doc.url && (
                                    <button
                                        onClick={() => setVorschau(doc)}
                                        className="p-2 text-slate-400 hover:text-rose-600 hover:bg-rose-50 rounded transition-colors"
                                        title="Vorschau"
                                    >
                                        <Eye className="w-4 h-4" />
                                    </button>
                                )}
                            </div>
                        </div>
                    ))}
                </div>
            )}

            {vorschau && istBild(vorschau) && (
                <ImageViewer
                    src={vorschau.url || ''}
                    alt={vorschau.originalDateiname}
                    onClose={() => setVorschau(null)}
                    images={bilder.map(d => ({ url: d.url!, name: d.originalDateiname }))}
                    startIndex={bilder.findIndex(d => d.id === vorschau.id)}
                />
            )}

            {vorschau && !istBild(vorschau) && vorschau.url && (
                <DocumentPreviewModal
                    doc={{ url: vorschau.url, title: vorschau.originalDateiname }}
                    isPdf={vorschau.dateityp === 'application/pdf' || (vorschau.originalDateiname?.toLowerCase().endsWith('.pdf') ?? false)}
                    onClose={() => setVorschau(null)}
                />
            )}
        </div>
    );
}
