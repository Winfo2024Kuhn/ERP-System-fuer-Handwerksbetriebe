import { useLocation, useNavigate, useSearchParams } from 'react-router-dom';

const PARAMETER = 'lieferung';

/**
 * Welche Lieferung offen ist, steht in der Adresse (`?lieferung=71`). So führt ein Link direkt hinein,
 * und die Zurück-Taste schließt sie wieder.
 */
export function useOffeneLieferung() {
    const [parameter, setParameter] = useSearchParams();
    const navigate = useNavigate();
    const { state } = useLocation();
    const roh = parameter.get(PARAMETER) ?? '';
    const offen = /^[1-9]\d{0,14}$/.test(roh) ? Number(roh) : null;

    const setze = (id: number | null) => (bisher: URLSearchParams) => {
        const neu = new URLSearchParams(bisher);
        if (id === null) neu.delete(PARAMETER);
        else neu.set(PARAMETER, String(id));
        return neu;
    };
    return {
        offen,
        oeffne: (id: number) => setParameter(setze(id), { state: { ausListe: true } }),
        schliesse: () => {
            // Aus der Liste geöffnet: zurück, damit im Verlauf des Browsers kein Rest bleibt. Über einen Link gekommen: hierbleiben
            if ((state as { ausListe?: boolean } | null)?.ausListe) navigate(-1);
            else setParameter(setze(null), { replace: true });
        },
    };
}
