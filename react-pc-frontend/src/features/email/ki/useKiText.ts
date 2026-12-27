import { useCallback, useState, type RefObject } from 'react';
import { useToast } from '../../../components/ui/toast';
import { setzeEditorHtml } from '../mailEditorHtml';
import type { KiBezug } from './kiBezug';
import { formuliereMitKi, meldungZu, type KiStil } from './kiFormulierung';
import { useKiRueckgaengig } from './useKiRueckgaengig';

const KI_FEHLER = 'Der Text konnte nicht verbessert werden. Versuch es noch einmal.';
const ZWISCHENDURCH_GEAENDERT = 'Der Text hat sich inzwischen geändert. Der Vorschlag wurde nicht übernommen.';
/** Die Liste der fehlenden Punkte braucht Zeit zum Lesen. */
const LANGE_MELDUNG_MS = 15_000;

interface Optionen {
    editorRef: RefObject<HTMLDivElement | null>;
    /** Gemerkter Feldinhalt; gilt auch, falls das Feld (noch) leer ist. */
    body: string;
    signatur: string;
    bezug?: KiBezug;
    /** Neuer Feldinhalt nach Vorschlag oder „Rückgängig“. */
    onGeaendert: (html: string) => void;
    /** Zusätzliche Fehlerzeile im Formular; der Toast kommt immer. */
    setFehler?: (meldung: string | null) => void;
}

/** „Text verbessern“ für alle Mail-Editoren: Anfrage, Meldungen, Einsetzen und „Rückgängig“. */
export function useKiText({ editorRef, body, signatur, bezug, onGeaendert, setFehler }: Optionen) {
    const toast = useToast();
    const [laeuft, setLaeuft] = useState(false);
    const lese = useCallback(() => editorRef.current?.innerHTML || '', [editorRef]);
    const setze = useCallback((html: string) => {
        const gesetzt = setzeEditorHtml(editorRef.current, html);
        onGeaendert(editorRef.current ? lese() : gesetzt);
    }, [editorRef, onGeaendert, lese]);
    const { einsetzen, rueckgaengig } = useKiRueckgaengig(lese, setze, body);

    const formuliere = async (stil?: KiStil) => {
        setLaeuft(true);
        setFehler?.(null);
        const start = lese();
        try {
            const ergebnis = await formuliereMitKi(start || body, { bezug, ersatzSignaturHtml: signatur, stil });
            if (!editorRef.current) return; // Formular ist inzwischen zu.
            if (ergebnis.status !== 'ok') {
                const meldung = meldungZu(ergebnis);
                setFehler?.(meldung);
                if (ergebnis.status === 'abgelehnt') toast.error(meldung);
                else toast.warning(meldung, { dauerMs: LANGE_MELDUNG_MS });
            } else if (lese() !== start) {
                toast.warning(ZWISCHENDURCH_GEAENDERT);
            } else {
                einsetzen(ergebnis.html, 'Text verbessert.');
            }
        } catch (err) {
            console.error('Text verbessern fehlgeschlagen:', err);
            if (!editorRef.current) return;
            setFehler?.(KI_FEHLER);
            toast.error(KI_FEHLER);
        } finally {
            setLaeuft(false);
        }
    };

    return {
        laeuft, formuliere, einsetzen,
        /** Letzte KI-Änderung zurücknehmen; `null`, sobald sie nicht mehr unverändert dasteht. Der Knopf verschwindet, deshalb Fokus ins Feld. */
        rueckgaengig: rueckgaengig && (() => { rueckgaengig(); editorRef.current?.focus(); }),
        zuruecksetzen: () => setLaeuft(false),
    };
}
