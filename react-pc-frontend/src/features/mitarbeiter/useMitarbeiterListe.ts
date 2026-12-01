import { useCallback, useEffect, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { MITARBEITER_API, type Abteilung, type Mitarbeiter } from './mitarbeiterTypen';

/** Alle Mitarbeiter und Abteilungen der Seite „Mitarbeiter“; beides lädt beim Öffnen der Seite. */
export function useMitarbeiterListe() {
    const toast = useToast();
    const showError = toast.error;
    const [mitarbeiter, setMitarbeiter] = useState<Mitarbeiter[]>([]);
    const [abteilungen, setAbteilungen] = useState<Abteilung[]>([]);

    // Die Ladefunktionen sind Promise-Ketten: Zustand wird erst gesetzt, wenn die Antwort da ist.
    const ladeMitarbeiter = useCallback(() => fetch(MITARBEITER_API)
        .then(async (res) => {
            if (!res.ok) throw new Error('Mitarbeiter konnten nicht geladen werden.');
            setMitarbeiter(await res.json());
        })
        .catch((error) => {
            console.error('Error loading employees', error);
            showError('Mitarbeiter konnten nicht geladen werden.');
        }), [showError]);

    const ladeAbteilungen = useCallback(() => fetch('/api/abteilungen')
        .then(async (res) => {
            if (!res.ok) throw new Error('Abteilungen konnten nicht geladen werden.');
            setAbteilungen(await res.json());
        })
        .catch((error) => {
            console.error('Error loading departments', error);
            showError('Abteilungen konnten nicht geladen werden.');
        }), [showError]);

    useEffect(() => {
        void ladeMitarbeiter();
        void ladeAbteilungen();
    }, [ladeMitarbeiter, ladeAbteilungen]);

    return { mitarbeiter, setMitarbeiter, abteilungen, ladeMitarbeiter };
}
