import { useId, useRef, useState } from 'react';
import { Loader2, Upload } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { BwaMonatJahrDialog } from './BwaMonatJahrDialog';
import { ladeBwaHoch } from './bwaApi';
import { bwaTitel } from './bwaFormat';
import type { Bwa } from './bwaTypen';

interface BwaHochladenKnopfProps {
    onHochgeladen: (bwa: Bwa) => void;
    /** Vorschlag für das Jahr, falls der Server Monat und Jahr nicht erkennt. */
    jahr?: number;
}

/**
 * „BWA hochladen“: nur PDF, Ladezustand am Knopf, Ergebnis als Toast. Erkennt
 * der Server Monat und Jahr nicht, fragt ein kleiner Dialog danach und sendet erneut.
 */
export function BwaHochladenKnopf({ onHochgeladen, jahr = new Date().getFullYear() }: BwaHochladenKnopfProps) {
    const id = useId();
    const toast = useToast();
    const eingabe = useRef<HTMLInputElement>(null);
    const [laedt, setLaedt] = useState(false);
    const [nachfrage, setNachfrage] = useState<File | null>(null);

    const fertig = (bwa: Bwa) => {
        if (bwa.leseStatus === 'NICHT_GELESEN') {
            toast.warning(`${bwaTitel(bwa)} hochgeladen, aber nicht lesbar. Bitte die Kostenzeilen von Hand eintragen.`);
        } else {
            toast.success(`${bwaTitel(bwa)} hochgeladen, ${bwa.anzahlZeilen} Kostenzeilen gelesen.`);
        }
        onHochgeladen(bwa);
    };

    const senden = async (datei: File, angaben?: { jahr: number; monat: number | null }): Promise<boolean> => {
        setLaedt(true);
        try {
            const ergebnis = await ladeBwaHoch(datei, angaben);
            if (ergebnis.art === 'monatJahrFehlt') {
                setNachfrage(datei);
                return false;
            }
            setNachfrage(null);
            fertig(ergebnis.bwa);
            return true;
        } catch (e) {
            toast.error(fehlerText(e, 'Die BWA konnte nicht hochgeladen werden.'));
            return false;
        } finally {
            setLaedt(false);
        }
    };

    const gewaehlt = (datei: File | undefined) => {
        if (eingabe.current) eingabe.current.value = '';
        if (!datei) return;
        if (!datei.name.toLowerCase().endsWith('.pdf')) {
            toast.error('Bitte eine PDF-Datei hochladen.');
            return;
        }
        void senden(datei);
    };

    return (
        <>
            <input ref={eingabe} id={`${id}-datei`} type="file" accept="application/pdf,.pdf" className="sr-only" tabIndex={-1}
                aria-label="PDF-Datei der BWA auswählen" onChange={e => gewaehlt(e.target.files?.[0])} />
            <Button variant="outline" size="sm" onClick={() => eingabe.current?.click()} disabled={laedt}>
                {laedt ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" /> : <Upload aria-hidden="true" className="h-4 w-4" />}
                {laedt ? 'Wird gelesen …' : 'BWA hochladen'}
            </Button>
            {nachfrage && (
                <BwaMonatJahrDialog
                    titel="Für welchen Monat ist die BWA?"
                    beschreibung="Monat und Jahr ließen sich aus der Datei nicht erkennen. Bitte von Hand angeben."
                    bestaetigenText="Hochladen"
                    jahr={jahr}
                    onBestaetigen={(j, m) => senden(nachfrage, { jahr: j, monat: m })}
                    onSchliessen={() => setNachfrage(null)}
                />
            )}
        </>
    );
}
