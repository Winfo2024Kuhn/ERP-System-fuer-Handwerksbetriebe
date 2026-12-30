import { LayoutGrid, List } from 'lucide-react';
import { SegmentAuswahl } from '../../components/ui/segment-auswahl';
import type { BestellungsUmfeld } from './umfeld';
import type { Ansicht } from './useAnsicht';

const ANSICHTEN = [
    { wert: 'karten', text: 'Karten', symbol: LayoutGrid },
    { wert: 'liste', text: 'Liste', symbol: List },
];

/** „Karten | Liste“, steht in jedem Reiter und in der Suche rechts über den Bestellungen. */
export function AnsichtSchalter({ umfeld }: { umfeld: Pick<BestellungsUmfeld, 'ansicht' | 'onAnsicht'> }) {
    return <SegmentAuswahl beschriftung="Ansicht" className="shrink-0" optionen={ANSICHTEN} wert={umfeld.ansicht} onChange={wert => umfeld.onAnsicht(wert as Ansicht)} />;
}
