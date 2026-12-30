import { useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { RUECKGAENGIG_MS } from '../../lib/rueckgaengig';
import { TeilFehler } from './ablegenApi';
import { StandGeaendert } from './vorschlag/vorschlaegeApi';

/** `ueberholt`: Auf dem Server hat sich inzwischen etwas geändert, noch einmal versuchen bringt nichts. */
export type SpeicherErgebnis = 'ok' | 'fehler' | 'ueberholt';

/** Führt etwas für eine Karte aus: sperrt sie so lange, meldet Fehler, lädt nach Erfolg neu. */
export type FuerKarte = (ketteId: string, tun: () => Promise<void>, erfolg: string, ersatzFehler: string, rueckgaengig?: () => void) => Promise<SpeicherErgebnis>;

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
            return 'ok';
        } catch (err) {
            toast.error(fehlerText(err, ersatzFehler));
            const ueberholt = err instanceof StandGeaendert;
            // Auf dem Server hat sich etwas geändert: den echten Stand zeigen
            if (ueberholt || err instanceof TeilFehler) neuLaden();
            return ueberholt ? 'ueberholt' : 'fehler';
        } finally {
            markiere(id, false);
        }
    };

    return { beschaeftigt, fuerKarte };
}
