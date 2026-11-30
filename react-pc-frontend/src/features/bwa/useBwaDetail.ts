import { useCallback, useEffect, useRef, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { bwaTitel } from './bwaFormat';
import {
    aendereBwaKopf, aendereBwaZeile, ladeBwa, legeBwaZeileAn, leseBwaNeu, loescheBwa, loescheBwaZeile,
} from './bwaApi';
import type { Bwa, BwaKopfAnfrage, BwaPosition, BwaPositionAnfrage } from './bwaTypen';

/**
 * Eine BWA mit Zeilen: laden, Kopf ändern, neu lesen, Zeilen anlegen, ändern
 * und löschen. Nach jeder Zeilenänderung wird die BWA neu geholt, damit Summe
 * und Zähler stimmen. `geaendert` sagt dem Aufrufer, ob er neu rechnen muss.
 */
export function useBwaDetail(bwaId: number | null) {
    const toast = useToast();
    const zeigeFehler = toast.error;
    const [bwa, setBwa] = useState<Bwa | null>(null);
    const [fehler, setFehler] = useState<string | null>(null);
    const [laufend, setLaufend] = useState(0);
    const geaendert = useRef(false);

    useEffect(() => {
        if (bwaId === null) return;
        geaendert.current = false;
        let aktiv = true;
        ladeBwa(bwaId)
            .then(daten => { if (aktiv) { setBwa(daten); setFehler(null); } })
            .catch((e: unknown) => {
                if (!aktiv) return;
                const meldung = fehlerText(e, 'Die BWA konnte nicht geladen werden.');
                setFehler(meldung);
                zeigeFehler(meldung);
            });
        return () => { aktiv = false; };
    }, [bwaId, zeigeFehler]);

    /** Führt eine Änderung aus und übernimmt den neuen Stand; `true` bei Erfolg. */
    const fuehreAus = useCallback(async (anfrage: () => Promise<Bwa>, erfolg?: string): Promise<boolean> => {
        setLaufend(n => n + 1);
        try {
            setBwa(await anfrage());
            geaendert.current = true;
            if (erfolg) toast.success(erfolg);
            return true;
        } catch (e) {
            toast.error(fehlerText(e, 'Die Änderung konnte nicht gespeichert werden.'));
            return false;
        } finally {
            setLaufend(n => n - 1);
        }
    }, [toast]);

    const id = bwa?.id ?? -1;
    const aendereKopf = (teil: Partial<BwaKopfAnfrage>) => bwa
        ? fuehreAus(() => aendereBwaKopf(id, { jahr: bwa.jahr, monat: bwa.monat, dokumentArt: bwa.dokumentArt, ...teil }))
        : Promise.resolve(false);
    const neuLesen = () => fuehreAus(() => leseBwaNeu(id), 'BWA neu gelesen.');
    const speichereZeile = (positionId: number | null, anfrage: BwaPositionAnfrage) => fuehreAus(async () => {
        if (positionId === null) await legeBwaZeileAn(id, anfrage);
        else await aendereBwaZeile(id, positionId, anfrage);
        return ladeBwa(id);
    });
    const loescheZeile = (position: BwaPosition) => fuehreAus(async () => {
        await loescheBwaZeile(id, position.id);
        return ladeBwa(id);
    }, 'Zeile gelöscht.');
    /** Löscht die ganze BWA; `true` bei Erfolg, danach schließt der Aufrufer und lädt neu. */
    const loescheGanz = async (): Promise<boolean> => {
        if (!bwa) return false;
        setLaufend(n => n + 1);
        try {
            await loescheBwa(bwa.id);
            geaendert.current = true;
            toast.success(`${bwaTitel(bwa)} gelöscht.`);
            return true;
        } catch (e) {
            toast.error(fehlerText(e, 'Die BWA konnte nicht gelöscht werden.'));
            return false;
        } finally {
            setLaufend(n => n - 1);
        }
    };

    return {
        bwa: bwa?.id === bwaId ? bwa : null,
        fehler,
        speichert: laufend > 0,
        istGeaendert: () => geaendert.current,
        aendereKopf, neuLesen, speichereZeile, loescheZeile, loescheGanz,
    };
}
