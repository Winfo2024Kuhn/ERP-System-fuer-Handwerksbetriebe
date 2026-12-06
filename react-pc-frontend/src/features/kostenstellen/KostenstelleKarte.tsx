import { Link } from 'react-router-dom';
import { Edit2, Trash2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { formatEur } from '../../lib/dezimalZahl';
import { AnteilBalken, ArtChip, TrendAnzeige } from './Bausteine';
import { berechneTrend } from './trend';
import { anteilProzent } from './uebersichtLogik';
import type { KostenstelleAuswertung } from './kostenstellenTypen';

interface Props {
    kostenstelle: KostenstelleAuswertung;
    /** Kosten aller Kostenstellen im Zeitraum, für den Anteil. */
    gesamtKosten: number;
    /** Adresse der Detailseite. */
    adresse: string;
    /** Ohne diese Rückrufe (kein Recht) gibt es keine Knöpfe zum Ändern. */
    onBearbeiten?: () => void;
    onLoeschen?: () => void;
}

/**
 * Karte einer Kostenstelle in der Übersicht. Die ganze Karte führt zur Detailseite:
 * Der Name ist ein echter Link, dessen Klickfläche die Karte ausfüllt. Bearbeiten und Löschen liegen als eigene Knöpfe darüber.
 */
export function KostenstelleKarte({ kostenstelle: ks, gesamtKosten, adresse, onBearbeiten, onLoeschen }: Props) {
    const anteil = anteilProzent(ks.summeDiesesJahr, gesamtKosten);
    return (
        <Card className="relative flex h-full flex-col gap-3 p-4 transition-shadow hover:shadow-md has-[a:focus-visible]:ring-2 has-[a:focus-visible]:ring-rose-500">
            <div className="flex items-start justify-between gap-2">
                <ArtChip typ={ks.typ} />
                {(onBearbeiten || onLoeschen) && (
                    <div className="relative z-10 -mr-1 -mt-1 flex shrink-0 gap-1">
                        {onBearbeiten && (
                            <Button variant="ghost" size="sm" onClick={onBearbeiten} aria-label={`${ks.bezeichnung} bearbeiten`} title="Kostenstelle bearbeiten">
                                <Edit2 className="h-4 w-4" aria-hidden="true" />
                            </Button>
                        )}
                        {onLoeschen && (
                            <Button variant="ghost" size="sm" onClick={onLoeschen} aria-label={`${ks.bezeichnung} löschen`} title="Kostenstelle löschen">
                                <Trash2 className="h-4 w-4" aria-hidden="true" />
                            </Button>
                        )}
                    </div>
                )}
            </div>

            <div className="min-w-0">
                <h2 className="line-clamp-2 break-words text-base font-semibold text-slate-900" title={ks.bezeichnung} data-kuerzung-erlaubt>
                    <Link to={adresse} className="after:absolute after:inset-0 after:rounded-lg hover:text-rose-700 focus:outline-none">
                        {ks.bezeichnung}
                    </Link>
                </h2>
                {ks.beschreibung && (
                    <p className="mt-1 line-clamp-2 break-words text-sm text-slate-600" title={ks.beschreibung} data-kuerzung-erlaubt>{ks.beschreibung}</p>
                )}
            </div>

            <div className="mt-auto space-y-2 border-t border-slate-100 pt-3">
                <div className="flex flex-wrap items-baseline justify-between gap-x-3">
                    <p className="text-lg font-bold tabular-nums text-slate-900">{formatEur(ks.summeDiesesJahr)}</p>
                    <p className="text-sm tabular-nums text-slate-600">
                        {ks.anzahlDiesesJahr} {ks.anzahlDiesesJahr === 1 ? 'Buchung' : 'Buchungen'}
                    </p>
                </div>
                <div className="flex items-center gap-2">
                    <AnteilBalken prozent={anteil} className="flex-1" />
                    <span className="whitespace-nowrap text-xs tabular-nums text-slate-600">{anteil} % der Gesamtkosten</span>
                </div>
                <TrendAnzeige trend={berechneTrend(ks.summeDiesesJahr, ks.summeVorjahr)} />
            </div>
        </Card>
    );
}
