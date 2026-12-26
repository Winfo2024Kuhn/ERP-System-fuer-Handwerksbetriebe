import { useToast } from '../../components/ui/toast';
import { useEntprellterWert } from '../../hooks/useEntprellterWert';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { ladeVorschau, type AntragEingabe } from './meinUrlaubApi';

const VERZOEGERUNG_MS = 300;

/** Rechnet beim Ändern des Zeitraums live nach, was der Urlaub kostet. Andere Arten kosten keine Urlaubstage. */
export function useUrlaubsVorschau({ typ, von, bis }: AntragEingabe, stand: number) {
    const toast = useToast();
    const schluessel = typ === 'URLAUB' && von && bis >= von ? `${von}|${bis}|${stand}` : null;
    const entprellt = useEntprellterWert(schluessel, VERZOEGERUNG_MS);
    const { daten, veraltet, laedt } = useGeladeneDaten(entprellt, (signal) => ladeVorschau(von, bis, signal), toast.error);
    const passt = schluessel !== null && schluessel === entprellt && !veraltet && !laedt;
    return { vorschau: passt ? daten : null, rechnet: schluessel !== null && (schluessel !== entprellt || laedt) };
}
