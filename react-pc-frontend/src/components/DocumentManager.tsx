import { useState } from 'react';
import { cn } from '../lib/utils';
import type { ProjektDokument } from '../types';
import { DOKUMENT_GRUPPEN } from '../types';
import { DokumentGruppenKarte } from './projektDokumente/DokumentGruppenKarte';
import { ProjektDokumentVorschau } from './projektDokumente/ProjektDokumentVorschau';
import { ladeDokumentHerunter, oeffneDokumentExtern } from './projektDokumente/dokumentOeffnen';
import { gruppiereDokumente, isImageFile, openViaNetworkPath, shouldOpenViaNetwork } from './projektDokumente/projektDokumentArt';
import { DateiStaendePanel } from './projektDokumente/staende/DateiStaendePanel';
import { StaendeHochladenDialog } from './projektDokumente/staende/StaendeHochladenDialog';
import { useStaendeFrage } from './projektDokumente/staende/useStaendeFrage';
import { LADEFEHLER_DOKUMENTE, useProjektDokumente } from './projektDokumente/useProjektDokumente';
import { VerbindungsHinweis } from './ui/lade-anzeige';
import { ProjektZeugnisse } from '../features/zeugnisse/ProjektZeugnisse';
import { useProjektZeugnisse } from '../features/zeugnisse/useProjektZeugnisse';

interface DocumentManagerProps {
    projektId?: number;
    anfrageId?: number;
    className?: string;
}

/**
 * Dateien eines Projekts bzw. einer Anfrage in Gruppen („Bilder“, „Planungsdokumente“ …).
 * Setzt nur zusammen; Teile und Logik liegen in `components/projektDokumente/`.
 */
export default function DocumentManager({ projektId, anfrageId, className }: DocumentManagerProps) {
    const { documents, loading, fehler, neuLaden, uploadingGroups, deletingIds, hochladen, loeschen, merkeStaende } = useProjektDokumente({ projektId, anfrageId });
    const zeugnisse = useProjektZeugnisse(projektId ?? null);
    const [expandedGroups, setExpandedGroups] = useState<Set<string>>(new Set());
    const [previewDoc, setPreviewDoc] = useState<ProjektDokument | null>(null);

    const [staendeDoc, setStaendeDoc] = useState<ProjektDokument | null>(null);
    const staendeFrage = useStaendeFrage(hochladen);

    const groupedDocuments = gruppiereDokumente(documents);

    const toggleGroup = (group: string) => {
        setExpandedGroups(prev => {
            const newSet = new Set(prev);
            if (newSet.has(group)) {
                newSet.delete(group);
            } else {
                newSet.add(group);
            }
            return newSet;
        });
    };

    // Öffnen im Preview-Modal oder über Netzwerkpfad
    const handleOpen = (doc: ProjektDokument) => {
        // Excel, SZA, TCD über Netzwerkpfad öffnen, ohne Netzwerkpfad herunterladen
        if (shouldOpenViaNetwork(doc)) {
            if (!openViaNetworkPath(doc)) ladeDokumentHerunter(doc);
            return;
        }
        setPreviewDoc(doc);
    };

    if (loading) {
        return (
            <div className={cn("flex items-center justify-center py-12", className)}>
                <div className="text-slate-500">Dokumente werden geladen...</div>
            </div>
        );
    }

    if (fehler) {
        return (
            <div className={cn("flex justify-center py-12", className)}>
                <VerbindungsHinweis text={LADEFEHLER_DOKUMENTE} onErneut={() => void neuLaden()} />
            </div>
        );
    }

    return (
        <div className={cn("space-y-4", className)}>
            {DOKUMENT_GRUPPEN.map(({ value: gruppe, label, hinweis }) => (
                <DokumentGruppenKarte
                    key={gruppe}
                    label={label}
                    hinweis={hinweis}
                    zusatzAnzahl={gruppe === 'DOKUMENTATION_1090' ? zeugnisse.liste.gesamt : 0}
                    vorDateien={gruppe === 'DOKUMENTATION_1090' && projektId != null && zeugnisse.sichtbar
                        ? <ProjektZeugnisse stand={zeugnisse} projektId={projektId} /> : undefined}
                    documents={groupedDocuments[gruppe] || []}
                    isExpanded={expandedGroups.has(gruppe)}
                    isUploading={uploadingGroups.has(gruppe)}
                    deletingIds={deletingIds}
                    onToggle={() => toggleGroup(gruppe)}
                    onUpload={(files) => staendeFrage.hochladen(files, gruppe)}
                    onDelete={loeschen}
                    onOpen={handleOpen}
                    onDownload={ladeDokumentHerunter}
                    onStaende={setStaendeDoc}
                />
            ))}

            {staendeFrage.dateien && (
                <StaendeHochladenDialog
                    dateien={staendeFrage.dateien}
                    onHochladen={staendeFrage.antworte}
                    onAbbrechen={staendeFrage.abbrechen}
                />
            )}

            {staendeDoc?.gespeicherterDateiname && (
                <DateiStaendePanel
                    key={staendeDoc.id}
                    doc={staendeDoc}
                    dateiname={staendeDoc.gespeicherterDateiname}
                    onAktiv={merkeStaende}
                    onSchliessen={() => setStaendeDoc(null)}
                />
            )}

            {previewDoc && (
                <ProjektDokumentVorschau
                    doc={previewDoc}
                    onClose={() => setPreviewDoc(null)}
                    onOpenExternal={() => oeffneDokumentExtern(previewDoc)}
                    onDownload={() => ladeDokumentHerunter(previewDoc)}
                    allImageDocs={documents.filter(d => isImageFile(d))}
                />
            )}
        </div>
    );
}

export { DocumentManager };
