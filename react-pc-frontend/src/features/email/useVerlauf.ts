import { useCallback, useEffect, useRef, useState } from 'react';
import type { EmailThread } from './thread/threadTypes';
import { gemerkterVerlauf, holeVerlauf, holeVerlaufNeu, type VerlaufAntwort } from './verlaufVorrat';

interface Stand { fuer: number | null; verlauf: EmailThread | null; laedt: boolean }

function anfang(emailId: number | null): Stand {
    const verlauf = emailId ? gemerkterVerlauf(emailId) : null;
    return { fuer: emailId, verlauf, laedt: !!emailId && !verlauf };
}

/** Stand nach einer Antwort: abgelehnt (`null`) leert ihn, bei einer Störung (`undefined`) bleibt er stehen. */
function nachAntwort(alt: Stand, antwort: VerlaufAntwort): Stand {
    // Derselbe Inhalt behält dasselbe Objekt, damit beim stillen Nachladen nichts neu gezeichnet wird.
    const gleich = antwort === undefined || JSON.stringify(alt.verlauf) === JSON.stringify(antwort);
    if (gleich && !alt.laedt) return alt;
    return { ...alt, verlauf: gleich ? alt.verlauf : antwort, laedt: false };
}

/**
 * Verlauf der gewählten Mail, gemeinsame Grundlage von `useEmailVerlauf` (E-Mail-Center) und
 * `useEmailsTabThread` (E-Mail-Reiter). Liegt er im Vorrat, steht er schon im ersten Render da; ist er
 * nicht mehr frisch, wird er still nachgeladen. Es zählt nur die Antwort des neuesten Abrufs: Eine
 * späte Antwort für eine vorher gewählte Mail oder ein älteres Neuladen wird verworfen.
 */
export function useVerlauf(emailId: number | null) {
    const [stand, setStand] = useState(() => anfang(emailId));
    // Noch vor dem Zeichnen umstellen: kein Bild mit altem Verlauf oder unnötigem Platzhalter.
    if (stand.fuer !== emailId) setStand(anfang(emailId));

    /** Mail, die gerade offen ist; `null` nach dem Schließen der Ansicht. */
    const offeneMail = useRef<number | null>(null);
    const abrufNr = useRef(0);
    const uebernimm = useCallback(async (fuer: number, abruf: Promise<VerlaufAntwort>) => {
        const nr = ++abrufNr.current;
        const antwort = await abruf;
        if (nr === abrufNr.current) setStand(alt => (alt.fuer === fuer ? nachAntwort(alt, antwort) : alt));
    }, []);

    useEffect(() => {
        if (!emailId) return;
        offeneMail.current = emailId;
        void uebernimm(emailId, holeVerlauf(emailId));
        return () => { offeneMail.current = null; abrufNr.current += 1; };
    }, [emailId, uebernimm]);

    /**
     * Immer frisch vom Server. Wer es sich merkt (erst Entwurf löschen, dann neu laden), kann es rufen,
     * wenn längst eine andere Mail offen ist: Dann passiert nichts.
     */
    const neuLaden = useCallback(async () => {
        if (!emailId || offeneMail.current !== emailId) return;
        setStand(alt => (alt.fuer === emailId ? { ...alt, laedt: true } : alt));
        await uebernimm(emailId, holeVerlaufNeu(emailId));
    }, [emailId, uebernimm]);

    return { verlauf: stand.verlauf, laedt: stand.laedt, neuLaden };
}
