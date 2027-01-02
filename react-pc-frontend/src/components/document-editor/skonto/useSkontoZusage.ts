import { useCallback, useEffect, useRef } from 'react';
import { useConfirm } from '../../ui/confirm-dialog';
import { tiefGleich } from '../../../lib/aenderungsVerlauf';
import type { SkontoWerte } from '../../../lib/skonto';
import { istSchlechter, rueckfrageText, type SkontoZusage } from '../../../lib/skontoZusage';
import type { SkontoEingabe } from './SkontoPopover';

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
    /** Eingabe im offenen Popover. */
    const eingabeRef = useRef<SkontoEingabe | null>(null);
    /** Eingegeben, aber noch nicht bestätigt; `undefined` = nichts offen. */
    const wartetRef = useRef<SkontoWerte | null | undefined>(undefined);
    /** In dieser Sitzung bestätigter Wert und die Zusage, von der er abweicht. */
    const bestaetigtRef = useRef<{ wert: SkontoWerte | null; bezug: SkontoZusage } | undefined>(undefined);
    /** Die laufende Rückfrage: Wer inzwischen speichern will, wartet auf dieselbe Antwort. */
    const frageRef = useRef<Promise<void> | null>(null);

    const aendere = useCallback((neu: SkontoWerte | null | undefined) => {
        if (neu === undefined) {
            wartetRef.current = undefined;
            return;
        }
        const schlechter = istSchlechter(neu, zusage);
        // Nur wer schon unter der Zusage liegt, hat das bestätigt. Von der Zusage weg fragt jede Verschlechterung neu.
        const gedeckt = bestaetigtRef.current ? bestaetigtRef.current.wert : gespeichert;
        const erlaubt = istSchlechter(skonto, zusage) && gedeckt !== undefined && istSchlechter(gedeckt, zusage) && !istSchlechter(neu, gedeckt);
        if (schlechter && !erlaubt) {
            wartetRef.current = neu;
            if (neu === null) schliessePopover();
            return;
        }
        wartetRef.current = undefined;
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
        if (trotzdem) bestaetigtRef.current = { wert: neu, bezug };
        return trotzdem;
    }, [confirm]);

    /** Stellt die offene Rückfrage; `null`, wenn nichts zu klären ist. */
    const klaere = useCallback((): Promise<void> | null => {
        const neu = wartetRef.current;
        if (frageRef.current || neu === undefined || !zusage) return frageRef.current;
        frageRef.current = frage(zusage, neu).then(trotzdem => {
            frageRef.current = null;
            wartetRef.current = undefined;
            if (trotzdem) uebernimm(neu);
            else if (istSchlechter(skonto, zusage)) uebernimm(werteDer(zusage));
        });
        return frageRef.current;
    }, [zusage, skonto, frage, uebernimm]);

    useEffect(() => { if (!popoverOffen) void klaere(); }, [popoverOffen, klaere]);

    /**
     * Vor dem Speichern: offene Eingabe übernehmen und eine fällige Rückfrage abwarten.
     * `null`, wenn sich am Skonto nichts ändert; dann kann sofort gespeichert werden.
     */
    const abschliessen = useCallback((): Promise<void> | null => {
        const uebernommen = eingabeRef.current?.abschliessen() ?? false;
        if (wartetRef.current !== undefined) schliessePopover();
        return klaere() ?? (uebernommen ? Promise.resolve() : null);
    }, [klaere, schliessePopover]);

    /** Der Server hat das Speichern wegen der Zusage abgelehnt: dieselbe Frage, danach kann neu gespeichert werden. */
    const klaereKonflikt = useCallback(async (bezug: SkontoZusage, wert: SkontoWerte | null) => {
        if (!await frage(bezug, wert)) uebernimm(werteDer(bezug));
    }, [frage, uebernimm]);

    // Auch über Rückgängig: Entspricht das Skonto wieder der Zusage, ist die Bestätigung verbraucht (wie auf dem Server).
    useEffect(() => {
        if (bestaetigtRef.current && !istSchlechter(skonto, bestaetigtRef.current.bezug)) bestaetigtRef.current = undefined;
    }, [skonto]);

    /** Zusatz fürs Speichern, solange der Wert unter der Zusage liegt und durch die Antwort auf die Rückfrage gedeckt ist. */
    const felder = useCallback((wert: SkontoWerte | null | undefined) => {
        const bestaetigt = bestaetigtRef.current;
        const gedeckt = wert !== undefined && bestaetigt !== undefined && istSchlechter(wert, bestaetigt.bezug) && !istSchlechter(wert, bestaetigt.wert);
        return gedeckt ? { skontoAbweichungBestaetigt: true } : {};
    }, []);

    return {
        eingabeRef,
        aendere,
        abschliessen,
        schlechter: istSchlechter(skonto, zusage),
        uebernimmZusage: () => { if (zusage) aendere(werteDer(zusage)); },
        klaereKonflikt,
        felder,
    };
}
