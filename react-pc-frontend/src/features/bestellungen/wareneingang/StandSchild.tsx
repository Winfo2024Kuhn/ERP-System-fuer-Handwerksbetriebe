import { StatusChip } from '../../../components/ui/status-chip';
import { STAENDE } from './stand';
import type { LieferungStand } from './wareneingangTypen';

/** Stand einer Lieferung, überall mit demselben Text und Symbol. */
export function StandSchild({ stand }: { stand: LieferungStand }) {
    const { text, art, symbol } = STAENDE[stand];
    return <StatusChip art={art} symbol={symbol}>{text}</StatusChip>;
}
