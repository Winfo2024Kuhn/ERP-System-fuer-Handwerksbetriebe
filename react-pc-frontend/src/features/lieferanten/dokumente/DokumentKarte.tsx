import type { ReactNode } from 'react';
import { AlertCircle, Link2, Pencil, Trash2, User } from 'lucide-react';
import type { LieferantDokument } from '../../../types';
import type { PositionsTreffer } from '../../../lib/positionsTreffer';
import { Button } from '../../../components/ui/button';
import { Card } from '../../../components/ui/card';
import { PositionsTrefferZeile } from '../../../components/PositionsTrefferZeile';
import { cn } from '../../../lib/utils';
import { formatEur } from '../../../lib/dezimalZahl';
import { formatDatum } from '../../../lib/datum';
import { getConfig } from './dokumentTypConfig';
import { AusgeblendetBadge, AusgeblendetInfo } from './Ausgeblendet';
import { ZuordnungsAnzeige } from './ZuordnungsAnzeige';
import { ERechnungHinweis } from './ERechnungHinweis';

interface Props {
    dokument: LieferantDokument;
    /** Öffnet den Dialog „Dokument bearbeiten“ (Stift und Klick auf die Nummer). */
    onBearbeiten: () => void;
    onNavigate: (pfad: string) => void;
    /** „Zu Kette zuordnen“ – fehlt bei Sonstigem, das in keine Kette gehört. */
    onZuKetteZuordnen?: () => void;
    onDelete?: () => void;
    /** Getroffene Position, wenn die Positionssuche dieses Dokument gefunden hat */
    treffer?: PositionsTreffer;
    suchbegriff: string;
}

function Zeile({ titel, children }: { titel: ReactNode; children: ReactNode }) {
    return (
        <div className="flex justify-between gap-2">
            <span className="text-slate-500">{titel}</span>
            <span className="min-w-0 truncate text-right font-medium text-slate-800">{children}</span>
        </div>
    );
}

/** Ein Einzeldokument im Lieferanten-Reiter „Dokumente“. */
export function DokumentKarte({ dokument, onBearbeiten, onNavigate, onZuKetteZuordnen, onDelete, treffer, suchbegriff }: Props) {
    const config = getConfig(dokument.typ);
    const gd = dokument.geschaeftsdaten;
    const hatZuordnung = dokument.projektAnteile.length > 0;
    const confidence = gd?.aiConfidence;
    const name = `${config.label} ${gd?.dokumentNummer || dokument.originalDateiname}`;

    return (
        <Card className={cn('group relative border p-4 transition-shadow hover:shadow-md', config.bgColor, config.borderColor)}>
            <div className="mb-2 flex items-center justify-between">
                <span className={cn('inline-flex items-center gap-1 rounded-full bg-white/80 px-2 py-0.5 text-xs font-semibold uppercase', config.color)}>
                    {config.icon && <config.icon className="h-3.5 w-3.5" aria-hidden="true" />}
                    {config.label}
                </span>
                <div className="flex items-center gap-1">
                    {dokument.ausgeblendet && (
                        <span className="inline-flex items-center gap-0.5">
                            <AusgeblendetBadge />
                            <AusgeblendetInfo />
                        </span>
                    )}
                    {confidence !== undefined && (
                        <span className={cn('rounded px-1.5 py-0.5 text-xs',
                            confidence >= 0.9 ? 'bg-green-100 text-green-700' : confidence >= 0.7 ? 'bg-yellow-100 text-yellow-700' : 'bg-red-100 text-red-700')}>
                            {Math.round(confidence * 100)}%
                        </span>
                    )}
                    <button
                        type="button"
                        onClick={(e) => { e.stopPropagation(); onBearbeiten(); }}
                        aria-label={`${name} bearbeiten`}
                        title="Bearbeiten"
                        className="rounded p-1 text-slate-500 transition-colors hover:bg-white hover:text-rose-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                    >
                        <Pencil className="h-4 w-4" aria-hidden="true" />
                    </button>
                    {onDelete && (
                        <button
                            type="button"
                            onClick={(e) => { e.stopPropagation(); onDelete(); }}
                            title="Beleg löschen (nur Admin)"
                            aria-label="Beleg löschen"
                            className="rounded p-1 text-slate-300 opacity-0 transition-opacity hover:bg-rose-50 hover:text-rose-600 focus-visible:opacity-100 group-hover:opacity-100"
                        >
                            <Trash2 className="h-4 w-4" aria-hidden="true" />
                        </button>
                    )}
                </div>
            </div>

            <button type="button" onClick={onBearbeiten} className="w-full text-left">
                <h4 className="truncate font-semibold text-slate-900">{gd?.dokumentNummer || 'Keine Nummer'}</h4>
                <p className="truncate text-xs text-slate-500">{dokument.originalDateiname}</p>
            </button>
            <ERechnungHinweis
                originalXmlUrl={dokument.originalXmlUrl}
                lesefassung={dokument.lesefassung}
                dateiname={dokument.originalDateiname}
                belegName={name}
                className="mt-2"
            />
            {treffer && (
                <PositionsTrefferZeile trefferText={treffer.trefferText} weitereTreffer={treffer.weitereTreffer} suchbegriff={suchbegriff} className="mt-2" />
            )}

            <div className="mt-3 space-y-1 text-sm">
                <Zeile titel="Datum:">{formatDatum(gd?.dokumentDatum) || '–'}</Zeile>
                {gd?.referenzNummer && <Zeile titel="Referenz:">{gd.referenzNummer}</Zeile>}
                {gd?.betragBrutto != null && <Zeile titel="Betrag:"><span className="font-semibold tabular-nums">{formatEur(gd.betragBrutto)}</span></Zeile>}
                {dokument.uploadedByName && (
                    <Zeile titel={<span className="flex items-center gap-1 text-xs"><User className="h-3 w-3" aria-hidden="true" /> Erfasst von:</span>}>
                        {dokument.uploadedByName}
                    </Zeile>
                )}
            </div>

            {gd?.manuellePruefungErforderlich && (
                <div className="mt-3 flex items-center gap-1.5 rounded border border-red-200 bg-red-50 px-2 py-1 text-xs text-red-600">
                    <AlertCircle className="h-3 w-3" aria-hidden="true" />
                    Manuelle Prüfung erforderlich
                </div>
            )}
            {hatZuordnung ? (
                <div className="mt-3 border-t border-slate-200/60 pt-2">
                    <ZuordnungsAnzeige anteile={dokument.projektAnteile} onNavigate={onNavigate} />
                </div>
            ) : (
                <div className="mt-3 flex items-center gap-1.5 rounded bg-amber-50 px-2 py-1 text-xs text-amber-700">
                    <AlertCircle className="h-3 w-3" aria-hidden="true" />
                    Kein Projekt zugeordnet
                </div>
            )}

            {onZuKetteZuordnen && (
                <div className="mt-3 flex justify-end border-t border-slate-200/60 pt-2">
                    <Button
                        size="sm"
                        variant="outline"
                        className="bg-white"
                        onClick={(e) => { e.stopPropagation(); onZuKetteZuordnen(); }}
                        aria-label={`${name} zu Kette zuordnen`}
                        title="Passende Bestellung suchen und dieses Dokument dort anhängen"
                    >
                        <Link2 className="h-4 w-4" aria-hidden="true" />
                        Zu Kette zuordnen
                    </Button>
                </div>
            )}
        </Card>
    );
}
