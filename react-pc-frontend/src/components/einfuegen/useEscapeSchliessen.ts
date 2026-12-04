import { useEffect } from 'react';
import { obersteModaleEbene } from '../../lib/modalEbene';

/**
 * Escape schließt ein Auswahlfenster zum Einfügen. Weil die Fenster nach dem
 * Einfügen offen bleiben, kann darüber eine Rückfrage liegen (z. B. „Kategorie
 * dem Projekt zuordnen?“). Ist eine modale Ebene (`role="dialog"`,
 * `aria-modal="true"`) offen, gehört Escape ihr und das Fenster darunter bleibt.
 */
export function useEscapeSchliessen(onClose: () => void): void {
    useEffect(() => {
        const beiTaste = (e: KeyboardEvent) => {
            if (e.key !== 'Escape' || e.defaultPrevented) return;
            if (obersteModaleEbene()) return;
            onClose();
        };
        window.addEventListener('keydown', beiTaste);
        return () => window.removeEventListener('keydown', beiTaste);
    }, [onClose]);
}
