import { useCallback, useEffect, useMemo, useState } from 'react';
import { KONTAKT_SEITENGROESSE, ladeAnruf, ladeAnrufe, ladeSprachnachricht, ladeSprachnachrichten, ladeStatus } from './api';
import { kontaktZeilen, mitAnrufOben } from './kontaktZeilen';
import { useHervorgehobenerEintrag } from './useHervorgehobenerEintrag';
import type { AktenTyp, Anrufbeantworter, TelefonAnruf } from './types';
import { useTelefonListe } from './useTelefonListe';

/**
 * Anrufe und Nachrichten eines Kunden bzw. Lieferanten für den Reiter „Anrufe“ der Akte.
 * Beide Listen kommen seitenweise über den gemeinsamen Baustein; „Mehr laden“ holt bei
 * beiden die nächste Seite, solange eine noch mehr hat. Die Zeitleiste baut `kontaktZeilen`.
 * Ein verlinkter Anruf (`hervorgehobenId`), der nicht auf der ersten Seite steht, wird einzeln
 * geholt und oben gezeigt, aber nur, wenn er zu diesem Kontakt gehört; sonst `onVerworfen`.
 */
export function useKontaktTelefonVerlauf(typ: AktenTyp, kontaktId: number, hervorgehobenId: number | null = null, onVerworfen?: () => void) {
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

    const passt = useCallback((anruf: TelefonAnruf) => anruf.kontakt?.typ === typ && anruf.kontakt.id === kontaktId, [typ, kontaktId]);
    const { oben } = useHervorgehobenerEintrag(hervorgehobenId, anrufe, ladeAnruf, { passt, onVerworfen });
    // Die Nachricht des nachgeladenen Anrufs steht evtl. auch nicht auf der ersten Seite: ebenso einzeln holen.
    const nachrichtDazu = useHervorgehobenerEintrag(oben?.sprachnachrichtId ?? null, nachrichten, ladeSprachnachricht);

    const anrufeMehr = anrufe.eintraege.length < anrufe.gesamt;
    const nachrichtenMehr = nachrichten.eintraege.length < nachrichten.gesamt;
    const zeilen = useMemo(
        () => mitAnrufOben(kontaktZeilen(anrufe.eintraege, nachrichten.eintraege, { anrufeMehr, nachrichtenMehr }), oben, nachrichtDazu.oben),
        [anrufe.eintraege, nachrichten.eintraege, anrufeMehr, nachrichtenMehr, oben, nachrichtDazu.oben],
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
        // Tauscht auch die einzeln geholte Nachricht aus (z. B. nach dem Abhören).
        ersetzeNachricht: nachrichtDazu.ersetze,
    };
}
