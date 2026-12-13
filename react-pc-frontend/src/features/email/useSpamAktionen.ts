import { useCallback, useLayoutEffect, useRef } from 'react';
import { useToast } from '../../components/ui/toast';
import { leseFehlermeldung } from '../../lib/apiFehler';
import { VERSCHIEBE_ZIELE, type VerschiebeZiel } from './emailOrdner';
import { EINORDNUNG, nichtVerschobenText, verschobenText, type EinordnungsArt } from './spamAktionen';

const VERSCHIEBEN_FEHLER = 'E-Mails konnten nicht verschoben werden. Bitte noch einmal versuchen.';

export interface SpamAktionenOptionen {
    /** Mails sofort aus Liste und Auswahl nehmen (vor der Antwort des Servers). */
    ausblenden: (ids: number[]) => void;
    /**
     * Danach immer: Zähler und Glocke neu holen. `freigeben` sind die Mails, die wieder in der Liste erscheinen
     * dürfen (gescheitert bzw. beim Verschieben alle). `neuLaden`: Etwas ist nicht wie gewollt gelaufen
     * (Fehler oder der Server hat weniger verschoben), die Liste muss zeigen, wo die Mails jetzt liegen.
     */
    fertig: (ergebnis: { freigeben: number[]; neuLaden: boolean }) => void;
    /** Hinweis „Vielleicht Spam“ an diesen Mails entfernen (nach Erfolg); die Mails bleiben in der Liste. */
    hinweisWeg?: (ids: number[]) => void;
}

/** Zahl `moved` aus der Antwort; fehlt sie, gilt die ganze Auswahl als verschoben. */
async function verschobeneAnzahl(res: Response, ersatz: number): Promise<number> {
    const daten: unknown = await res.json().catch(() => null);
    const wert = daten && typeof daten === 'object' ? (daten as { moved?: unknown }).moved : undefined;
    return typeof wert === 'number' && Number.isFinite(wert) ? wert : ersatz;
}

/**
 * Spam- und Newsletter-Knöpfe sowie „Verschieben nach“ im E-Mail-Center. Einheitlich: Die Mails verschwinden
 * sofort, Erfolg wird nur für tatsächlich Gelungenes gemeldet, Fehler mit der Meldung des Servers, Teilfehler als
 * „n von m“; danach lädt `fertig` neu, damit Gescheitertes wieder auftaucht.
 */
export function useSpamAktionen(optionen: SpamAktionenOptionen) {
    const toast = useToast();
    const optionenRef = useRef(optionen);
    useLayoutEffect(() => { optionenRef.current = optionen; });

    const einordnen = useCallback(async (art: EinordnungsArt, ids: number[]) => {
        if (ids.length === 0) return;
        const regel = EINORDNUNG[art];
        if (!regel.bleibtLiegen) optionenRef.current.ausblenden(ids);
        const fehlgeschlagen: number[] = [];
        let grund: string | null = null;
        for (const id of ids) {
            try {
                const res = await fetch(`/api/emails/${id}/${regel.pfad}`, { method: 'POST' });
                if (!res.ok) {
                    fehlgeschlagen.push(id);
                    grund ??= await leseFehlermeldung(res, regel.fehler);
                }
            } catch {
                fehlgeschlagen.push(id);
            }
        }
        const gelungen = ids.filter(id => !fehlgeschlagen.includes(id));
        if (gelungen.length > 0) toast.success(regel.erfolg(gelungen.length));
        if (fehlgeschlagen.length > 0) {
            toast.error(ids.length === 1 ? (grund ?? regel.fehler) : regel.teilFehler(fehlgeschlagen.length, ids.length));
        }
        if (regel.bleibtLiegen) {
            // Nichts wurde ausgeblendet: Gelungenes verliert nur den Hinweis, die Liste muss nicht neu laden.
            if (gelungen.length > 0) optionenRef.current.hinweisWeg?.(gelungen);
            optionenRef.current.fertig({ freigeben: [], neuLaden: false });
            return;
        }
        optionenRef.current.fertig({ freigeben: fehlgeschlagen, neuLaden: fehlgeschlagen.length > 0 });
    }, [toast]);

    const verschieben = useCallback(async (ziel: VerschiebeZiel, ids: number[]) => {
        if (ids.length === 0) return;
        optionenRef.current.ausblenden(ids);
        let neuLaden = true;
        try {
            const res = await fetch('/api/emails/bulk/move-to-folder', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ ids, targetFolder: ziel }),
            });
            if (!res.ok) {
                toast.error(await leseFehlermeldung(res, VERSCHIEBEN_FEHLER));
            } else {
                const verschoben = Math.min(await verschobeneAnzahl(res, ids.length), ids.length);
                const label = VERSCHIEBE_ZIELE.find(eintrag => eintrag.id === ziel)?.label ?? ziel;
                if (verschoben > 0) toast.success(verschobenText(verschoben, label));
                if (verschoben < ids.length) toast.info(nichtVerschobenText(ids.length - verschoben, ids.length, ziel));
                neuLaden = verschoben < ids.length;
            }
        } catch {
            toast.error(VERSCHIEBEN_FEHLER);
        }
        optionenRef.current.fertig({ freigeben: ids, neuLaden });
    }, [toast]);

    return { einordnen, verschieben };
}
