import { useEffect, useRef } from 'react';
import { CheckCircle2, CircleDashed, Archive, Package } from 'lucide-react';
import { InfoAbschnitt, InfoButton } from '../../components/ui/info-button';
import { cn } from '../../lib/utils';
import { belegBetrag } from './belegAngaben';
import { parseIsoDatum } from './bestellungenListe';
import { anzahlOffeneBelege, zuordnungsStatus, type LeistenDokument, type ZuordnungsStatus } from './belegLeisteLogik';

const STATUS: Record<ZuordnungsStatus, { text: string; Icon: typeof CheckCircle2; klasse: string }> = {
    offen: { text: 'offen', Icon: CircleDashed, klasse: 'text-amber-700' },
    zugeordnet: { text: 'zugeordnet', Icon: CheckCircle2, klasse: 'text-emerald-700' },
    lager: { text: 'Lager', Icon: Package, klasse: 'text-slate-600' },
    ausgeblendet: { text: 'abgelegt', Icon: Archive, klasse: 'text-slate-500' },
};

const formatDatum = (dokument: LeistenDokument): string => {
    const datum = parseIsoDatum(dokument.dokumentDatum) ?? parseIsoDatum(dokument.eingangsDatum);
    return datum ? datum.toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: 'numeric' }) : '–';
};

const betrag = (dokument: LeistenDokument) => belegBetrag({ typ: dokument.typ, betragBrutto: dokument.betragBrutto ?? dokument.betragNetto ?? null }) ?? '– €';

interface BelegLeisteProps {
    belege: LeistenDokument[];
    aktivId: number;
    onWaehlen: (id: number) => void;
    /** Nach einem Wechsel per Leiste den Fokus wieder auf den gewählten Beleg setzen (Tastatur). */
    autoFokus?: boolean;
}

/**
 * Leiste oben im Zuordnungsdialog, wenn eine Bestellung mehrere Rechnungen oder
 * Gutschriften hat: je Beleg ein Knopf mit Nummer, Datum, Betrag und Stand. Ein
 * Klick wechselt den Beleg im Dialog.
 */
export function BelegLeiste({ belege, aktivId, onWaehlen, autoFokus }: BelegLeisteProps) {
    const aktivRef = useRef<HTMLButtonElement>(null);
    const offen = anzahlOffeneBelege(belege);
    const titel = `${belege.some(b => b.typ === 'GUTSCHRIFT') ? 'Rechnungen und Gutschriften' : 'Rechnungen'} dieser Bestellung`;

    useEffect(() => {
        if (autoFokus) aktivRef.current?.focus();
    }, [autoFokus]);

    return (
        <div className="flex items-center gap-3 border-b border-slate-200 bg-white px-6 py-2">
            <div className="flex shrink-0 items-center gap-1 text-sm font-medium text-slate-700">
                <span>{titel}</span>
                <InfoButton titel="Mehrere Rechnungen und Gutschriften">
                    <InfoAbschnitt titel="Was passiert im Hintergrund?">
                        <p>
                            Zu einer Bestellung können mehrere Rechnungen gehören, zum Beispiel Teilrechnungen, und Gutschriften
                            für Rückgaben oder Nachlässe. Jeder Beleg wird für sich Projekten oder Kostenstellen zugeordnet.
                        </p>
                    </InfoAbschnitt>
                    <InfoAbschnitt titel="Was bewirkt das?">
                        <p>
                            Eine Rechnung erhöht die Kosten, eine Gutschrift senkt sie. Die Bestellung wechselt erst in den Reiter
                            „Vergangene“, wenn jede Rechnung und jede Gutschrift zugeordnet oder als Lagerbestellung markiert ist.
                            Schon Zugeordnetes kannst du hier ansehen und ändern.
                        </p>
                    </InfoAbschnitt>
                </InfoButton>
                <span className={cn(
                    'ml-1 rounded-full px-2 py-0.5 text-xs font-medium',
                    offen > 0 ? 'bg-amber-100 text-amber-800' : 'bg-emerald-100 text-emerald-800',
                )}>
                    {offen > 0 ? `noch ${offen} offen` : 'alle erledigt'}
                </span>
            </div>
            {/* px-1 py-1: Fokus-Ringe der Knöpfe am Scrollrand nicht abschneiden */}
            <div role="group" aria-label={titel} className="-my-1 flex min-w-0 flex-1 gap-2 overflow-x-auto px-1 py-1">
                {belege.map(beleg => {
                    const aktiv = beleg.id === aktivId;
                    const status = zuordnungsStatus(beleg);
                    const { text, Icon, klasse } = STATUS[status];
                    return (
                        <button
                            key={beleg.id}
                            ref={aktiv ? aktivRef : undefined}
                            type="button"
                            aria-pressed={aktiv}
                            onClick={() => { if (!aktiv) onWaehlen(beleg.id); }}
                            className={cn(
                                'inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-full border px-3 py-1 text-xs transition-colors',
                                'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500',
                                aktiv
                                    ? 'border-rose-400 bg-rose-50 font-medium text-rose-800'
                                    : 'border-slate-200 bg-white text-slate-700 hover:border-rose-200 hover:bg-rose-50/50',
                                status === 'ausgeblendet' && !aktiv && 'opacity-60',
                            )}
                        >
                            <span>{beleg.typ === 'GUTSCHRIFT' && 'Gutschrift '}{beleg.dokumentNummer || beleg.dateiname}</span>
                            <span aria-hidden="true" className="text-slate-300">·</span>
                            <span className="tabular-nums">{formatDatum(beleg)}</span>
                            <span aria-hidden="true" className="text-slate-300">·</span>
                            <span className="tabular-nums">{betrag(beleg)}</span>
                            <span aria-hidden="true" className="text-slate-300">·</span>
                            <span className={cn('inline-flex items-center gap-1', klasse)}>
                                <Icon className="h-3.5 w-3.5" aria-hidden="true" />
                                {text}
                            </span>
                        </button>
                    );
                })}
            </div>
        </div>
    );
}
