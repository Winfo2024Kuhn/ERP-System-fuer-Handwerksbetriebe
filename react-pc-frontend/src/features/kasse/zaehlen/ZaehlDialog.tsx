import { BuchungsDialog } from '../buchen/BuchungsDialog';
import { useZaehlung } from './useZaehlung';
import { ZaehlFelder } from './ZaehlFelder';

/** „Kasse zählen“ für sich allein, jederzeit möglich. */
export function ZaehlDialog({ onClose, onGespeichert }: { onClose: () => void; onGespeichert: () => void }) {
    const z = useZaehlung(onGespeichert);
    return (
        <BuchungsDialog titel="Kasse zählen" untertitel="Zähl Scheine und Münzen. Das Programm vergleicht mit dem Kassenbuch." knopf="Zählung speichern"
            grund={z.hindernis} speichert={z.speichert} ungespeichert={z.beruehrt} onSpeichern={z.speichere} onClose={onClose}>
            <ZaehlFelder z={z} mitTag />
        </BuchungsDialog>
    );
}
