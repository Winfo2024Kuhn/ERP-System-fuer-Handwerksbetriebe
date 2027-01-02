import { useMemo, useRef } from 'react';
import { RECHNUNG_DATEI } from '../../../components/dokumentPruefen/dateiRegel';
import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { DokumentHochladenFenster } from '../../lieferanten/dokumente/hochladen/DokumentHochladenFenster';
import { dokumentTypLabel } from '../../lieferanten/dokumente/hochladen/dokumentWoerter';
import type { HochladenZiel } from '../../lieferanten/dokumente/hochladen/useDokumentHochladen';
import { ladeRechnungVorgabe, speichereRechnung } from './rechnungHochladenApi';

interface Props {
    /** Auftragsbestätigung oder Lieferschein, an dem die Rechnung danach hängt. */
    bestellDokumentId: number;
    /** `gespeichert`: Mindestens eine Rechnung ist dazugekommen, die Listen müssen neu laden. */
    onClose: (gespeichert: boolean) => void;
}

/** „Rechnung hochladen“ an einer Bestellung: Lieferant und Bestellnummer stehen schon fest. */
export function RechnungHochladenFenster({ bestellDokumentId, onClose }: Props) {
    const toast = useToast();
    const gespeichert = useRef(false);
    const { daten, fehler, neuLaden } = useGeladeneDaten(String(bestellDokumentId), (signal) => ladeRechnungVorgabe(bestellDokumentId, signal), toast.error, 'Die Bestellung konnte nicht geladen werden.');
    const ziel = useMemo<HochladenZiel | null>(() => daten && {
        lieferantId: daten.lieferantId,
        bestellung: {
            lieferantName: daten.lieferantName, bestellnummer: daten.bestellnummer,
            dokument: [dokumentTypLabel(daten.bestellDokumentTyp), daten.bestellDokumentNummer].filter(Boolean).join(' '),
        },
        speichere: async (datei, metadaten) => {
            await speichereRechnung(bestellDokumentId, datei, metadaten);
            gespeichert.current = true;
        },
    }, [daten, bestellDokumentId]);
    return <DokumentHochladenFenster titel="Rechnung hochladen" beschriftung="Rechnungsdatei" regel={RECHNUNG_DATEI} ziel={ziel} zielFehler={fehler} onZielErneut={neuLaden} onClose={() => onClose(gespeichert.current)} />;
}
