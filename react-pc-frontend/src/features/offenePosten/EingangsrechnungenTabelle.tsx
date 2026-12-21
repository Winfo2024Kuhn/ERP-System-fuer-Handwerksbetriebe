import { Fragment, useMemo, type ReactNode } from 'react';
import { Card } from '../../components/ui/card';
import { cn } from '../../lib/utils';
import { gruppiereMitGutschriften, type Eingangsrechnung } from './eingangsrechnung';

const KOPF = 'px-4 py-2.5 text-xs font-semibold uppercase tracking-wide text-slate-500';

const AUSRICHTUNG = { left: 'text-left', center: 'text-center', right: 'text-right' } as const;

const SPALTEN: { text: string; ausrichtung: keyof typeof AUSRICHTUNG }[] = [
    { text: 'Lieferant', ausrichtung: 'left' },
    { text: 'Rechnungsnr.', ausrichtung: 'left' },
    { text: 'Datum', ausrichtung: 'left' },
    { text: 'Fällig', ausrichtung: 'left' },
    { text: 'Skonto', ausrichtung: 'center' },
    { text: 'Netto', ausrichtung: 'right' },
    { text: 'Brutto', ausrichtung: 'right' },
    { text: 'Dokument', ausrichtung: 'center' },
    { text: 'Genehmigt', ausrichtung: 'center' },
    { text: 'Status', ausrichtung: 'center' },
];

interface Props {
    items: readonly Eingangsrechnung[];
    /** Kopf-Haken der Auswahlspalte; `null` = keine Auswahlspalte. */
    kopfAuswahl: ReactNode | null;
    renderZeile: (item: Eingangsrechnung, istGutschrift: boolean) => ReactNode;
}

/** Tabelle der Eingangsrechnungen; Gutschriften stehen eingerückt unter ihrer Rechnung. */
export function EingangsrechnungenTabelle({ items, kopfAuswahl, renderZeile }: Props) {
    const gruppen = useMemo(() => gruppiereMitGutschriften(items), [items]);
    return (
        <Card className="overflow-hidden border-0 shadow-sm rounded-xl">
            <div className="overflow-x-auto">
                <table className="w-full">
                    <thead>
                        <tr className="bg-slate-50 border-b border-slate-200">
                            {kopfAuswahl !== null && <th className="w-10 py-2 pl-3 pr-0 text-left">{kopfAuswahl}</th>}
                            {SPALTEN.map(({ text, ausrichtung }) => (
                                <th key={text} className={cn(KOPF, AUSRICHTUNG[ausrichtung])}>{text}</th>
                            ))}
                        </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                        {gruppen.map(({ item, children }) => (
                            <Fragment key={item.id}>
                                {renderZeile(item, false)}
                                {children.map(kind => renderZeile(kind, true))}
                            </Fragment>
                        ))}
                    </tbody>
                </table>
            </div>
        </Card>
    );
}
