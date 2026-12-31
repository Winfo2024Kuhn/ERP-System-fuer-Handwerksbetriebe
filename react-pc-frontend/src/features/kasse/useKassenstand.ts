import { useToast } from '../../components/ui/toast';
import { useGeladeneDaten } from '../../hooks/useGeladeneDaten';
import { ladeKassenstand } from './kasseApi';

/** Bargeld und Mindestbestand für die Vorschau „Danach in der Kasse“. `stand` ist `null`, bis er da ist. */
export function useKassenstand(aktiv = true) {
    const toast = useToast();
    const { daten, neuLaden } = useGeladeneDaten(aktiv ? 'kassenstand' : null, ladeKassenstand, toast.error);
    return { stand: daten, neuLaden };
}
