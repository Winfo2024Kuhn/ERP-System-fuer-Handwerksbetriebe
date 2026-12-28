import { useCallback } from 'react';
import { useVerlauf } from '../useVerlauf';

/**
 * Verlauf der im E-Mail-Reiter geöffneten Mail. `threadLoading` gilt auch beim Neuladen nach einer Antwort
 * oder einem gelöschten Entwurf; ist die Mail weg oder gesperrt, leert sich der Verlauf (der Dialog zeigt den Hinweis).
 */
export function useEmailsTabThread(selectedEmailId: number | null) {
    const { verlauf, laedt, neuLaden } = useVerlauf(selectedEmailId);
    const reloadThread = useCallback(() => { void neuLaden(); }, [neuLaden]);
    return { thread: verlauf, threadLoading: laedt, reloadThread };
}
