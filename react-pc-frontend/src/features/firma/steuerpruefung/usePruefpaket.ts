import { useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import { ladeDateiHerunter } from '../../../lib/dateiDownload';
import { aktuellesJahr, heuteIso } from '../../../lib/datum';

export const AUDIT = '/api/ausgangs-dokumente/audit';

export type PaketDatei = 'csv' | 'zip';
export type Pruefpaket = ReturnType<typeof usePruefpaket>;

/** Zeitraum und Download des Prüfpakets. Liegt im Reiter, damit beides einen Themenwechsel übersteht. */
export function usePruefpaket() {
    const toast = useToast();
    const [von, setVon] = useState(() => `${aktuellesJahr()}-01-01`);
    const [bis, setBis] = useState(heuteIso);
    const [laedtDatei, setLaedtDatei] = useState<PaketDatei | null>(null);
    /** Für die Adresse, `null` bei unvollständigem Zeitraum. */
    const zeitraum = von && bis ? new URLSearchParams({ von, bis }).toString() : null;

    const herunterladen = async (art: PaketDatei) => {
        const zip = art === 'zip';
        setLaedtDatei(art);
        try {
            await ladeDateiHerunter(
                `${AUDIT}/${zip ? 'z3-paket' : 'export'}?${zeitraum}`,
                zip ? `steuerpruefung_${von}_bis_${bis}.zip` : `audit_ausgangsdokumente_${von}_bis_${bis}.csv`,
                zip ? 'Das Prüfpaket konnte nicht erstellt werden.' : 'Die CSV-Datei konnte nicht erstellt werden.',
            );
            toast.success(zip ? 'Prüfpaket heruntergeladen.' : 'CSV-Datei heruntergeladen.');
        } catch (err) {
            toast.error(fehlerText(err, 'Der Download hat nicht geklappt.'));
        } finally {
            setLaedtDatei(null);
        }
    };

    return { von, setVon, bis, setBis, zeitraum, laedtDatei, herunterladen };
}
