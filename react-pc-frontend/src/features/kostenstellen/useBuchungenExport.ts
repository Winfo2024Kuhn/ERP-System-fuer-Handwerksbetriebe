import { useState } from 'react';
import { fehlerText } from '../../lib/apiFehler';
import { ladeDateiHerunter } from '../../lib/dateiDownload';
import { useToast } from '../../components/ui/toast';
import { exportUrl } from './auswertungApi';
import type { DetailFilter } from './adresse';

const EXPORT_FEHLER = 'Die Liste konnte nicht heruntergeladen werden.';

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
        ladeDateiHerunter(exportUrl(kostenstelleId, filter), `Kostenstelle-${kostenstelleId}.csv`, EXPORT_FEHLER)
            .catch((err: unknown) => toast.error(fehlerText(err, EXPORT_FEHLER)))
            .finally(() => setLaeuft(false));
    };

    return { laeuft, starten };
}
