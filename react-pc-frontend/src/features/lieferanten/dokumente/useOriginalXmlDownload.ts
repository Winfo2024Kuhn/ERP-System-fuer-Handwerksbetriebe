import { useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import { ladeDateiHerunter } from '../../../lib/dateiDownload';
import { sichereXmlAdresse, xmlDateiname } from './erechnungRegeln';

const XML_FEHLER = 'Die XML-Datei konnte nicht geladen werden.';

/**
 * „Original-XML herunterladen“: holt die gespeicherte XML eines Belegs und startet den Download.
 * Ein Fehler kommt als Toast an; während des Ladens ist ein zweiter Klick wirkungslos.
 */
export function useOriginalXmlDownload(originalXmlUrl: string | null | undefined, belegDateiname: string | null | undefined) {
    const toast = useToast();
    const [laeuft, setLaeuft] = useState(false);

    const starten = () => {
        const url = sichereXmlAdresse(originalXmlUrl);
        if (laeuft || !url) return;
        setLaeuft(true);
        ladeDateiHerunter(url, xmlDateiname(belegDateiname), XML_FEHLER)
            .catch((err: unknown) => toast.error(fehlerText(err, XML_FEHLER)))
            .finally(() => setLaeuft(false));
    };

    return { laeuft, starten };
}
