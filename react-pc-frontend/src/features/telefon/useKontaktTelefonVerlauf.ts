import { useCallback, useEffect, useMemo, useState } from 'react';
import { KONTAKT_SEITENGROESSE, ladeAnrufe, ladeSprachnachrichten, ladeStatus } from './api';
import { kontaktZeilen } from './kontaktZeilen';
import type { AktenTyp, Anrufbeantworter } from './types';
import { useTelefonListe } from './useTelefonListe';

/**
 * Anrufe und Nachrichten eines Kunden bzw. Lieferanten für den Reiter „Anrufe“ der Akte.
 * Beide Listen kommen seitenweise über den gemeinsamen Baustein; „Mehr laden“ holt bei
 * beiden die nächste Seite, solange eine noch mehr hat. Die Zeitleiste baut `kontaktZeilen`.
 */
export function useKontaktTelefonVerlauf(typ: AktenTyp, kontaktId: number) {
    const filter = useMemo(() => (typ === 'KUNDE' ? { kundeId: kontaktId } : { lieferantId: kontaktId }), [typ, kontaktId]);
    const schluessel = `${typ}:${kontaktId}`;

    const anrufe = useTelefonListe(schluessel,
        useCallback((seite: number, signal: AbortSignal) => ladeAnrufe(filter, seite, KONTAKT_SEITENGROESSE, signal), [filter]));
    const nachrichten = useTelefonListe(schluessel,
        useCallback((seite: number, signal: AbortSignal) => ladeSprachnachrichten(filter, seite, KONTAKT_SEITENGROESSE, signal), [filter]));

    // Nur für die Namen der Anrufbeantworter – ohne geht es auch.
    const [anrufbeantworter, setAnrufbeantworter] = useState<Anrufbeantworter[]>([]);
    useEffect(() => {
        let aktiv = true;
        ladeStatus().then((status) => { if (aktiv) setAnrufbeantworter(status.anrufbeantworter); }).catch(() => undefined);
        return () => { aktiv = false; };
    }, []);

    const anrufeMehr = anrufe.eintraege.length < anrufe.gesamt;
    const nachrichtenMehr = nachrichten.eintraege.length < nachrichten.gesamt;
    const zeilen = useMemo(
        () => kontaktZeilen(anrufe.eintraege, nachrichten.eintraege, { anrufeMehr, nachrichtenMehr }),
        [anrufe.eintraege, nachrichten.eintraege, anrufeMehr, nachrichtenMehr],
    );

    const { mehrLaden: anrufeMehrLaden, neuLaden: anrufeNeuLaden } = anrufe;
    const { mehrLaden: nachrichtenMehrLaden, neuLaden: nachrichtenNeuLaden } = nachrichten;
    const mehrLaden = useCallback(() => {
        if (anrufeMehr) anrufeMehrLaden();
        if (nachrichtenMehr) nachrichtenMehrLaden();
    }, [anrufeMehr, nachrichtenMehr, anrufeMehrLaden, nachrichtenMehrLaden]);
    const neuLaden = useCallback(() => {
        anrufeNeuLaden();
        nachrichtenNeuLaden();
    }, [anrufeNeuLaden, nachrichtenNeuLaden]);

    return {
        zeilen,
        anrufbeantworter,
        laedt: anrufe.laedt || nachrichten.laedt,
        laedtMehr: anrufe.laedtMehr || nachrichten.laedtMehr,
        fehler: anrufe.fehler ?? nachrichten.fehler,
        hatMehr: anrufeMehr || nachrichtenMehr,
        /** Für den Zähler: so viele Anrufe stehen in der Zeitleiste, so viele hat der Kontakt. */
        anrufeAngezeigt: zeilen.filter((z) => z.art === 'anruf').length,
        anrufeGesamt: anrufe.gesamt,
        mehrLaden,
        neuLaden,
        ersetzeNachricht: nachrichten.ersetze,
    };
}
