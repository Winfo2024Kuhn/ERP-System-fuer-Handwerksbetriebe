import { useCallback, useEffect, useRef, useState, type RefObject } from 'react';
import { sanitizeHtml } from '../../../lib/htmlSanitizer';
import { aktuellesFrontendProfil } from '../../../lib/frontendProfil';
import type { KiBezug } from '../ki/kiBezug';
import { baueAntwortAnfrage, setzeAntwortEin } from '../ki/kiAntworten';
import { offeneLuecken } from '../ki/luecken';
import { useKiText } from '../ki/useKiText';
import { hatSignaturRahmen, hatZitat, hatZitiertenVerlauf, ladeStandardSignatur, setzeEditorHtml } from '../mailEditorHtml';
import { markiereStammtext } from '../stammtext';

interface NachrichtOptionen {
    editorRef: RefObject<HTMLDivElement | null>;
    initialBody: string;
    /** Zitat für Antworten – kommt nach der Signatur (Text → Signatur → Zitat). */
    replyQuote?: string;
    initialDraftId?: number;
    betreff: string;
    /** Vorgang und Empfänger: Deren Angaben tauscht das Backend aus, bevor Text an die KI geht. */
    bezug: KiBezug | undefined;
    markDirty: () => void;
    setError: (meldung: string | null) => void;
}

/**
 * Inhalt des Nachrichtenfelds: Startinhalt mit Signatur (und Zitat bei
 * Antworten), Wiederherstellen eines Entwurfs, KI-Hilfe. Mitgegebener Text gilt als
 * Vorlage und bleibt der KI verborgen (siehe `stammtext.ts`). Das Feld selbst ist
 * ungesteuert; `body` spiegelt es für Entwurf und Versand.
 */
export function useNachricht({
    editorRef, initialBody, replyQuote, initialDraftId, betreff, bezug, markDirty, setError,
}: NachrichtOptionen) {
    // Bringt der Startinhalt seine Signatur schon mit (z. B. aus dem Dokument-Editor),
    // steht der Text sofort fest; sonst ergänzt der Mount-Effekt die Signatur.
    // Einmal beim Öffnen prüfen, nicht bei jedem Tastendruck (die Prüfung parst das HTML).
    const [startHatSignatur] = useState(() => hatSignaturRahmen(initialBody));
    // Ein Entwurf bringt seine Marken schon mit; neu markiert wird nur eine frische Vorlage.
    const [startText] = useState(() => (initialDraftId ? initialBody : markiereStammtext(sanitizeHtml(initialBody))));
    const [body, setBody] = useState<string>(startText);
    /** Steht eine zitierte Vorgänger-Mail im Feld? */
    const [mitZitat, setMitZitat] = useState(false);
    const [signature, setSignature] = useState('');
    const uebernimm = useCallback((html: string) => {
        setBody(html);
        setMitZitat(hatZitiertenVerlauf(html));
    }, []);

    const loadSignature = useCallback(() =>
        ladeStandardSignatur(aktuellesFrontendProfil()?.id).then(sig => {
            if (sig) setSignature(sig);
            return sig;
        }), []);

    // Startinhalt – nur einmal beim Öffnen.
    useEffect(() => {
        if (initialDraftId) return;
        if (replyQuote) {
            // Antwort: Schreibbereich → Signatur → Zitat, Cursor an den Anfang.
            loadSignature().then(sig => {
                uebernimm(setzeEditorHtml(editorRef.current, `<p><br></p>${sig}<br>${replyQuote}`));
                if (!editorRef.current) return;
                const range = document.createRange();
                range.setStart(editorRef.current, 0);
                range.collapse(true);
                const auswahl = window.getSelection();
                auswahl?.removeAllRanges();
                auswahl?.addRange(range);
            });
        } else if (!initialBody) {
            loadSignature().then(sig => uebernimm(setzeEditorHtml(editorRef.current, `<p><br></p>${sig}`)));
        } else if (startHatSignatur) {
            // Signatur steckt schon drin (z. B. aus dem Dokument-Editor).
            uebernimm(setzeEditorHtml(editorRef.current, startText));
        } else {
            loadSignature().then(sig => uebernimm(setzeEditorHtml(editorRef.current, `${startText}${sig}`)));
        }
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, []);

    // Ein geladener Entwurf kommt ins Feld, sobald es nach der Ladeanzeige wieder da ist.
    // Nur das Wiederherstellen darf den Inhalt ersetzen; Tastendrücke behalten ihren Cursor.
    const entwurfOffen = useRef(false);
    useEffect(() => {
        if (!entwurfOffen.current || !editorRef.current) return;
        entwurfOffen.current = false;
        setzeEditorHtml(editorRef.current, body);
    });

    const entwurfEinsetzen = (html: string) => {
        entwurfOffen.current = true;
        uebernimm(sanitizeHtml(html));
    };

    const beimTippen = () => {
        markDirty();
        setBody(editorRef.current?.innerHTML || '');
        setMitZitat(!!editorRef.current && hatZitat(editorRef.current));
    };

    /** Aktueller Inhalt des Felds (Versand, KI-Prüfung), sonst der zuletzt gespiegelte. */
    const aktuellesHtml = () => editorRef.current?.innerHTML || body;

    const kiGeaendert = useCallback((html: string) => { markDirty(); uebernimm(html); }, [markDirty, uebernimm]);
    const ki = useKiText({ editorRef, body, signatur: signature, bezug, onGeaendert: kiGeaendert, setFehler: setError });

    const antwortAnfrage = () => baueAntwortAnfrage(aktuellesHtml(), betreff, bezug);
    const antwortEinsetzen = (antwort: string) => {
        const html = setzeAntwortEin(aktuellesHtml(), antwort, signature);
        const luecken = offeneLuecken(html);
        ki.einsetzen(html, luecken.length ? `Antwort übernommen. Noch offen: ${luecken.join(', ')}` : 'Antwort übernommen.');
    };

    return {
        body, mitZitat, beimTippen, aktuellesHtml, entwurfEinsetzen,
        kiLaeuft: ki.laeuft, formuliere: ki.formuliere, kiRueckgaengig: ki.rueckgaengig, antwortAnfrage, antwortEinsetzen,
    };
}

export type Nachricht = ReturnType<typeof useNachricht>;
