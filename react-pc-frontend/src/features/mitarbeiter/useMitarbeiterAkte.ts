import { useState } from 'react';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { MITARBEITER_API, type MitarbeiterDokument, type MitarbeiterNotiz } from './mitarbeiterTypen';

/**
 * Dokumente eines Mitarbeiters: laden beim Öffnen der Person, hochladen in die
 * Gruppe „Diverse Dokumente“ und danach neu laden. Fehler immer als Toast.
 */
export function useMitarbeiterDokumente() {
    const toast = useToast();
    const [dokumente, setDokumente] = useState<MitarbeiterDokument[]>([]);

    const laden = async (id: number) => {
        try {
            const res = await fetch(`${MITARBEITER_API}/${id}/dokumente`);
            if (!res.ok) throw new Error('Dokumente konnten nicht geladen werden.');
            setDokumente(await res.json());
        } catch (error) {
            console.error('Error loading documents', error);
            toast.error('Dokumente konnten nicht geladen werden.');
        }
    };

    const hochladen = async (id: number, datei: File) => {
        const daten = new FormData();
        daten.append('datei', datei);
        daten.append('gruppe', 'DIVERSE_DOKUMENTE');
        try {
            const res = await fetch(`${MITARBEITER_API}/${id}/dokumente`, { method: 'POST', body: daten });
            if (!res.ok) throw new Error('Dokument konnte nicht hochgeladen werden.');
            void laden(id);
        } catch (error) {
            console.error('Error uploading file', error);
            toast.error('Dokument konnte nicht hochgeladen werden.');
        }
    };

    return { dokumente, laden, hochladen };
}

/**
 * Notizen eines Mitarbeiters samt Entwurf der neuen Notiz. Der Server erwartet
 * den Text als reinen Body. Löschen fragt vorher nach.
 */
export function useMitarbeiterNotizen() {
    const toast = useToast();
    const confirmDialog = useConfirm();
    const [notizen, setNotizen] = useState<MitarbeiterNotiz[]>([]);
    const [entwurf, setEntwurf] = useState('');

    const laden = async (id: number) => {
        try {
            const res = await fetch(`${MITARBEITER_API}/${id}/notizen`);
            if (!res.ok) throw new Error('Notizen konnten nicht geladen werden.');
            setNotizen(await res.json());
        } catch (error) {
            console.error('Error loading notes', error);
            toast.error('Notizen konnten nicht geladen werden.');
        }
    };

    /** true, wenn die Notiz gespeichert ist (dann ist der Entwurf leer). */
    const anlegen = async (mitarbeiterId: number) => {
        if (!entwurf.trim()) return false;
        try {
            const res = await fetch(`${MITARBEITER_API}/${mitarbeiterId}/notizen`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: entwurf.trim(),
            });
            if (!res.ok) throw new Error('Notiz konnte nicht gespeichert werden.');
            void laden(mitarbeiterId);
            setEntwurf('');
            return true;
        } catch (error) {
            console.error('Error creating note', error);
            toast.error('Notiz konnte nicht gespeichert werden.');
            return false;
        }
    };

    const loeschen = async (notizId: number, mitarbeiterId: number) => {
        if (!await confirmDialog({ title: 'Notiz löschen', message: 'Notiz wirklich löschen?', variant: 'danger', confirmLabel: 'Löschen' })) return;
        try {
            const res = await fetch(`${MITARBEITER_API}/notizen/${notizId}`, { method: 'DELETE' });
            if (!res.ok) throw new Error('Notiz konnte nicht gelöscht werden.');
            void laden(mitarbeiterId);
        } catch (error) {
            console.error('Error deleting note', error);
            toast.error('Notiz konnte nicht gelöscht werden.');
        }
    };

    return { notizen, entwurf, setEntwurf, laden, anlegen, loeschen };
}

export type MitarbeiterDokumenteDaten = ReturnType<typeof useMitarbeiterDokumente>;
export type MitarbeiterNotizenDaten = ReturnType<typeof useMitarbeiterNotizen>;
