import { useState } from 'react';
import type { DokumentGruppe } from '../../../types';
import { passendeDateien } from './dateiStaende';

type Hochladen = (dateien: File[], gruppe: DokumentGruppe, mitStaenden?: boolean) => Promise<void>;

/**
 * Hält das Hochladen in „Planungsdokumente“ an, wenn eine Excel-, HiCAD- oder Tenado-Datei
 * dabei ist, bis klar ist, ob frühere Stände aufgehoben werden. Sonst geht es direkt durch.
 */
export function useStaendeFrage(hochladen: Hochladen) {
    // Merkt sich das Hochladen von diesem Moment: Die Dateien gehören zu dem Projekt, in das sie gezogen wurden.
    const [offen, setOffen] = useState<{ dateien: File[]; weiter: (mitStaenden: boolean) => void } | null>(null);

    return {
        /** Dateien, zu denen die Frage offen ist, sonst `null`. */
        dateien: offen?.dateien ?? null,
        hochladen: (dateien: File[], gruppe: DokumentGruppe) => {
            if (gruppe === 'PLANUNGSDOKUMENTE' && passendeDateien(dateien).length > 0) {
                setOffen({ dateien, weiter: mitStaenden => void hochladen(dateien, gruppe, mitStaenden) });
            } else {
                void hochladen(dateien, gruppe);
            }
        },
        antworte: (mitStaenden: boolean) => {
            setOffen(null);
            offen?.weiter(mitStaenden);
        },
        abbrechen: () => setOffen(null),
    };
}
