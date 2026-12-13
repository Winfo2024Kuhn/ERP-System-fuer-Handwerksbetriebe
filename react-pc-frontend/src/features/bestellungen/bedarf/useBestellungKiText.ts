import { useState } from 'react';
import type { RefObject } from 'react';
import { useToast } from '../../../components/ui/toast';
import { formuliereMitKi, setzeEditorHtml } from '../../email/mailEditorHtml';

interface Optionen {
    editorRef: RefObject<HTMLDivElement | null>;
    /** Zuletzt gemerkter Text, falls der Editor (noch) leer ist. */
    body: string;
    signatur: string;
    lieferantName: string;
    setBody: (html: string) => void;
}

/** KI-Formulierung im Bestell-Dialog: gleicher Ablauf wie im E-Mail-Formular, die Signatur bleibt stehen. */
export function useBestellungKiText({ editorRef, body, signatur, lieferantName, setBody }: Optionen) {
    const toast = useToast();
    const [formuliert, setFormuliert] = useState(false);

    const formulieren = async () => {
        setFormuliert(true);
        try {
            const ergebnis = await formuliereMitKi(editorRef.current?.innerHTML || body, {
                kontext: `Bestellung beim Lieferanten ${lieferantName}`,
                ersatzSignaturHtml: signatur,
            });
            if (ergebnis.status === 'kein-text') {
                toast.warning('Bitte zuerst eine Nachricht schreiben.');
                return;
            }
            if (ergebnis.status === 'kein-vorschlag') {
                toast.warning('Die KI hat keine andere Formulierung geliefert.');
                return;
            }
            if (ergebnis.status === 'abgelehnt') {
                toast.error(ergebnis.meldung);
                return;
            }
            setBody(setzeEditorHtml(editorRef.current, ergebnis.html));
        } catch (err) {
            console.error('KI-Formulierung fehlgeschlagen:', err);
            toast.error('Formulierung fehlgeschlagen. Bitte erneut versuchen.');
        } finally {
            setFormuliert(false);
        }
    };

    return { formuliert, formulieren, zuruecksetzen: () => setFormuliert(false) };
}
