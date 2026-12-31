import { useCallback, useEffect, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import type { Beleg } from '../../../types';
import { ladeBeleg, ladeBelegSeite, type BelegAnsicht } from '../belegeApi';
import { aktueller, blaettere, haengeAn, nachSpeichern, neuerStapel, offeneImStapel, type Stapel } from './stapel';

const FEHLER = 'Die Belege konnten nicht geladen werden.';

function ladeOffene(quellen: BelegAnsicht[], signal: AbortSignal) {
    return Promise.all(quellen.map((quelle) => ladeBelegSeite(quelle, '', 0, signal)))
        .then((seiten) => ({ belege: seiten.flatMap((s) => s.eintraege), gesamt: seiten.reduce((summe, s) => summe + s.gesamt, 0) }));
}

/** Liegt der gewünschte Beleg weiter hinten als die erste Seite, kommt er einzeln nach vorn. */
async function mitStart(ladung: { belege: Beleg[]; gesamt: number }, start: number | undefined, ohneDatum: boolean, signal: AbortSignal) {
    if (start === undefined || ladung.belege.some((b) => b.id === start)) return ladung;
    const beleg = await ladeBeleg(start, signal).catch(() => null);
    const offen = beleg !== null && (ohneDatum ? !beleg.belegDatum && beleg.status !== 'VERWORFEN' : beleg.status === 'NEU');
    return offen ? { ...ladung, belege: [beleg, ...ladung.belege] } : ladung;
}

/**
 * Stapel „Der Reihe nach prüfen“: lädt die offenen Belege der Quellen und führt durch sie. Sind die
 * geladenen durch, aber noch welche offen, kommt die nächste Ladung (geprüfte fehlen dort schon).
 */
export function usePruefStapel(quellen: BelegAnsicht[], start: number | undefined) {
    const toast = useToast();
    const [stapel, setStapel] = useState<Stapel | null>(null);
    const [fehler, setFehler] = useState<string | null>(null);
    const [version, setVersion] = useState(0);
    const [ersterStart] = useState(start);
    const schluessel = quellen.join(',');
    const nachschub = stapel !== null && stapel.aktiv === null && offeneImStapel(stapel) > 0;

    useEffect(() => {
        if (stapel !== null && !nachschub) return;
        const abbruch = new AbortController();
        const ansichten = schluessel.split(',') as BelegAnsicht[];
        ladeOffene(ansichten, abbruch.signal)
            .then((ladung) => mitStart(ladung, stapel ? undefined : ersterStart, ansichten.includes('ohnedatum'), abbruch.signal))
            .then(({ belege, gesamt }) => {
                if (abbruch.signal.aborted) return;
                setStapel((alt) => {
                    if (!alt) return neuerStapel(belege, gesamt, ersterStart);
                    const mehr = haengeAn(alt, belege);
                    // Kam nichts Neues, haben andere den Rest schon geprüft.
                    return mehr.aktiv === null ? { ...mehr, gesamt: mehr.erledigt.length } : mehr;
                });
            })
            .catch((err: unknown) => {
                if (abbruch.signal.aborted) return;
                const text = fehlerText(err, FEHLER);
                setFehler(text);
                toast.error(text);
            });
        return () => abbruch.abort();
        // `stapel` selbst ist kein Anlass: Geladen wird nur am Anfang und bei Nachschub.
        // eslint-disable-next-line react-hooks/exhaustive-deps
    }, [schluessel, nachschub, version, ersterStart, toast]);

    const erneut = useCallback(() => { setFehler(null); setVersion((v) => v + 1); }, []);
    const weiter = useCallback((richtung: 1 | -1) => setStapel((s) => s && blaettere(s, richtung)), []);
    const erledigt = useCallback((beleg: Beleg, zaehlt: boolean) => setStapel((s) => s && nachSpeichern(s, beleg, zaehlt)), []);

    return {
        stapel,
        aktuell: stapel && aktueller(stapel),
        offen: stapel ? offeneImStapel(stapel) : 0,
        laedt: !fehler && (stapel === null || nachschub),
        fehler, erneut, weiter, erledigt,
    };
}
