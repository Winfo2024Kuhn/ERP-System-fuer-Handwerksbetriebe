import { useCallback, useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { useNachladeListe } from '../../hooks/useNachladeListe';
import { fehlerText } from '../../lib/apiFehler';
import { RUECKGAENGIG_MS } from '../../lib/rueckgaengig';
import { entferneTeilVomProjekt, fuegeTeilZumProjektHinzu, ladeOhneZeugnis, ladeProjektZeugnisse, type ProjektZeugnisse } from './zeugnisApi';
import type { ProjektZeugnis } from './zeugnisTypen';

const LEER: Omit<ProjektZeugnisse, 'zeugnisse'> = { offeneVorschlaege: 0, rechnungenNeuAufteilen: 0, positionenOhneZeugnis: null, darfBearbeiten: false };

/** Werkstoffzeugnisse eines Projekts samt Zahlen für den Ordner. `projektId = null` (Anfrage) lädt nichts. */
export function useProjektZeugnisse(projektId: number | null) {
    const toast = useToast();
    const [kopf, setKopf] = useState(LEER);
    const [verboten, setVerboten] = useState(false);
    const [entfernt, setEntfernt] = useState<number | null>(null);

    const liste = useNachladeListe<ProjektZeugnis>(projektId === null ? null : `projekt:${projektId}`, async (seite, signal) => {
        const daten = await ladeProjektZeugnisse(projektId!, seite, signal);
        if (!signal.aborted) {
            setVerboten(daten === null);
            setKopf(daten ?? LEER);
        }
        return daten?.zeugnisse ?? { eintraege: [], gesamt: 0 };
    }, toast.error, z => z.teilId);

    const [gewaehlt, setAnsicht] = useState('da');
    // Ohne Recht auf Rechnungen gibt es nur die Zeugnisse.
    const ansicht = kopf.positionenOhneZeugnis === null ? 'da' : gewaehlt;
    const ohne = useNachladeListe(projektId !== null && ansicht === 'ohne' ? `ohne:${projektId}` : null,
        (seite, signal) => ladeOhneZeugnis(projektId!, seite, signal), toast.error, e => e.position.positionId);

    const ladeZeugnisse = liste.aktualisiere;
    const ladeOhne = ohne.aktualisiere;
    /** Nach jeder Änderung: Zeugnisse und „Kein Zeugnis“ hängen voneinander ab. */
    const aktualisiere = useCallback(() => {
        ladeZeugnisse();
        ladeOhne();
    }, [ladeZeugnisse, ladeOhne]);
    const holeZurueck = ({ teilId, material }: ProjektZeugnis) => fuegeTeilZumProjektHinzu(projektId!, teilId)
        .then(() => toast.success(`Zeugnis „${material}“ ist wieder im Projekt.`))
        .catch((err: unknown) => toast.error(fehlerText(err, 'Das Zeugnis konnte nicht hinzugefügt werden.')))
        .finally(aktualisiere);

    /** Löst ein von Hand hinzugefügtes Zeugnis vom Projekt; mit „Rückgängig“ ist es wieder dabei. */
    const entferne = async (zeugnis: ProjektZeugnis) => {
        setEntfernt(zeugnis.teilId);
        try {
            await entferneTeilVomProjekt(projektId!, zeugnis.teilId);
            toast.success(`Zeugnis „${zeugnis.material}“ entfernt.`, { dauerMs: RUECKGAENGIG_MS, aktion: { label: 'Rückgängig', onClick: () => void holeZurueck(zeugnis) } });
        } catch (err) {
            toast.error(fehlerText(err, 'Das Zeugnis konnte nicht entfernt werden.'));
        } finally {
            setEntfernt(null);
            aktualisiere();
        }
    };

    return {
        ...kopf,
        projektId,
        /** Es gibt den Bereich: ein Projekt und das Recht dazu. */
        sichtbar: projektId !== null && !verboten,
        liste,
        /** Positionen ohne Zeugnis; lädt nur, solange diese Ansicht offen ist. */
        ohne,
        /** `da` = Zeugnisse, `ohne` = Positionen ohne Zeugnis. */
        ansicht,
        setAnsicht,
        aktualisiere,
        entferne,
        /** Teil, der gerade entfernt wird. */
        entfernt,
    };
}

export type ProjektZeugnisseStand = ReturnType<typeof useProjektZeugnisse>;
