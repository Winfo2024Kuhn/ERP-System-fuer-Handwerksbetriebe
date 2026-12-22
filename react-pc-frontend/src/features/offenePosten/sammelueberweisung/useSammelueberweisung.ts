import { useEffect, useRef, useState } from 'react';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import { starteDownload } from '../../../lib/herunterladen';
import { ladeUeberweisungsDatei, markiereSammelBezahlt } from './sammelApi';
import { downloadSperrgrund } from './sammelRechnung';
import { useSammelVorschau } from './useSammelVorschau';

/** Was in der heruntergeladenen Datei steht: damit „als bezahlt markieren“ genau diese Beträge nimmt. */
export interface SammelExport {
    dateiname: string;
    ausfuehrungsdatum: string;
    posten: { id: number; betrag: number }[];
    summe: number;
    blobUrl: string;
}

/**
 * Ablauf im Dialog „Sammelüberweisung“: Schritt 1 Übersicht prüfen und Datei herunterladen,
 * Schritt 2 (sobald `export` gesetzt ist) die Rechnungen als bezahlt markieren oder später.
 */
export function useSammelueberweisung(ids: readonly number[], startDatum: string, canApprove: boolean, onFertig: () => void) {
    const toast = useToast();
    const vorschau = useSammelVorschau(ids, startDatum, canApprove);
    const [exportStand, setExportStand] = useState<SammelExport | null>(null);
    const [arbeitet, setArbeitet] = useState<'datei' | 'bezahlt' | null>(null);
    const laeuft = useRef(false);

    // Die Datei bleibt bis zum Schließen im Speicher („noch einmal herunterladen“), dann wird sie freigegeben.
    const blobUrl = exportStand?.blobUrl;
    useEffect(() => () => { if (blobUrl) URL.revokeObjectURL(blobUrl); }, [blobUrl]);

    const { pruefung } = vorschau;
    const sperrgrund = downloadSperrgrund({
        vorschau: vorschau.vorschau,
        veraltet: vorschau.veraltet,
        anzahl: pruefung.anzahl,
        fehlerAnzahl: Object.keys(pruefung.fehler).length,
    });

    const herunterladen = async () => {
        if (sperrgrund || laeuft.current) return;
        laeuft.current = true;
        setArbeitet('datei');
        try {
            const datei = await ladeUeberweisungsDatei(vorschau.datum, pruefung.posten);
            const url = URL.createObjectURL(datei.blob);
            starteDownload(url, datei.dateiname);
            setExportStand({ dateiname: datei.dateiname, ausfuehrungsdatum: vorschau.datum, posten: pruefung.posten, summe: pruefung.summe, blobUrl: url });
        } catch (err) {
            toast.error(fehlerText(err, 'Die Überweisungsdatei konnte nicht erstellt werden.'));
        } finally {
            laeuft.current = false;
            setArbeitet(null);
        }
    };

    const nochmalHerunterladen = () => {
        if (exportStand) starteDownload(exportStand.blobUrl, exportStand.dateiname);
    };

    const alsBezahltMarkieren = async () => {
        if (!exportStand || laeuft.current) return;
        laeuft.current = true;
        setArbeitet('bezahlt');
        try {
            const { anzahl, uebersprungen = 0 } = await markiereSammelBezahlt(exportStand.ausfuehrungsdatum, exportStand.posten);
            toast.success(anzahl === 1 ? '1 Rechnung als bezahlt markiert.' : `${anzahl} Rechnungen als bezahlt markiert.`);
            if (uebersprungen > 0) {
                toast.warning(uebersprungen === 1
                    ? '1 übersprungen, weil sie inzwischen nicht mehr überweisbar ist.'
                    : `${uebersprungen} übersprungen, weil sie inzwischen nicht mehr überweisbar sind.`);
            }
            onFertig();
        } catch (err) {
            toast.error(fehlerText(err, 'Die Rechnungen konnten nicht als bezahlt markiert werden.'));
        } finally {
            laeuft.current = false;
            setArbeitet(null);
        }
    };

    return { ...vorschau, sperrgrund, export: exportStand, arbeitet, herunterladen, nochmalHerunterladen, alsBezahltMarkieren };
}
