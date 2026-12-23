import { useState } from 'react';
import { useToast } from '../../../ui/toast';
import { useConfirm } from '../../../ui/confirm-dialog';
import { useGeladeneDaten } from '../../../../hooks/useGeladeneDaten';
import { ladeNummernRegeln, speichereNummernRegel } from './nummernApi';
import { entwurfAus, istGeaendert, regelFuerServer, type NummernEntwurf } from './nummernEntwurf';
import { BEREICH_NAMEN, type NummernBereich, type NummernRegel } from './nummernTypen';

/** Lädt die drei Regeln, führt den Entwurf des offenen Bereichs und speichert ihn. */
export function useNummernRegeln(nachSpeichern: () => void) {
    const toast = useToast();
    const confirm = useConfirm();
    const laden = useGeladeneDaten('nummern-regeln', ladeNummernRegeln, toast.error);
    const [bereich, setBereich] = useState<NummernBereich>('AUFTRAG');
    // Antworten des Speicherns gelten, bis die Liste neu geladen ist.
    const [gespeichert, setGespeichert] = useState<{ basis: NummernRegel[] | null; regeln: NummernRegel[] }>({ basis: null, regeln: [] });
    const [entwurf, setEntwurf] = useState<NummernEntwurf | null>(null);
    const [speichert, setSpeichert] = useState(false);

    const neuere = gespeichert.basis === laden.daten ? gespeichert.regeln : [];
    const regel = [...neuere, ...(laden.daten ?? [])].find((r) => r.bereich === bereich);
    // Anderer Bereich oder neuer Stand vom Server: Entwurf beim Rendern neu beginnen.
    if (regel && entwurf?.gespeichert !== regel) setEntwurf(entwurfAus(regel));

    const geaendert = entwurf !== null && entwurf.gespeichert === regel && istGeaendert(entwurf);

    const verwerfenFragen = (confirmLabel: string) => confirm({
        title: 'Änderungen verwerfen?',
        message: `Die Änderungen an den Nummern für ${BEREICH_NAMEN[bereich]} sind noch nicht gespeichert.`,
        confirmLabel, cancelLabel: 'Weiter bearbeiten', variant: 'warning', standardFokus: 'abbrechen',
    });

    const wechsleBereich = async (ziel: NummernBereich) => {
        if (ziel === bereich || speichert) return;
        if (geaendert && !(await verwerfenFragen('Verwerfen und wechseln'))) return;
        setBereich(ziel);
    };

    const speichern = async () => {
        if (!entwurf) return;
        const ja = await confirm({
            title: `Nummern für ${BEREICH_NAMEN[bereich]} speichern?`,
            message: 'Gilt nur für neue Belege. Bestehende bleiben unverändert.',
            confirmLabel: 'Speichern', variant: 'info',
        });
        if (!ja) return;
        setSpeichert(true);
        const ergebnis = await speichereNummernRegel(regelFuerServer(entwurf));
        setSpeichert(false);
        if ('regel' in ergebnis) {
            setGespeichert({ basis: laden.daten, regeln: [ergebnis.regel, ...neuere.filter((r) => r.bereich !== bereich)] });
            toast.success(`Nummern für ${BEREICH_NAMEN[bereich]} gespeichert.`);
            nachSpeichern();
            return;
        }
        toast.error(ergebnis.fehler);
        if (ergebnis.veraltet) {
            laden.neuLaden();
            nachSpeichern();
        }
    };

    return {
        bereich, wechsleBereich, entwurf, setEntwurf, geaendert, speichert, speichern,
        verlassenFragen: () => verwerfenFragen('Verwerfen und wechseln'),
        laedt: laden.laedt, fehler: laden.daten ? null : laden.fehler, neuLaden: laden.neuLaden,
    };
}
