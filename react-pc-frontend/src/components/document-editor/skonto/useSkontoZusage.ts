import { useCallback, useEffect, useRef, useState } from 'react';
import { useConfirm } from '../../ui/confirm-dialog';
import { tiefGleich } from '../../../lib/aenderungsVerlauf';
import type { SkontoWerte } from '../../../lib/skonto';
import { istSchlechter, rueckfrageText, type SkontoZusage } from '../../../lib/skontoZusage';

interface Parameter {
    zusage: SkontoZusage | null;
    skonto: SkontoWerte | null;
    /** Zuletzt gespeicherter Stand. Ist er schon schlechter, wurde das einmal bestätigt. */
    gespeichert: SkontoWerte | null | undefined;
    popoverOffen: boolean;
    schliessePopover: () => void;
    /** Setzt den Wert am Dokument (rückgängig machbar). */
    uebernimm: (skonto: SkontoWerte | null) => void;
}

const werteDer = ({ prozent, tage }: SkontoZusage): SkontoWerte => ({ prozent, tage });

/**
 * Hält zugesagtes Skonto ein: Schlechter als zugesagt gilt erst nach einer Rückfrage. Gefragt wird, wenn die Auswahl
 * zugeht (Ausschalten schließt sie selbst), nicht bei jedem Tastendruck. Bis dahin bleibt das Dokument unverändert.
 */
export function useSkontoZusage({ zusage, skonto, gespeichert, popoverOffen, schliessePopover, uebernimm }: Parameter) {
    const confirm = useConfirm();
    /** Eingegeben, aber noch nicht bestätigt; `undefined` = nichts offen. */
    const [wartet, setWartet] = useState<SkontoWerte | null | undefined>(undefined);
    /** In dieser Sitzung bestätigter Wert. */
    const bestaetigtRef = useRef<SkontoWerte | null | undefined>(undefined);
    const fragtRef = useRef(false);

    const aendere = useCallback((neu: SkontoWerte | null | undefined) => {
        if (neu === undefined) {
            setWartet(undefined);
            return;
        }
        const schlechter = istSchlechter(neu, zusage);
        const erlaubt = [bestaetigtRef.current, istSchlechter(gespeichert ?? null, zusage) ? gespeichert : undefined]
            .some(wert => wert !== undefined && !istSchlechter(neu, wert));
        if (schlechter && !erlaubt) {
            setWartet(neu);
            if (neu === null) schliessePopover();
            return;
        }
        setWartet(undefined);
        if (!schlechter) bestaetigtRef.current = undefined;
        if (!tiefGleich(neu, skonto)) uebernimm(neu);
    }, [zusage, gespeichert, skonto, schliessePopover, uebernimm]);

    const frage = useCallback(async (bezug: SkontoZusage, neu: SkontoWerte | null) => {
        const trotzdem = await confirm({
            title: 'Zugesagtes Skonto ändern?',
            message: rueckfrageText(bezug),
            confirmLabel: 'Trotzdem ändern',
            cancelLabel: 'Zusage behalten',
            variant: 'danger',
            loeschtNichts: true,
            standardFokus: 'abbrechen',
        });
        if (trotzdem) bestaetigtRef.current = neu;
        return trotzdem;
    }, [confirm]);

    useEffect(() => {
        if (popoverOffen || wartet === undefined || !zusage || fragtRef.current) return;
        fragtRef.current = true;
        void frage(zusage, wartet).then(trotzdem => {
            fragtRef.current = false;
            setWartet(undefined);
            if (trotzdem) uebernimm(wartet);
            else if (istSchlechter(skonto, zusage)) uebernimm(werteDer(zusage));
        });
    }, [popoverOffen, wartet, zusage, skonto, frage, uebernimm]);

    /** Der Server hat das Speichern wegen der Zusage abgelehnt: dieselbe Frage, danach kann neu gespeichert werden. */
    const klaereKonflikt = useCallback(async (bezug: SkontoZusage, wert: SkontoWerte | null) => {
        if (!await frage(bezug, wert)) uebernimm(werteDer(bezug));
    }, [frage, uebernimm]);

    /** Zusatz fürs Speichern, solange der Wert durch die Antwort auf die Rückfrage gedeckt ist. */
    const felder = useCallback((wert: SkontoWerte | null | undefined) => {
        const bestaetigt = bestaetigtRef.current;
        return wert !== undefined && bestaetigt !== undefined && !istSchlechter(wert, bestaetigt) ? { skontoAbweichungBestaetigt: true } : {};
    }, []);

    return {
        aendere,
        schlechter: istSchlechter(skonto, zusage),
        uebernimmZusage: () => { if (zusage) aendere(werteDer(zusage)); },
        klaereKonflikt,
        felder,
    };
}
