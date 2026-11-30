import { useMemo } from 'react';
import { useToast } from '../../components/ui/toast';
import { entwuerfeAus, pruefeEinstellungen } from './einstellungenEntwurf';
import { speichereEinstellungen } from './stundensatzApi';
import type { StundensatzErgebnis } from './stundensatzTypen';
import type { Speichere } from './useStundensatzDaten';

export interface EinstellungAenderung {
    interne?: string;
    gewinn?: string;
    wagnis?: string;
    aufschlag?: { abteilungId: number; entwurf: string };
}

/**
 * Interne Stunden, Gewinn, Wagnis und Aufschläge (Schritte 3 und 4). Jede
 * abgeschlossene Eingabe prüft alle Werte und schickt sie gesammelt per PUT.
 */
export function useEinstellungen(ergebnis: StundensatzErgebnis, speichere: Speichere) {
    const toast = useToast();
    const entwuerfe = useMemo(() => entwuerfeAus(ergebnis), [ergebnis]);

    const uebernimm = async (aenderung: EinstellungAenderung): Promise<boolean> => {
        const { aufschlag, ...rest } = aenderung;
        const neu = {
            ...entwuerfe,
            ...rest,
            aufschlaege: aufschlag ? { ...entwuerfe.aufschlaege, [aufschlag.abteilungId]: aufschlag.entwurf } : entwuerfe.aufschlaege,
        };
        const pruefung = pruefeEinstellungen(neu, ergebnis);
        if (!pruefung.gueltig) {
            toast.error(pruefung.meldung);
            return false;
        }
        if (pruefung.unveraendert) return true;
        return speichere(() => speichereEinstellungen(ergebnis.jahr, pruefung.anfrage));
    };

    return { entwuerfe, uebernimm };
}
