import { useState } from 'react';
import { useConfirm } from '../../components/ui/confirm-dialog';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { RUECKGAENGIG_MS } from '../../lib/rueckgaengig';
import { ordneAutomatischZu, speichereZuordnung } from './zeugnisApi';
import type { Zeile } from './zeugnisTypen';

/** Zuordnung einer Zeugnis-Zeile zu Positionen: jede Änderung wird sofort gespeichert. */
export function useZeilenZuordnung(zeile: Zeile, onGeaendert: (zeile: Zeile) => void) {
    const toast = useToast();
    const confirm = useConfirm();
    const [laeuft, setLaeuft] = useState(false);
    const name = zeile.bezeichnung;

    /** `true`, wenn der Server die Änderung angenommen hat. */
    const fuehreAus = async (anfrage: () => Promise<Zeile>, meldung: string, rueckgaengig?: () => void): Promise<boolean> => {
        setLaeuft(true);
        try {
            const neu = await anfrage();
            toast.success(meldung, rueckgaengig && { dauerMs: RUECKGAENGIG_MS, aktion: { label: 'Rückgängig', onClick: rueckgaengig } });
            onGeaendert(neu);
            return true;
        } catch (err) {
            toast.error(fehlerText(err, 'Die Zuordnung konnte nicht gespeichert werden.'));
            return false;
        } finally {
            setLaeuft(false);
        }
    };

    const automatisch = () => fuehreAus(() => ordneAutomatischZu(zeile.id), `„${name}“ wird wieder automatisch zugeordnet.`);
    const speichere = (positionIds: number[]) => fuehreAus(() => speichereZuordnung(zeile.id, positionIds), `Zuordnung von „${name}“ gespeichert.`);
    const sicher = zeile.zuordnung.positionen.map(p => p.positionId);

    /** Speichern ersetzt alles, deshalb gehen die schon zugeordneten Positionen immer mit. */
    const speichereVorschlaege = (positionIds: number[]) => speichere([...new Set([...sicher, ...positionIds])]);

    /**
     * Die schon zugeordneten Positionen bleiben. „Rückgängig“ gibt es nur, wenn die automatische Zuordnung den
     * alten Stand wieder herstellt. Nach einer Handentscheidung geht das nicht, deshalb wird vorher gefragt.
     */
    const lehneVorschlaegeAb = async () => {
        const vonHand = zeile.zuordnung.herkunft === 'HAND';
        if (vonHand && !await confirm({
            title: 'Vorschläge ablehnen?',
            message: 'Das lässt sich nicht rückgängig machen. Eine Position kannst du weiter selbst auswählen.',
            confirmLabel: 'Ablehnen', cancelLabel: 'Abbrechen', variant: 'warning',
        })) return false;
        return fuehreAus(() => speichereZuordnung(zeile.id, sicher), `Vorschläge für „${name}“ abgelehnt.`, vonHand ? undefined : () => void automatisch());
    };

    /** Löst eine bestehende Zuordnung. */
    const entferne = () => {
        const { herkunft } = zeile.zuordnung;
        return fuehreAus(() => speichereZuordnung(zeile.id, []), `Zuordnung von „${name}“ entfernt.`, () => {
            void (herkunft === 'HAND' ? speichere(sicher) : automatisch());
        });
    };

    /** Legt fest, dass es zu einer offenen Zeile keine Position gibt. */
    const keinePosition = () => fuehreAus(() => speichereZuordnung(zeile.id, []), `„${name}“ gehört zu keiner Position.`, () => void automatisch());

    return { laeuft, keinePosition, speichere, speichereVorschlaege, lehneVorschlaegeAb, entferne, automatisch };
}
