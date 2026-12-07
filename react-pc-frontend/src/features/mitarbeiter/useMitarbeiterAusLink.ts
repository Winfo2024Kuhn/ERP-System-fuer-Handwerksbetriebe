import { useEffect, useRef } from 'react';
import { useSearchParams } from 'react-router-dom';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { ladeEinenMitarbeiter } from './mitarbeiterSeite';
import type { Mitarbeiter } from './mitarbeiterTypen';

/**
 * Öffnet eine Person aus einem Link (`/mitarbeiter?mitarbeiterId=3&feld=…`). Sie wird einzeln geladen,
 * weil die Übersicht nur eine Seite kennt. Danach fallen `mitarbeiterId` und `feld` per `replace` aus der
 * Adresse (Seite und Suche der Übersicht bleiben). `oeffne` bekommt das Feld, das den Fokus bekommen soll.
 */
export function useMitarbeiterAusLink(oeffne: (mitarbeiter: Mitarbeiter, feld: string | null) => void): void {
    const [parameter, setParameter] = useSearchParams();
    const zeigeFehler = useToast().error;
    const oeffneRef = useRef(oeffne);
    useEffect(() => { oeffneRef.current = oeffne; }, [oeffne]);
    const id = parameter.get('mitarbeiterId');
    const zielFeld = parameter.get('feld');

    useEffect(() => {
        if (!id) return;
        const abbruch = new AbortController();
        const linkEntfernen = () => setParameter(alt => {
            const neu = new URLSearchParams(alt);
            neu.delete('mitarbeiterId');
            neu.delete('feld');
            return neu;
        }, { replace: true });
        ladeEinenMitarbeiter(id, abbruch.signal)
            .then(person => {
                if (abbruch.signal.aborted) return;
                oeffneRef.current(person, zielFeld);
                linkEntfernen();
            })
            .catch((err: unknown) => {
                if (abbruch.signal.aborted) return;
                zeigeFehler(fehlerText(err, 'Der Mitarbeiter konnte nicht geladen werden.'));
                linkEntfernen();
            });
        return () => abbruch.abort();
    }, [id, zielFeld, setParameter, zeigeFehler]);
}
