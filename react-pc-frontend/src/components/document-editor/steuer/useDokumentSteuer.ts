import { useCallback, useLayoutEffect, useRef } from 'react';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { apiJson } from '../../../lib/apiFehler';
import { steuerAusDokument, type Umsatzsteuer } from '../../../lib/umsatzsteuer';
import type { AusgangsGeschaeftsDokument } from '../../../types';
import { useToast } from '../../ui/toast';

const FEHLER_FIRMA = 'Die Umsatzsteuer konnte nicht geladen werden.';
const FEHLER_DOKUMENT = 'Die Umsatzsteuer zu diesem Dokument fehlt. Öffne das Dokument bitte noch einmal.';

/** Grund an gesperrten Knöpfen, solange die Umsatzsteuer nicht feststeht. */
export const STEUER_FEHLT = 'Geht erst, wenn die Umsatzsteuer geladen ist.';
const STELLT_UM = 'Die Umsatzsteuer wird gerade umgestellt.';
const ERST_UMSTELLEN = 'Stell zuerst oben die Umsatzsteuer um.';

/** Warum PDF, Drucken und E-Mail gerade nicht gehen; null = nichts sperrt. */
export function versandSperre({ steuer, stelltUm, istRechnung, dokument }: {
    steuer: Umsatzsteuer | null;
    stelltUm: boolean;
    istRechnung: boolean;
    dokument: AusgangsGeschaeftsDokument | null;
}): string | null {
    if (!steuer) return STEUER_FEHLT;
    // Sonst entstünde ein PDF mit der alten Umsatzsteuer.
    if (stelltUm) return STELLT_UM;
    // Das Buchen lehnt der Server hier immer ab. Vorher sperren, sonst wäre der Mailtext umsonst getippt.
    return istRechnung && dokument?.steuerartVorschlagGrund === 'VORGANG' ? ERST_UMSTELLEN : null;
}

interface Optionen {
    dokument: AusgangsGeschaeftsDokument | null;
    /** Noch nie gespeichert: Dann gilt die Einstellung der Firma. */
    istNeu: boolean;
    /** Das gespeicherte Dokument wird noch geladen. */
    dokumentLaedt: boolean;
}

/**
 * Umsatzsteuer des geöffneten Dokuments. Gespeicherte Dokumente bringen sie mit, neue
 * nehmen die Einstellung der Firma. Ohne Antwort bleibt `steuer` null: Der Editor nimmt
 * nie still 19 % an, sondern zeigt keine Summe und erzeugt kein PDF.
 */
export function useDokumentSteuer({ dokument, istNeu, dokumentLaedt }: Optionen) {
    const toast = useToast();
    const ausFirmaLesen = istNeu && !dokument;
    const firma = useGeladeneDaten<Umsatzsteuer>(
        ausFirmaLesen ? '/api/firma/umsatzsteuer' : null,
        signal => apiJson<Umsatzsteuer>('/api/firma/umsatzsteuer', { signal }, FEHLER_FIRMA),
        toast.error,
        FEHLER_FIRMA,
    );

    const ausFirma = istNeu && typeof firma.daten?.satz === 'number' ? firma.daten : null;
    const steuer = dokument ? steuerAusDokument(dokument) : ausFirma;
    const laedt = dokumentLaedt || firma.laedt;
    const fehler = steuer || laedt ? null : firma.fehler ?? (ausFirmaLesen ? FEHLER_FIRMA : FEHLER_DOKUMENT);

    // Beim Versand wird vorher gespeichert; dabei kann der Server eine andere Steuerart
    // festlegen als die Firma. Das PDF liest deshalb den neuesten Stand, nicht den des Klicks.
    const steuerRef = useRef(steuer);
    useLayoutEffect(() => {
        steuerRef.current = steuer;
    });
    /** Aktuelle Umsatzsteuer für das PDF; wirft mit lesbarem Grund, solange sie fehlt. */
    const leseSteuer = useCallback((): Umsatzsteuer => {
        if (!steuerRef.current) throw new Error('Die Umsatzsteuer ist noch nicht geladen.');
        return steuerRef.current;
    }, []);

    return { steuer, fehler, leseSteuer, /** Nur bei der Einstellung der Firma; null = hier gibt es nichts neu zu laden. */ neuLaden: ausFirmaLesen ? firma.neuLaden : null };
}
