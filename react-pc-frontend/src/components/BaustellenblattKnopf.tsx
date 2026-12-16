import { useRef, useState } from 'react';
import { ClipboardList, Loader2 } from 'lucide-react';
import { Button } from './ui/button';
import { useToast } from './ui/toast';
import { ladePdfInTab } from '../lib/pdfTab';
import { fehlerText } from '../lib/apiFehler';
import { POPUP_BLOCKIERT } from '../lib/popup';
import { baustellenblattPfad, type BaustellenblattArt } from '../lib/baustellenblatt';

const ERSATZ = 'Baustellenblatt konnte nicht erstellt werden. Bitte gleich noch einmal versuchen.';
const ERKLAERUNG = 'Leeres Blatt mit Kopfdaten zum Ausdrucken, für Skizzen und Notizen auf der Baustelle';

interface BaustellenblattKnopfProps {
    art: BaustellenblattArt;
    id: number;
}

/**
 * Knopf „Baustellenblatt“ im Kopf von Projekt und Anfrage: holt das PDF (Kopfdaten + Karo)
 * und zeigt es in einem neuen Tab zum Drucken. Gespeichert wird nichts.
 */
export function BaustellenblattKnopf({ art, id }: BaustellenblattKnopfProps) {
    const toast = useToast();
    const [laedt, setLaedt] = useState(false);
    const laeuftRef = useRef(false);

    const oeffnen = () => {
        if (laeuftRef.current) return;
        // Synchron im Klick öffnen, sonst blockt der Browser den Tab.
        const tab = window.open('about:blank', '_blank');
        if (!tab) {
            toast.error(POPUP_BLOCKIERT);
            return;
        }
        tab.opener = null;
        laeuftRef.current = true;
        setLaedt(true);
        ladePdfInTab(tab, baustellenblattPfad(art, id), ERSATZ)
            .catch((fehler: unknown) => {
                tab.close();
                toast.error(fehlerText(fehler, ERSATZ));
            })
            .finally(() => {
                laeuftRef.current = false;
                setLaedt(false);
            });
    };

    const Symbol = laedt ? Loader2 : ClipboardList;
    return (
        <Button variant="outline" onClick={oeffnen} disabled={laedt} aria-busy={laedt} title={ERKLAERUNG}>
            <Symbol aria-hidden="true" className={laedt ? 'w-4 h-4 mr-2 motion-safe:animate-spin' : 'w-4 h-4 mr-2'} />
            Baustellenblatt
        </Button>
    );
}
