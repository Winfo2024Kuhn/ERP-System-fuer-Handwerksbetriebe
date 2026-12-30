import { useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { RUECKGAENGIG_MS } from '../../lib/rueckgaengig';
import { TeilFehler } from './ablegenApi';
import { StandGeaendert } from './vorschlag/vorschlaegeApi';

/** Führt etwas für eine Karte aus: sperrt sie so lange, meldet Fehler, lädt nach Erfolg neu. Liefert, ob es geklappt hat. */
export type FuerKarte = (ketteId: string, tun: () => Promise<void>, erfolg: string, ersatzFehler: string, rueckgaengig?: () => void) => Promise<boolean>;

/** Welche Karten gerade etwas speichern, und der gemeinsame Ablauf dafür. */
export function useKartenSperre(neuLaden: () => void) {
    const toast = useToast();
    const [beschaeftigt, setBeschaeftigt] = useState<ReadonlySet<string>>(() => new Set());

    const markiere = (id: string, laeuft: boolean) => setBeschaeftigt(vorher => {
        const neu = new Set(vorher);
        if (laeuft) neu.add(id);
        else neu.delete(id);
        return neu;
    });

    const fuerKarte: FuerKarte = async (id, tun, erfolg, ersatzFehler, rueckgaengig) => {
        markiere(id, true);
        try {
            await tun();
            toast.success(erfolg, rueckgaengig && { aktion: { label: 'Rückgängig', onClick: rueckgaengig }, dauerMs: RUECKGAENGIG_MS });
            neuLaden();
            return true;
        } catch (err) {
            toast.error(fehlerText(err, ersatzFehler));
            // Auf dem Server hat sich etwas geändert: den echten Stand zeigen
            if (err instanceof TeilFehler || err instanceof StandGeaendert) neuLaden();
            return false;
        } finally {
            markiere(id, false);
        }
    };

    return { beschaeftigt, fuerKarte };
}
