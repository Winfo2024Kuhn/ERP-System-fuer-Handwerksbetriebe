import { Ban, Check, Clock, X, type LucideIcon } from 'lucide-react';
import { StatusChip, type StatusChipArt } from '../../components/ui/status-chip';
import type { AntragStatus } from './meinUrlaubApi';
import { statusText } from './urlaubsTexte';

const STATUS: Record<AntragStatus, { art: StatusChipArt; symbol: LucideIcon }> = {
    OFFEN: { art: 'achtung', symbol: Clock },
    GENEHMIGT: { art: 'gut', symbol: Check },
    ABGELEHNT: { art: 'schlecht', symbol: X },
    STORNIERT: { art: 'neutral', symbol: Ban },
};

export function AntragStatusChip({ status }: { status: AntragStatus }) {
    return <StatusChip art={STATUS[status].art} symbol={STATUS[status].symbol}>{statusText(status)}</StatusChip>;
}
