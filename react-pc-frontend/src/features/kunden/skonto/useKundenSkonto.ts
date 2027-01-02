import { useState } from 'react';
import { entwurfAus, pruefeSkonto, werteAus, type KundenSkonto, type SkontoEntwurf, type SkontoRegel } from '../../../lib/skonto';
import { useSkontoVorgabe } from '../../../hooks/useSkontoVorgabe';

const startVon = ({ skontoRegel, skontoProzent, skontoTage }: KundenSkonto) =>
    ({ regel: skontoRegel ?? 'STANDARD' as SkontoRegel, entwurf: entwurfAus(werteAus(skontoProzent, skontoTage)) });

/**
 * Skonto im Kundenformular (Anlegen und Bearbeiten). Ändern lässt es sich nur bei „Je Kunde einstellbar“;
 * sonst schickt das Formular kein Skonto mit, und der Server lässt das gespeicherte stehen.
 */
export function useKundenSkonto(kunde: KundenSkonto) {
    const vorgabe = useSkontoVorgabe();
    const [stand, setStand] = useState(() => startVon(kunde));
    const [fehlerZeigen, setFehlerZeigen] = useState(false);
    const { regel, entwurf } = stand;

    const zuruecksetzen = (neu: KundenSkonto) => {
        setStand(startVon(neu));
        setFehlerZeigen(false);
    };

    /** Felder für die Anfrage oder die Meldung, was noch fehlt. */
    const baueFelder = (): { fehler: string } | { felder: KundenSkonto } => {
        if (vorgabe?.modus !== 'JE_KUNDE') return { felder: {} };
        if (regel !== 'EIGENES') return { felder: { skontoRegel: regel, skontoProzent: null, skontoTage: null } };
        const geprueft = pruefeSkonto(entwurf);
        setFehlerZeigen(!geprueft.gueltig);
        if (!geprueft.gueltig) return { fehler: 'Trag beim Skonto Prozent und Tage ein.' };
        return { felder: { skontoRegel: regel, skontoProzent: geprueft.werte.prozent, skontoTage: geprueft.werte.tage } };
    };

    return {
        vorgabe, regel, entwurf, fehlerZeigen,
        setRegel: (neu: SkontoRegel) => setStand(alt => ({ ...alt, regel: neu })),
        setEntwurf: (neu: SkontoEntwurf) => setStand(alt => ({ ...alt, entwurf: neu })),
        zuruecksetzen, baueFelder,
    };
}

export type KundenSkontoSteuerung = ReturnType<typeof useKundenSkonto>;
