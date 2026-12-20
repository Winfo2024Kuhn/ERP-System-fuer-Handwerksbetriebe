import { useCallback, useMemo, useState } from 'react';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { useToast } from '../../../components/ui/toast';
import { useNachladeListe } from '../../../hooks/useNachladeListe';
import { fehlerText } from '../../../lib/apiFehler';
import { SeitenFehler } from '../../../lib/holeSeite';
import {
    ignoriereArtikelnummer,
    ladeOffeneArtikelnummern,
    ordneArtikelnummerZu,
    zuordnenMeldung,
    type OffeneArtikelnummer,
} from './offeneArtikelnummern';

const nummerVon = (eintrag: OffeneArtikelnummer) => eintrag.externeArtikelnummer;

/**
 * Offene Artikelnummern eines Lieferanten seitenweise („Mehr laden“), dazu Zuordnen
 * und Ignorieren. Erledigte Zeilen verschwinden sofort; danach lädt die Liste die
 * erste Seite neu, damit Zähler und Seiten zum Server passen.
 */
export function useOffeneArtikelnummern(lieferantId: number) {
    const toast = useToast();
    const confirm = useConfirm();
    // Ohne Recht auf eine Belegart lehnt der Server ab (401/403): dann gibt es den Reiter
    // einfach nicht, ohne Fehler-Toast.
    const [keinRechtFuer, setKeinRechtFuer] = useState<number | null>(null);
    const lader = useCallback(
        (seite: number, signal: AbortSignal) => ladeOffeneArtikelnummern(lieferantId, seite, signal)
            .then((ergebnis) => {
                setKeinRechtFuer(null);
                return ergebnis;
            })
            .catch((err: unknown) => {
                if (err instanceof SeitenFehler && (err.status === 401 || err.status === 403)) {
                    setKeinRechtFuer(lieferantId);
                    return { eintraege: [], gesamt: 0 };
                }
                throw err;
            }),
        [lieferantId],
    );
    const liste = useNachladeListe(`lieferant-${lieferantId}`, lader, toast.error, nummerVon);
    const [erledigt, setErledigt] = useState<{ fuer: number; nummern: ReadonlySet<string> }>({ fuer: lieferantId, nummern: new Set() });
    const [sendet, setSendet] = useState<string | null>(null);

    const erledigteNummern = useMemo(
        () => (erledigt.fuer === lieferantId ? erledigt.nummern : new Set<string>()),
        [erledigt, lieferantId],
    );
    const eintraege = useMemo(
        () => liste.eintraege.filter((e) => !erledigteNummern.has(e.externeArtikelnummer)),
        [liste.eintraege, erledigteNummern],
    );

    const { neuLaden } = liste;
    const alsErledigt = useCallback((nummer: string) => {
        setErledigt((alt) => {
            const nummern = new Set(alt.fuer === lieferantId ? alt.nummern : []);
            nummern.add(nummer);
            return { fuer: lieferantId, nummern };
        });
        neuLaden();
    }, [lieferantId, neuLaden]);

    const zuordnen = useCallback((eintrag: OffeneArtikelnummer, artikelId: number): Promise<boolean> => {
        const nummer = eintrag.externeArtikelnummer;
        setSendet(nummer);
        return ordneArtikelnummerZu(lieferantId, nummer, artikelId)
            .then((ergebnis) => {
                const meldung = zuordnenMeldung(ergebnis);
                toast[meldung.art](meldung.text);
                // Nicht zugeordnet: Zeile bleibt, die Liste holt den aktuellen Stand.
                if (ergebnis.zugeordnet) alsErledigt(nummer);
                else neuLaden();
                return true;
            })
            .catch((err: unknown) => {
                toast.error(fehlerText(err, 'Artikelnummer konnte nicht zugeordnet werden.'));
                return false;
            })
            .finally(() => setSendet(null));
    }, [lieferantId, toast, alsErledigt, neuLaden]);

    const ignorieren = useCallback(async (eintrag: OffeneArtikelnummer): Promise<void> => {
        const nummer = eintrag.externeArtikelnummer;
        const ja = await confirm({
            title: `Nr. ${nummer} ausblenden`,
            message: 'Diese Artikelnummer ausblenden? Sie wird bei diesem Lieferanten nicht mehr angezeigt. Das lässt sich nicht rückgängig machen.',
            confirmLabel: 'Ausblenden',
            variant: 'info',
        });
        if (!ja) return;
        setSendet(nummer);
        return ignoriereArtikelnummer(lieferantId, nummer)
            .then(() => {
                toast.success(`Nr. ${nummer} ausgeblendet.`);
                alsErledigt(nummer);
            })
            .catch((err: unknown) => toast.error(fehlerText(err, 'Artikelnummer konnte nicht ausgeblendet werden.')))
            .finally(() => setSendet(null));
    }, [lieferantId, confirm, toast, alsErledigt]);

    return {
        eintraege,
        gesamt: liste.gesamt,
        laedt: liste.laedt,
        laedtMehr: liste.laedtMehr,
        fehler: liste.fehler,
        keinRecht: keinRechtFuer === lieferantId,
        mehrLaden: liste.mehrLaden,
        neuLaden,
        sendet,
        zuordnen,
        ignorieren,
    };
}

export type OffeneArtikelnummernListe = ReturnType<typeof useOffeneArtikelnummern>;
