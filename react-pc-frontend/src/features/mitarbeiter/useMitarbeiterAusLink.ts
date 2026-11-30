import { useEffect, useRef } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useToast } from '../../components/ui/toast';

/**
 * Öffnet eine Person aus einem Link (`/mitarbeiter?mitarbeiterId=3&feld=…`)
 * genau einmal, sobald die Liste geladen ist, und nimmt die Parameter danach
 * per `replace` aus der Adresse. `oeffne` bekommt das Feld, das den Fokus
 * bekommen soll (`null`, wenn der Link keines nennt).
 */
export function useMitarbeiterAusLink<T extends { id: number }>(liste: T[], oeffne: (mitarbeiter: T, feld: string | null) => void): void {
    const [parameter, setParameter] = useSearchParams();
    const zeigeFehler = useToast().error;
    const oeffneRef = useRef(oeffne);
    useEffect(() => { oeffneRef.current = oeffne; }, [oeffne]);
    const id = parameter.get('mitarbeiterId');
    const zielFeld = parameter.get('feld');

    useEffect(() => {
        if (!id || liste.length === 0) return;
        const person = liste.find(m => String(m.id) === id);
        if (person) {
            oeffneRef.current(person, zielFeld);
        } else {
            zeigeFehler('Diesen Mitarbeiter gibt es nicht mehr.');
        }
        setParameter(alt => {
            const neu = new URLSearchParams(alt);
            neu.delete('mitarbeiterId');
            neu.delete('feld');
            return neu;
        }, { replace: true });
    }, [id, zielFeld, liste, setParameter, zeigeFehler]);
}
