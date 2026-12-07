import { useCallback, useEffect, useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { useNachladeListe } from '../../hooks/useNachladeListe';
import { SeitenFehler } from '../../lib/holeSeite';
import type { Beleg } from '../../types';
import { ladeBeleg, ladeBelegSeite, ladeEingangAnzahl, type BelegAnsicht } from './belegeApi';

/** So lange wartet die Liste, bevor sie bei laufender KI-Erkennung neu fragt. */
export const KI_NACHFRAGE_MS = 4000;

/** So viele Belege fragt ein Takt höchstens einzeln nach; der Rest kommt reihum in den nächsten Takten. */
export const KI_NACHFRAGE_JE_TAKT = 10;

/**
 * Welche Belege ein Takt nachfragt: höchstens `max`, beginnend bei Takt × `max` in der Reihenfolge
 * der Liste (oben zuerst) und am Ende wieder von vorn, damit jeder laufende Beleg drankommt.
 */
export function kiNachfrageAuswahl<T>(ids: T[], takt: number, max = KI_NACHFRAGE_JE_TAKT): T[] {
    if (ids.length <= max) return ids;
    const start = (takt * max) % ids.length;
    return Array.from({ length: max }, (_, i) => ids[(start + i) % ids.length]);
}

const kiLaeuft = (beleg: Beleg) => beleg.kiAnalyseStatus === 'PENDING' || beleg.kiAnalyseStatus === 'LAEUFT';

/**
 * Belegliste der Seite „Belege & Kasse“, seitenweise vom Server (`useNachladeListe`, 50 je Seite).
 * Reiter (`ansicht`) und Suche gehen an den Server; jede Änderung beginnt bei Seite 1, späte
 * Antworten verfallen. `ansicht = null` (Kassenbuch, Auswertung) lädt keine Liste.
 * Die Zahl am Reiter „Eingang“ kommt als eigene Zahl vom Server. Solange die KI noch
 * Belege liest, holt die Liste alle 4 s diese Belege einzeln nach (höchstens 10 je Takt, reihum) und tauscht sie an Ort
 * und Stelle (`ersetze`): angehängte Seiten bleiben, die Länge der Liste ändert sich nicht
 * (außer `pausiert`, z. B. bei offenem Beleg).
 */
export function useBelegListe(ansicht: BelegAnsicht | null, suche: string, pausiert = false) {
    const toast = useToast();
    /** Bei 403 zeigt die Liste die Karte „Keine Berechtigung“; ein Toast dazu wäre doppelt. */
    const ohneToast = useRef(false);
    const meldeFehler = useCallback((text: string) => {
        if (ohneToast.current) { ohneToast.current = false; return; }
        toast.error(text);
    }, [toast]);
    const schluessel = ansicht === null ? null : JSON.stringify([ansicht, suche]);
    const [verboten, setVerboten] = useState<string | null>(null);

    const lader = useCallback((seite: number, signal: AbortSignal) => {
        if (ansicht === null) return Promise.resolve({ eintraege: [], gesamt: 0 });
        return ladeBelegSeite(ansicht, suche, seite, signal).then(
            (antwort) => { setVerboten(null); return antwort; },
            (err: unknown) => {
                if (err instanceof SeitenFehler && err.status === 403 && !signal.aborted) {
                    setVerboten(schluessel);
                    ohneToast.current = true;
                }
                throw err;
            },
        );
    }, [ansicht, suche, schluessel]);
    const liste = useNachladeListe<Beleg>(schluessel, lader, meldeFehler);

    const [eingangAnzahl, setEingangAnzahl] = useState(0);
    const [zaehlerVersion, setZaehlerVersion] = useState(0);
    useEffect(() => {
        const abbruch = new AbortController();
        ladeEingangAnzahl(abbruch.signal)
            .then((anzahl) => { if (!abbruch.signal.aborted) setEingangAnzahl(anzahl); })
            // Nur die Zahl am Reiter: Sie bleibt beim letzten Stand, Fehler meldet die Liste selbst.
            .catch(() => undefined);
        return () => abbruch.abort();
    }, [zaehlerVersion]);

    const { neuLaden } = liste;
    /** Nach Hochladen, Speichern, Verwerfen: erste Seite und Eingang-Zahl neu holen. */
    const aktualisieren = useCallback(() => {
        neuLaden();
        setZaehlerVersion((v) => v + 1);
    }, [neuLaden]);

    const { ersetze } = liste;
    /** Nummern der Belege, die die KI gerade liest, als stabiler Schlüssel für den Takt. */
    const kiIds = liste.eintraege.filter(kiLaeuft).map((b) => b.id).join(',');
    /** Zählt die Nachfrage-Runden, damit der nächste Takt startet, auch wenn die KI noch liest. */
    const [takt, setTakt] = useState(0);
    useEffect(() => {
        if (!kiIds || pausiert || liste.laedt) return;
        const abbruch = new AbortController();
        const timer = setTimeout(() => {
            Promise.all(kiNachfrageAuswahl(kiIds.split(','), takt).map((id) => ladeBeleg(Number(id), abbruch.signal)
                .then((neu) => { if (!abbruch.signal.aborted) ersetze(neu); })
                // Nachfragen im Hintergrund: ein Fehlschlag wartet auf den nächsten Takt, kein Toast alle 4 s.
                .catch(() => undefined)))
                .then(() => { if (!abbruch.signal.aborted) setTakt((t) => t + 1); });
        }, KI_NACHFRAGE_MS);
        return () => { clearTimeout(timer); abbruch.abort(); };
    }, [kiIds, takt, pausiert, liste.laedt, ersetze]);

    return {
        ...liste,
        eingangAnzahl,
        aktualisieren,
        /** Der Server sagt 403: Die Seite zeigt den Hinweis auf fehlende Rechte statt eines Fehlers. */
        keinRecht: verboten !== null && verboten === schluessel,
    };
}
