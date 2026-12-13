import { useDropzone } from 'react-dropzone';
import { Upload } from 'lucide-react';
import { cn } from '../../lib/utils';

/** Ablagefläche einer Dokumentgruppe: groß bei leerer Gruppe, `compact` unter vorhandenen Dateien. */
interface DokumentAblageProps {
    onUpload: (files: File[]) => void;
    compact?: boolean;
}

export function DokumentAblage({ onUpload, compact }: DokumentAblageProps) {
    const { getRootProps, getInputProps, open, isDragActive } = useDropzone({
        onDrop: onUpload,
        noClick: false,
    });

    if (compact) {
        return (
            <div
                {...getRootProps()}
                className={cn(
                    "flex items-center justify-center gap-2 py-3 px-4 border-2 border-dashed rounded-lg cursor-pointer transition-colors",
                    isDragActive
                        ? "border-rose-400 bg-rose-50 text-rose-600"
                        : "border-slate-200 hover:border-rose-300 hover:bg-rose-50 text-slate-500 hover:text-rose-600"
                )}
            >
                <input {...getInputProps()} />
                <Upload className="w-4 h-4" />
                <span className="text-sm">Weitere Dateien hinzufügen</span>
            </div>
        );
    }

    return (
        <div
            {...getRootProps()}
            className={cn(
                "flex flex-col items-center justify-center py-8 border-2 border-dashed rounded-lg cursor-pointer transition-colors",
                isDragActive
                    ? "border-rose-400 bg-rose-50"
                    : "border-slate-200 hover:border-rose-300 hover:bg-rose-50"
            )}
        >
            <input {...getInputProps()} />
            <Upload className={cn(
                "w-10 h-10 mb-3",
                isDragActive ? "text-rose-500" : "text-slate-400"
            )} />
            <p className={cn(
                "font-medium mb-1",
                isDragActive ? "text-rose-600" : "text-slate-600"
            )}>
                Dateien hier ablegen
            </p>
            <p className="text-sm text-slate-500">
                oder{' '}
                <button
                    type="button"
                    onClick={(e) => { e.stopPropagation(); open(); }}
                    className="text-rose-600 hover:underline font-medium"
                >
                    durchsuchen
                </button>
            </p>
        </div>
    );
}
