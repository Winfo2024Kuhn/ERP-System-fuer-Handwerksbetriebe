import { useState } from 'react';
import { Download, ExternalLink, File, Trash2 } from 'lucide-react';
import { Button } from '../ui/button';
import { ThumbnailImage } from '../ui/ThumbnailImage';
import { cn } from '../../lib/utils';
import { dateiSymbolUrl } from '../../lib/dateiSymbol';
import type { ProjektDokument } from '../../types';
import { isImageFile } from './projektDokumentArt';

/** Quadratische Kachel eines Dokuments mit Vorschaubild, Aktionen beim Überfahren und Dateiname. */
interface ProjektDokumentKarteProps {
    doc: ProjektDokument;
    isDeleting: boolean;
    onDelete: () => void;
    onOpen: () => void;
    onDownload: () => void;
}

export function ProjektDokumentKarte({ doc, isDeleting, onDelete, onOpen, onDownload }: ProjektDokumentKarteProps) {
    const [showActions, setShowActions] = useState(false);
    const isImage = isImageFile(doc);
    const iconUrl = dateiSymbolUrl(doc.originalDateiname);

    return (
        <div className="flex flex-col">
            {/* Quadratische Karte */}
            <div
                className={cn(
                    "relative aspect-square bg-white rounded-lg border border-slate-200 overflow-hidden group cursor-pointer transition-[box-shadow,border-color] hover:shadow-md hover:border-rose-300",
                    isDeleting && "opacity-50 pointer-events-none"
                )}
                onMouseEnter={() => setShowActions(true)}
                onMouseLeave={() => setShowActions(false)}
                onClick={onOpen}
            >
                {/* Thumbnail / Icon */}
                <div className="absolute inset-0 flex items-center justify-center p-3">
                    {isImage ? (
                        <ThumbnailImage
                            src={doc.thumbnailUrl || doc.url}
                            fallbackSrc={doc.url}
                            alt={doc.originalDateiname}
                            className="object-cover rounded"
                        />
                    ) : iconUrl ? (
                        <img
                            src={iconUrl}
                            alt={doc.originalDateiname}
                            className="w-16 h-16 object-contain"
                            loading="lazy"
                        />
                    ) : (
                        <File className="w-12 h-12 text-slate-400" />
                    )}
                </div>

                {/* Actions Overlay */}
                {showActions && (
                    <div
                        className="absolute inset-0 bg-slate-900/60 flex items-center justify-center gap-2"
                        onClick={(e) => e.stopPropagation()}
                    >
                        <Button
                            size="sm"
                            variant="ghost"
                            className="h-8 w-8 p-0 bg-white/90 hover:bg-white text-slate-700"
                            onClick={onOpen}
                            title="Öffnen"
                            aria-label={`${doc.originalDateiname} öffnen`}
                        >
                            <ExternalLink className="w-4 h-4" />
                        </Button>
                        <Button
                            size="sm"
                            variant="ghost"
                            className="h-8 w-8 p-0 bg-white/90 hover:bg-white text-slate-700"
                            onClick={onDownload}
                            title="Herunterladen"
                            aria-label={`${doc.originalDateiname} herunterladen`}
                        >
                            <Download className="w-4 h-4" />
                        </Button>
                        <Button
                            size="sm"
                            variant="ghost"
                            className="h-8 w-8 p-0 bg-white/90 hover:bg-red-50 text-red-600"
                            onClick={onDelete}
                            title="Löschen"
                            aria-label={`${doc.originalDateiname} löschen`}
                            disabled={isDeleting}
                        >
                            <Trash2 className="w-4 h-4" />
                        </Button>
                    </div>
                )}

                {/* Loading Overlay */}
                {isDeleting && (
                    <div className="absolute inset-0 bg-white/80 flex items-center justify-center">
                        <div className="text-sm text-slate-500">Wird gelöscht...</div>
                    </div>
                )}
            </div>

            {/* Dateiname darunter – in der schmalen Kachel gewollt gekürzt, voller Name per Tooltip und in der Vorschau */}
            <p
                className="mt-2 text-xs text-slate-700 text-center truncate px-1"
                title={doc.originalDateiname}
                data-kuerzung-erlaubt=""
            >
                {doc.originalDateiname}
            </p>
            {/* Upload-Datum und Uploader-Info */}
            <p className="text-[10px] text-slate-400 text-center truncate px-1">
                {doc.uploadDatum && new Date(doc.uploadDatum).toLocaleDateString('de-DE')}
                {(doc.uploadedByVorname || doc.uploadedByNachname) && (
                    <span> • {doc.uploadedByVorname} {doc.uploadedByNachname}</span>
                )}
            </p>
        </div>
    );
}
