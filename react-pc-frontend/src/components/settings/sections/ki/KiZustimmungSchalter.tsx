import { useState } from 'react';
import { HintergrundInfo } from '../../../ui/info-button';
import { Schalter } from '../../../ui/schalter';
import { useConfirm } from '../../../ui/confirm-dialog';
import { useToast } from '../../../ui/toast';
import { anbieterName, speichereKiZustimmung } from '../../../../features/ki/kiEinstellungenApi';
import type { KiEinstellungen, KiFunktion } from '../../../../features/ki/kiEinstellungenApi';
import { zustimmungTexte } from './kiZustimmungTexte';

interface KiZustimmungSchalterProps {
    funktion: KiFunktion;
    einstellungen: KiEinstellungen;
    onAenderung: (stand: KiEinstellungen) => void;
}

/**
 * Schalter für eine KI-Funktion, die erst nach Zustimmung des Admins läuft ({@code brauchtZustimmung}, z. B. die BWA
 * oder die Spam-Prüfung). Einschalten fragt nach, Ausschalten nicht. Die Zustimmung gilt dem angezeigten Anbieter;
 * wechselt er, meldet der Server die Funktion wieder als nicht zugestimmt. Texte je Funktion: `kiZustimmungTexte.ts`.
 */
export function KiZustimmungSchalter({ funktion, einstellungen, onAenderung }: KiZustimmungSchalterProps) {
    const bestaetige = useConfirm();
    const toast = useToast();
    const [speichert, setSpeichert] = useState(false);
    const anbieter = anbieterName(einstellungen, funktion.eigeneWahl?.anbieter ?? einstellungen.anbieter);
    const texte = zustimmungTexte(funktion);

    const umschalten = async (an: boolean) => {
        if (an) {
            const ok = await bestaetige({
                title: texte.frage,
                message: texte.rueckfrage(anbieter),
                confirmLabel: 'Einschalten',
                variant: 'warning',
            });
            if (!ok) return;
        }
        setSpeichert(true);
        try {
            onAenderung(await speichereKiZustimmung(funktion.funktion, an));
            toast.success(an ? texte.eingeschaltet(anbieter) : texte.ausgeschaltet);
        } catch (e) {
            toast.error(e instanceof Error ? e.message : 'Die Einstellung konnte nicht gespeichert werden.');
        } finally {
            setSpeichert(false);
        }
    };

    return (
        <div className="flex items-center gap-1 sm:col-span-2">
            <Schalter an={funktion.zugestimmt} beschriftung="Einschalten" disabled={speichert} onChange={an => void umschalten(an)} />
            {texte.hintergrund && texte.wirkung && (
                <HintergrundInfo titel={texte.titel} hintergrund={texte.hintergrund(anbieter)} wirkung={texte.wirkung(anbieter)} />
            )}
        </div>
    );
}
