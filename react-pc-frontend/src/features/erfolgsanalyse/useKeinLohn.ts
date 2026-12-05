import { useState } from 'react';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { nimmKeinLohnZurueck, vermerkeKeinLohn } from '../mitarbeiter/lohnabrechnungApi';
import type { FehlendeLohnabrechnung } from './erfolgsanalyseTypen';
import { eintragSchluessel, keinLohnText } from './lohnLueckenRegeln';

const lohnMonat = ({ mitarbeiterId, jahr, monat }: FehlendeLohnabrechnung) => ({ mitarbeiterId, jahr, monat });

/**
 * „Kein Lohn in diesem Monat“ ohne Rückfrage: Zeile sofort ausblenden, Vermerk speichern,
 * per Toast rückgängig machen. Scheitert der Aufruf, kommt die Zeile zurück.
 */
export function useKeinLohn(onGeaendert: () => void) {
    const toast = useToast();
    const [ausgeblendet, setAusgeblendet] = useState<ReadonlySet<string>>(new Set());

    const setzeSichtbar = (e: FehlendeLohnabrechnung, sichtbar: boolean) => setAusgeblendet(alt => {
        const neu = new Set(alt);
        if (sichtbar) neu.delete(eintragSchluessel(e));
        else neu.add(eintragSchluessel(e));
        return neu;
    });

    const zuruecknehmen = (e: FehlendeLohnabrechnung) => {
        nimmKeinLohnZurueck(lohnMonat(e))
            .then(() => {
                setzeSichtbar(e, true);
                onGeaendert();
            })
            .catch(err => toast.error(fehlerText(err, 'Der Vermerk „Kein Lohn“ konnte nicht zurückgenommen werden.')));
    };

    const vermerken = (e: FehlendeLohnabrechnung) => {
        setzeSichtbar(e, false);
        vermerkeKeinLohn(lohnMonat(e))
            .then(() => {
                toast.success(keinLohnText(e), { aktion: { label: 'Rückgängig', onClick: () => zuruecknehmen(e) } });
                onGeaendert();
            })
            .catch(err => {
                setzeSichtbar(e, true);
                toast.error(fehlerText(err, 'Der Vermerk „Kein Lohn“ konnte nicht gespeichert werden.'));
            });
    };

    return { ausgeblendet, vermerken };
}
