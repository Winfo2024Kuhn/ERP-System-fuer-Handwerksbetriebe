import { useNavigationsSperre } from '../hooks/useNavigationsSperre';

/**
 * Hält „Zurück“ im Browser und Seitenwechsel an, solange ein Fenster ungespeicherte Eingaben hat.
 * Eigene Komponente, damit sie nur dann eingehängt ist: Der Router kennt immer nur eine Sperre,
 * eine ruhende im inneren Fenster würde die des äußeren aushebeln.
 */
export function WechselSperre({ aktiv = () => true, frage }: { aktiv?: () => boolean; frage: () => Promise<boolean> }) {
    useNavigationsSperre({ sperren: aktiv, entscheiden: () => frage(), beimSchliessenWarnen: true });
    return null;
}
