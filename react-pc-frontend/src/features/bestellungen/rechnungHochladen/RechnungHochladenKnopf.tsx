import { useState } from 'react';
import { Upload } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { RechnungHochladenFenster } from './RechnungHochladenFenster';

/** „Rechnung hochladen“ als Knopf samt Fenster. `onHochgeladen` kommt erst, wenn das Fenster wieder zu ist. */
export function RechnungHochladenKnopf({ bestellDokumentId, onHochgeladen }: { bestellDokumentId: number; onHochgeladen: () => void }) {
    const [offen, setOffen] = useState(false);
    return (
        <>
            <Button size="sm" variant="outline" onClick={() => setOffen(true)}>
                <Upload className="w-4 h-4" aria-hidden="true" />
                Rechnung hochladen
            </Button>
            {offen && <RechnungHochladenFenster bestellDokumentId={bestellDokumentId} onClose={(gespeichert) => { setOffen(false); if (gespeichert) onHochgeladen(); }} />}
        </>
    );
}
