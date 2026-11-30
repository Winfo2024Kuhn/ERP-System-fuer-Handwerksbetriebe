import { useState } from 'react';
import { InfoAbschnitt, InfoButton } from '../../../ui/info-button';
import { Schalter } from '../../../ui/schalter';
import { useConfirm } from '../../../ui/confirm-dialog';
import { useToast } from '../../../ui/toast';
import { anbieterName, speichereKiZustimmung } from '../../../../features/ki/kiEinstellungenApi';
import type { KiEinstellungen, KiFunktion } from '../../../../features/ki/kiEinstellungenApi';

interface BwaKiZustimmungSchalterProps {
    funktion: KiFunktion;
    einstellungen: KiEinstellungen;
    onAenderung: (stand: KiEinstellungen) => void;
}

/**
 * Schalter für die Zustimmung „BWA an die KI schicken“ ({@code BWA_AUSLESEN}). Einschalten fragt
 * nach, Ausschalten nicht. Die Zustimmung gilt dem angezeigten Anbieter; wechselt er, meldet der
 * Server die Funktion wieder als nicht zugestimmt.
 */
export function BwaKiZustimmungSchalter({ funktion, einstellungen, onAenderung }: BwaKiZustimmungSchalterProps) {
    const bestaetige = useConfirm();
    const toast = useToast();
    const [speichert, setSpeichert] = useState(false);
    const anbieter = anbieterName(einstellungen, funktion.eigeneWahl?.anbieter ?? einstellungen.anbieter);

    const umschalten = async (an: boolean) => {
        if (an) {
            const ok = await bestaetige({
                title: 'BWA an die KI schicken?',
                message: `Die BWA geht dann als ganze PDF an ${anbieter}. Darin stehen auch die Lohnkonten und oft Kunden und Lieferanten mit Namen und Beträgen. Das passiert nur, wenn sie auf dem eigenen Server nicht lesbar ist.`,
                confirmLabel: 'Einschalten',
                variant: 'warning',
            });
            if (!ok) return;
        }
        setSpeichert(true);
        try {
            onAenderung(await speichereKiZustimmung(funktion.funktion, an));
            toast.success(an ? `Nicht lesbare BWAs gehen jetzt an ${anbieter}.` : 'Die BWA geht jetzt an keine KI mehr.');
        } catch (e) {
            toast.error(e instanceof Error ? e.message : 'Die Einstellung konnte nicht gespeichert werden.');
        } finally {
            setSpeichert(false);
        }
    };

    return (
        <div className="flex items-center gap-1 sm:col-span-2">
            <Schalter an={funktion.zugestimmt} beschriftung="Einschalten" disabled={speichert} onChange={an => void umschalten(an)} />
            <InfoButton titel="BWA an die KI schicken">
                <InfoAbschnitt titel="Was passiert im Hintergrund?">
                    <p>Ist der Schalter an, schickt das Programm eine BWA an {anbieter}, aber nur, wenn es sie auf dem eigenen Server nicht lesen konnte. Dabei geht die ganze PDF raus: auch Lohn- und Gehaltskonten und oft Kunden und Lieferanten mit Namen und Beträgen, darunter auch Privatleute. Gespeichert werden danach nur die Zeilen der laufenden Kosten.</p>
                </InfoAbschnitt>
                <InfoAbschnitt titel="Was bewirkt das?">
                    <p>Ungewöhnliche BWA-Formate werden dann trotzdem gelesen. Die Zustimmung gilt nur für {anbieter}. Wählen Sie später einen anderen KI-Anbieter, ist der Schalter wieder aus. Ist er aus, verlässt keine BWA den Server. Was nicht lesbar ist, tragen Sie von Hand ein.</p>
                </InfoAbschnitt>
            </InfoButton>
        </div>
    );
}
