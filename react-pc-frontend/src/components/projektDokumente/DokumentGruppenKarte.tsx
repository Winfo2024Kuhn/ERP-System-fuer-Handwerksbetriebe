import type { ReactNode } from 'react';
import { useDropzone } from 'react-dropzone';
import { ChevronDown, ChevronRight, FolderOpen, Upload } from 'lucide-react';
import { cn } from '../../lib/utils';
import type { ProjektDokument } from '../../types';
import { DokumentAblage } from './DokumentAblage';
import { ProjektDokumentKarte } from './ProjektDokumentKarte';

/** Aufklappbare Gruppe (z. B. „Bilder“) mit Ablage per Ziehen und den Dokumentkarten. */
interface DokumentGruppenKarteProps {
    label: string;
    /** Kurze Beispiele neben dem Namen, z. B. „z. B. EN 1090, Werkstoffzeugnisse“. */
    hinweis?: string;
    /** Einträge aus `vorDateien`, die in der Ordnerzahl mitzählen. */
    zusatzAnzahl?: number;
    /** Eigener Bereich über den hochgeladenen Dateien, außerhalb der Ablage per Ziehen. */
    vorDateien?: ReactNode;
    documents: ProjektDokument[];
    isExpanded: boolean;
    isUploading: boolean;
    deletingIds: Set<number>;
    onToggle: () => void;
    onUpload: (files: File[]) => void;
    onDelete: (doc: ProjektDokument) => void;
    onOpen: (doc: ProjektDokument) => void;
    onDownload: (doc: ProjektDokument) => void;
    onStaende: (doc: ProjektDokument) => void;
}

export function DokumentGruppenKarte({
    label,
    hinweis,
    zusatzAnzahl = 0,
    vorDateien,
    documents,
    isExpanded,
    isUploading,
    deletingIds,
    onToggle,
    onUpload,
    onDelete,
    onOpen,
    onDownload,
    onStaende,
}: DokumentGruppenKarteProps) {
    const { getRootProps, getInputProps, isDragActive } = useDropzone({
        onDrop: onUpload,
        noClick: true,
        noKeyboard: true,
    });

    return (
        <div className="bg-white rounded-xl border border-slate-200 overflow-hidden">
            {/* Header */}
            <button
                onClick={onToggle}
                className="w-full flex items-center justify-between px-4 py-3 bg-slate-50 hover:bg-slate-100 transition-colors"
            >
                <div className="flex items-center gap-3">
                    {isExpanded ? (
                        <ChevronDown className="w-5 h-5 text-slate-500" />
                    ) : (
                        <ChevronRight className="w-5 h-5 text-slate-500" />
                    )}
                    <FolderOpen className="w-5 h-5 text-rose-500" />
                    <span className="font-medium text-slate-900">{label}</span>
                    <span className="text-sm text-slate-500">({documents.length + zusatzAnzahl})</span>
                    {hinweis && <span className="text-sm text-slate-500">{hinweis}</span>}
                </div>
            </button>

            {isExpanded && vorDateien}

            {/* Content */}
            {isExpanded && (
                <div
                    {...getRootProps()}
                    className={cn(
                        "p-4 transition-colors min-h-[120px]",
                        isDragActive && "bg-rose-50 ring-2 ring-rose-300 ring-inset"
                    )}
                >
                    <input {...getInputProps()} />

                    {/* Upload Bereich */}
                    {isUploading ? (
                        <div className="flex items-center justify-center py-8">
                            <div className="text-rose-600 font-medium animate-pulse">
                                Wird hochgeladen...
                            </div>
                        </div>
                    ) : isDragActive ? (
                        <div className="flex flex-col items-center justify-center py-8 text-rose-600">
                            <Upload className="w-12 h-12 mb-2" />
                            <p className="font-medium">Dateien hier ablegen</p>
                        </div>
                    ) : documents.length === 0 ? (
                        <DokumentAblage onUpload={onUpload} />
                    ) : (
                        <div className="space-y-4">
                            {/* Dokumente Grid */}
                            <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-4 lg:grid-cols-5 xl:grid-cols-6 gap-4">
                                {documents.map(doc => (
                                    <ProjektDokumentKarte
                                        key={doc.id}
                                        doc={doc}
                                        isDeleting={deletingIds.has(doc.id)}
                                        onDelete={() => onDelete(doc)}
                                        onOpen={() => onOpen(doc)}
                                        onDownload={() => onDownload(doc)}
                                        onStaende={() => onStaende(doc)}
                                    />
                                ))}
                            </div>

                            {/* Weitere Dateien hinzufügen */}
                            <DokumentAblage onUpload={onUpload} compact />
                        </div>
                    )}
                </div>
            )}
        </div>
    );
}
