import { useState } from 'react';
import { useToast } from '../../components/ui/toast';
import type { EingangsrechnungDto } from './rechnungsuebersichtTypen';

/** Nummern der Eingangsrechnungen, die das Backend mangels PDF-Datei weggelassen hat (Kopfzeile `X-Nicht-Enthalten`). */
function fehlendeNummern(kopf: string | null, eingang: EingangsrechnungDto[]): string[] {
    return (kopf ?? '')
        .split(',')
        .map(Number)
        .filter(id => Number.isInteger(id) && id > 0)
        .map(id => eingang.find(r => r.id === id)?.dokumentNummer || 'ohne Nummer');
}

function herunterladen(blob: Blob, dateiname: string) {
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = dateiname;
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    URL.revokeObjectURL(url);
}

/** Packt die angehakten Rechnungen in ein Gesamt-PDF und lädt es herunter. */
export function useGesamtPdf(eingangsrechnungen: EingangsrechnungDto[]) {
    const toast = useToast();
    const [exportiert, setExportiert] = useState(false);

    const exportieren = async (ausgangIds: number[], eingangIds: number[], dateiname: string) => {
        if (ausgangIds.length === 0 && eingangIds.length === 0) {
            toast.warning('Bitte wählen Sie mindestens eine Rechnung aus.');
            return;
        }
        setExportiert(true);
        try {
            const response = await fetch('/api/rechnungsuebersicht/merge-pdf', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ ausgangIds, eingangIds }),
            });
            if (!response.ok) {
                const error = await response.json().catch(() => null);
                throw new Error(error?.message || 'Das Gesamt-PDF konnte nicht erstellt werden.');
            }
            herunterladen(await response.blob(), dateiname);

            // Eingangsrechnungen ohne PDF-Datei (Foto, Datei fehlt, E-Rechnung ohne Lesefassung)
            // lässt das Backend weg – sonst fehlten sie unbemerkt beim Steuerberater.
            const nummern = fehlendeNummern(response.headers.get('X-Nicht-Enthalten'), eingangsrechnungen);
            if (nummern.length > 0) {
                const liste = nummern.slice(0, 5).join(', ') + (nummern.length > 5 ? ` und ${nummern.length - 5} weitere` : '');
                toast.warning(`Nicht im Gesamt-PDF, weil es keine PDF-Datei dazu gibt: ${liste}`);
            }
        } catch (err) {
            console.error('Export-Fehler:', err);
            toast.error(err instanceof Error ? err.message : 'Das Gesamt-PDF konnte nicht erstellt werden.');
        } finally {
            setExportiert(false);
        }
    };

    return { exportieren, exportiert };
}
