import { DOKUMENT_DATEI } from '../../../../components/dokumentPruefen/dateiRegel';
import type { LieferantDokument } from '../../../../types';
import { DokumentHochladenFenster } from './DokumentHochladenFenster';
import { speichereDokument } from './hochladenApi';

interface Props {
    lieferantId: number | string;
    /** Nach jedem gespeicherten Dokument, bei einer Sammel-PDF also mehrmals. */
    onGespeichert: (dokument: LieferantDokument) => void;
    onClose: () => void;
}

/** „Dokument hochladen“ beim Lieferanten: Rechnung, Lieferschein, Angebot … */
export function LieferantHochladenFenster({ lieferantId, onGespeichert, onClose }: Props) {
    return (
        <DokumentHochladenFenster titel="Dokument hochladen" beschriftung="Dokumentdatei" regel={DOKUMENT_DATEI} onClose={onClose}
            ziel={{ lieferantId, speichere: async (datei, metadaten) => onGespeichert(await speichereDokument(lieferantId, datei, metadaten)) }} />
    );
}
