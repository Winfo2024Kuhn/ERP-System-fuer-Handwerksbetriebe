import { useState } from 'react';
import { apiAnfrage, fehlerText } from '../../lib/apiFehler';
import { starteDownload } from '../../lib/herunterladen';
import { useToast } from '../../components/ui/toast';
import { exportUrl } from './auswertungApi';
import { dateinameAusKopf } from './buchungFormat';
import type { DetailFilter } from './adresse';

const EXPORT_FEHLER = 'Die Liste konnte nicht heruntergeladen werden.';
/** So lange bleibt die heruntergeladene Datei im Speicher des Browsers, bevor sie freigegeben wird. */
const FREIGEBEN_NACH_MS = 60_000;

/**
 * „Für Excel herunterladen“: holt die CSV-Datei mit den Filtern der Liste und startet den Download.
 * Geladen wird per `fetch`, damit ein Fehler des Servers als Toast erscheint statt als leere Seite.
 */
export function useBuchungenExport(kostenstelleId: number, filter: DetailFilter) {
    const toast = useToast();
    const [laeuft, setLaeuft] = useState(false);

    const starten = () => {
        if (laeuft) return;
        setLaeuft(true);
        apiAnfrage(exportUrl(kostenstelleId, filter), undefined, EXPORT_FEHLER)
            .then(async (res) => {
                const name = dateinameAusKopf(res.headers.get('Content-Disposition'), `Kostenstelle-${kostenstelleId}.csv`);
                const blobUrl = URL.createObjectURL(await res.blob());
                starteDownload(blobUrl, name);
                setTimeout(() => URL.revokeObjectURL(blobUrl), FREIGEBEN_NACH_MS);
            })
            .catch((err: unknown) => toast.error(fehlerText(err, EXPORT_FEHLER)))
            .finally(() => setLaeuft(false));
    };

    return { laeuft, starten };
}
