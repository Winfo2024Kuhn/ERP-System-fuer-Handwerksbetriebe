import { useRef } from 'react';
import { Eye, File, Paperclip, Trash2, Upload } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { dateiSymbolUrl } from '../../../lib/dateiSymbol';
import { istBildDatei } from './dateiArt';
import type { BestellungAnhaenge } from './useBestellungAnhaenge';

/** Abschnitt „Zusätzliche Anhänge“ im Bestell-Dialog: Knopf, verstecktes Dateifeld, Kacheln. */
export function BestellAnhaengeBereich({ anhaenge }: { anhaenge: BestellungAnhaenge }) {
    const fileInputRef = useRef<HTMLInputElement>(null);

    return (
        <div>
            <div className="flex items-center justify-between mb-2">
                <label className="block text-sm font-medium text-slate-700">
                    <Paperclip className="w-4 h-4 inline-block mr-1" />
                    Zusätzliche Anhänge
                </label>
                <Button
                    variant="outline"
                    size="sm"
                    onClick={() => fileInputRef.current?.click()}
                >
                    <Upload className="w-4 h-4 mr-1" />
                    Dateien hinzufügen
                </Button>
                <input
                    ref={fileInputRef}
                    type="file"
                    multiple
                    onChange={anhaenge.ausAuswahl}
                    className="hidden"
                    title="Dateien als zusätzlichen Anhang auswählen"
                    aria-label="Dateien als zusätzlichen Anhang auswählen"
                />
            </div>

            {anhaenge.dateien.length > 0 && (
                <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 gap-3 mt-2">
                    {anhaenge.dateien.map((uf, idx) => {
                        const iconUrl = dateiSymbolUrl(uf.file.name);
                        const isImg = istBildDatei(uf.file.name);
                        return (
                            <div key={uf.id} className="relative group border border-slate-200 rounded-lg p-2 bg-slate-50">
                                <div
                                    className="w-full h-16 flex items-center justify-center cursor-pointer"
                                    onClick={() => anhaenge.zeigeVorschau(uf)}
                                >
                                    {isImg && uf.previewUrl ? (
                                        <img src={uf.previewUrl} alt="" className="max-h-full max-w-full object-contain rounded" />
                                    ) : iconUrl ? (
                                        <img src={iconUrl} alt="" className="h-12 object-contain" />
                                    ) : (
                                        <File className="w-10 h-10 text-slate-400" />
                                    )}
                                </div>
                                <p className="text-xs text-slate-600 truncate mt-1 text-center">{uf.file.name}</p>
                                <div className="absolute top-1 right-1 flex gap-1 opacity-0 group-hover:opacity-100 transition-opacity">
                                    <button
                                        onClick={() => anhaenge.zeigeVorschau(uf)}
                                        className="p-1 bg-white rounded shadow hover:bg-slate-100"
                                        title="Vorschau"
                                        aria-label={`Vorschau von ${uf.file.name} öffnen`}
                                    >
                                        <Eye className="w-3 h-3 text-slate-600" />
                                    </button>
                                    <button
                                        onClick={() => anhaenge.entfernen(idx)}
                                        className="p-1 bg-white rounded shadow hover:bg-red-100"
                                        title="Entfernen"
                                        aria-label={`${uf.file.name} entfernen`}
                                    >
                                        <Trash2 className="w-3 h-3 text-red-600" />
                                    </button>
                                </div>
                            </div>
                        );
                    })}
                </div>
            )}
        </div>
    );
}
