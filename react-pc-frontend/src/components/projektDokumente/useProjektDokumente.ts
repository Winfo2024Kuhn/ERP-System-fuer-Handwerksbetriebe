import { useCallback, useEffect, useState } from 'react';
import { useConfirm } from '../ui/confirm-dialog';
import { useToast } from '../ui/toast';
import { apiAnfrage, fehlerText } from '../../lib/apiFehler';
import { mergeUploadedDokumente } from '../../lib/optimisticUploads';
import type { DokumentGruppe, ProjektDokument } from '../../types';
import { staendeFehlenText } from './staende/dateiStaende';

/** So lange bleibt die Warnung zu fehlenden Ständen stehen; sie ist länger als übliche Meldungen. */
const STAENDE_WARNUNG_MS = 12_000;

export const LADEFEHLER_DOKUMENTE = 'Dokumente konnten nicht geladen werden.';
const LOESCHFEHLER = 'Fehler beim Löschen der Datei';

interface Bezug {
    projektId?: number;
    anfrageId?: number;
}

/**
 * Dokumente eines Projekts bzw. einer Anfrage (`/api/projekte|anfragen/{id}/dokumente`):
 * laden, je Gruppe hochladen (neue Dateien sofort sichtbar, danach still neu laden)
 * und nach Rückfrage löschen. Fehler als Toast; ein Ladefehler setzt zusätzlich `fehler`.
 */
export function useProjektDokumente({ projektId, anfrageId }: Bezug) {
    const toast = useToast();
    const confirmDialog = useConfirm();
    const [documents, setDocuments] = useState<ProjektDokument[]>([]);
    const [loading, setLoading] = useState(() => Boolean(projektId || anfrageId));
    const [uploadingGroups, setUploadingGroups] = useState<Set<string>>(new Set());
    const [deletingIds, setDeletingIds] = useState<Set<number>>(new Set());
    const [fehler, setFehler] = useState(false);

    const entityId = projektId || anfrageId;
    const apiBasePath = anfrageId
        ? `/api/anfragen/${entityId}/dokumente`
        : `/api/projekte/${entityId}/dokumente`;

    // Anderes Projekt / andere Anfrage: Ladezustand beim Rendern anpassen.
    const ladeSchluessel = entityId ? apiBasePath : null;
    const [ladeSchluesselVorher, setLadeSchluesselVorher] = useState(ladeSchluessel);
    if (ladeSchluessel !== ladeSchluesselVorher) {
        setLadeSchluesselVorher(ladeSchluessel);
        if (ladeSchluessel) {
            setLoading(true);
        } else {
            setDocuments([]);
            setLoading(false);
        }
    }

    // Dokumente laden (den Ladezustand zu Beginn setzt der Aufrufer)
    const loadDocuments = useCallback((options?: { preserveLoading?: boolean }) => {
        if (!entityId) return Promise.resolve();
        return fetch(apiBasePath)
            .then(res => {
                if (!res.ok) throw new Error('Fehler beim Laden der Dokumente');
                return res.json();
            })
            .then((data: ProjektDokument[]) => {
                setDocuments(data);
                setFehler(false);
            })
            .catch(err => {
                console.error('Fehler beim Laden der Dokumente:', err);
                setFehler(true);
                toast.error(LADEFEHLER_DOKUMENTE);
            })
            .finally(() => {
                if (!options?.preserveLoading) {
                    setLoading(false);
                }
            });
    }, [entityId, apiBasePath, toast]);

    /** „Erneut versuchen“: mit Ladehinweis neu laden. */
    const neuLaden = useCallback(() => {
        setLoading(true);
        return loadDocuments();
    }, [loadDocuments]);

    useEffect(() => {
        void loadDocuments();
    }, [loadDocuments]);

    /** `mitStaenden`: Der Server hebt für passende Dateien frühere Stände auf. */
    const hochladen = async (files: File[], gruppe: DokumentGruppe, mitStaenden = false) => {
        if (files.length === 0) return;
        setUploadingGroups(prev => new Set(prev).add(gruppe));
        try {
            const formData = new FormData();
            files.forEach(file => formData.append('datei', file));
            // Den Hochlader ermittelt der Server aus der Anmeldung.
            const res = await fetch(`${apiBasePath}?gruppe=${gruppe}${mitStaenden ? '&staende=true' : ''}`, { method: 'POST', body: formData });
            if (!res.ok) throw new Error('Upload fehlgeschlagen');
            const uploadedDokumente = await res.json() as ProjektDokument[];
            setDocuments(prev => mergeUploadedDokumente(prev, uploadedDokumente));
            void loadDocuments({ preserveLoading: true });
            const warnung = mitStaenden ? staendeFehlenText(uploadedDokumente) : null;
            if (warnung) toast.warning(warnung, STAENDE_WARNUNG_MS);
        } catch (err) {
            console.error('Fehler beim Upload:', err);
            toast.error('Fehler beim Hochladen der Dateien');
        } finally {
            setUploadingGroups(prev => {
                const newSet = new Set(prev);
                newSet.delete(gruppe);
                return newSet;
            });
        }
    };

    const loeschen = async (doc: ProjektDokument) => {
        if (!await confirmDialog({ title: "Datei löschen", message: `Willst du "${doc.originalDateiname}" wirklich löschen?${doc.staendeAktiv ? ' Die aufgehobenen früheren Stände werden mitgelöscht.' : ''}`, variant: "danger", confirmLabel: "Löschen" })) return;
        setDeletingIds(prev => new Set(prev).add(doc.id));
        try {
            await apiAnfrage(`${apiBasePath}/${doc.id}`, { method: 'DELETE' }, LOESCHFEHLER);
            setDocuments(prev => prev.filter(d => d.id !== doc.id));
        } catch (err) {
            console.error('Fehler beim Löschen:', err);
            toast.error(fehlerText(err, LOESCHFEHLER));
        } finally {
            setDeletingIds(prev => {
                const newSet = new Set(prev);
                newSet.delete(doc.id);
                return newSet;
            });
        }
    };

    /** Übernimmt nur das Kennzeichen „Stände an“, ohne die ganze Liste neu zu laden. */
    const merkeStaende = useCallback((dokumentId: number, aktiv: boolean) => {
        setDocuments(prev => prev.map(d => (d.id === dokumentId ? { ...d, staendeAktiv: aktiv } : d)));
    }, []);

    return { documents, loading, fehler, neuLaden, uploadingGroups, deletingIds, hochladen, loeschen, merkeStaende };
}
