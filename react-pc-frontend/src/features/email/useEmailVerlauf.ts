import { useVerlauf } from './useVerlauf';

/**
 * Verlauf der gewählten Mail im E-Mail-Center. `laedt` heißt: noch nichts zu zeigen. Ist `verlauf` danach
 * leer (nichts geladen, oder die Mail ist weg oder gesperrt), zeigt die Spalte den Hinweis.
 */
export function useEmailVerlauf(emailId: number | undefined) {
    const { verlauf, laedt, neuLaden } = useVerlauf(emailId ?? null);
    return { verlauf, laedt: laedt && !verlauf, neuLaden };
}
