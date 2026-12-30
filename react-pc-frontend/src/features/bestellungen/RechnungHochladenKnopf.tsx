import { RefreshCw, Upload } from 'lucide-react';
import { Button } from '../../components/ui/button';
import type { KettenBeleg } from './rechnungsVorschlag';
import { HOCHLADEN_GESPERRT, useRechnungHochladen } from './useRechnungHochladen';

interface RechnungHochladenKnopfProps {
    /** Bestelldokument, an das die neue Rechnung gehängt wird. Ohne: Knopf gesperrt. */
    bestellDokumentId: number | null;
    onHochgeladen: (rechnung: KettenBeleg) => void;
}

/** „Rechnung hochladen“ als Knopf, siehe {@link useRechnungHochladen}. */
export function RechnungHochladenKnopf({ bestellDokumentId, onHochgeladen }: RechnungHochladenKnopfProps) {
    const { eingabe, laedt, oeffnen } = useRechnungHochladen(bestellDokumentId, onHochgeladen);
    return (
        <>
            {eingabe}
            <Button
                size="sm"
                variant="outline"
                onClick={oeffnen}
                disabled={laedt || bestellDokumentId == null}
                title={bestellDokumentId == null ? HOCHLADEN_GESPERRT : 'PDF, JPG oder PNG'}
            >
                {laedt
                    ? <RefreshCw className="w-4 h-4 motion-safe:animate-spin" aria-hidden="true" />
                    : <Upload className="w-4 h-4" aria-hidden="true" />}
                {laedt ? 'Wird hochgeladen …' : 'Rechnung hochladen'}
            </Button>
        </>
    );
}
