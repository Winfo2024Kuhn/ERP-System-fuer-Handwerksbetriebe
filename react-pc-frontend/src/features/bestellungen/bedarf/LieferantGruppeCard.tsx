import { useMemo, useState } from 'react';
import { ChevronDown, ChevronRight, Download, Mail } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { Card } from '../../../components/ui/card';
import { BESTELLANFRAGE_PER_EMAIL_AKTIV } from '../../../lib/freigaben';
import { BedarfTabelle } from './BedarfTabelle';
import { formatKg, gesamtKilogramm, projektAnzahl } from './bedarfGruppen';
import type { LieferantGruppe } from './bedarfTypen';

interface LieferantGruppeCardProps {
    gruppe: LieferantGruppe;
    onToggleBestellt: (id: number, bestellt: boolean) => Promise<void>;
    onEmailClick: (lieferantId: number, lieferantName: string) => void;
    /** Positionen, deren Haken gerade gespeichert wird (gesperrt). */
    inArbeit?: ReadonlySet<number>;
}

/** Aufklappbare Karte eines Lieferanten mit Kennzahlen, PDF und (freigegeben) E-Mail. */
export function LieferantGruppeCard({ gruppe, onToggleBestellt, onEmailClick, inArbeit }: LieferantGruppeCardProps) {
    const [expanded, setExpanded] = useState(true);
    const totalKg = useMemo(() => gesamtKilogramm(gruppe.items), [gruppe.items]);
    const anzahlProjekte = useMemo(() => projektAnzahl(gruppe.items), [gruppe.items]);

    const handlePdfExport = () => {
        if (gruppe.lieferantId) {
            window.open(`/api/bestellungen/lieferant/${gruppe.lieferantId}/pdf`, '_blank');
        }
    };

    return (
        <Card className="overflow-hidden">
            <div
                className="flex items-center justify-between p-4 bg-slate-50 border-b border-slate-200 cursor-pointer"
                onClick={() => setExpanded(!expanded)}
            >
                <div className="flex items-center gap-3">
                    {expanded ? (
                        <ChevronDown className="w-5 h-5 text-slate-500" />
                    ) : (
                        <ChevronRight className="w-5 h-5 text-slate-500" />
                    )}
                    <div>
                        <h3 className="font-semibold text-slate-900">
                            {gruppe.lieferantName || 'Ohne Lieferant'}
                        </h3>
                        <div className="flex items-center gap-4 text-sm text-slate-500">
                            {anzahlProjekte > 0 && (
                                <span>{anzahlProjekte} Projekte</span>
                            )}
                            <span>{gruppe.items.length} Positionen</span>
                            {totalKg > 0 && (
                                <span>{formatKg(totalKg)} kg</span>
                            )}
                        </div>
                    </div>
                </div>

                <div className="flex items-center gap-2" onClick={e => e.stopPropagation()}>
                    <Button
                        variant="outline"
                        size="sm"
                        onClick={handlePdfExport}
                        disabled={!gruppe.lieferantId}
                    >
                        <Download className="w-4 h-4 mr-1" />
                        PDF
                    </Button>
                    {BESTELLANFRAGE_PER_EMAIL_AKTIV && (
                        <Button
                            size="sm"
                            onClick={() => gruppe.lieferantId && onEmailClick(gruppe.lieferantId, gruppe.lieferantName)}
                            disabled={!gruppe.lieferantId}
                            className="bg-rose-600 text-white hover:bg-rose-700"
                        >
                            <Mail className="w-4 h-4 mr-1" />
                            E-Mail
                        </Button>
                    )}
                </div>
            </div>

            {expanded && <BedarfTabelle items={gruppe.items} onToggleBestellt={onToggleBestellt} inArbeit={inArbeit} />}
        </Card>
    );
}
