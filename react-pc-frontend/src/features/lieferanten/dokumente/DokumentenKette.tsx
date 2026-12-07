import { useMemo } from 'react';
import { FilePlus2, Link2, User } from 'lucide-react';
import type { LieferantDokument, LieferantDokumentenKette } from '../../../types';
import type { PositionsTreffer } from '../../../lib/positionsTreffer';
import { Button } from '../../../components/ui/button';
import { Card } from '../../../components/ui/card';
import { PositionsTrefferZeile } from '../../../components/PositionsTrefferZeile';
import { KettenLinie } from '../../bestellungen/KettenLinie';
import { cn } from '../../../lib/utils';
import { formatEur } from '../../../lib/dezimalZahl';
import { getConfig } from './dokumentTypConfig';
import { alsLinienDokument, kettenVerbindungen } from './dokumentGruppen';
import { AusgeblendetBadge, AusgeblendetInfo } from './Ausgeblendet';
import { ZuordnungsAnzeige } from './ZuordnungsAnzeige';
import { ERechnungHinweis } from './ERechnungHinweis';
import { erechnungArt } from './erechnungRegeln';

interface Props {
    kette: LieferantDokumentenKette;
    /** Öffnet den Dialog „Dokument bearbeiten“ (Zeilen-Klick und Stift). */
    onBearbeiten: (dok: LieferantDokument) => void;
    onNavigate: (pfad: string) => void;
    /** Öffnet die Suche nach Dokumenten, die noch zur Kette gehören. */
    onDokumentHinzufuegen: () => void;
    /** Treffer der Positionssuche je Dokument-ID */
    positionsTreffer: ReadonlyMap<number, PositionsTreffer>;
    suchbegriff: string;
}

/** Zusammengehörige Belege eines Lieferanten als gerade Linie samt Zuordnungen. */
export function DokumentenKette({ kette, onBearbeiten, onNavigate, onDokumentHinzufuegen, positionsTreffer, suchbegriff }: Props) {
    const trefferInKette = kette.dokumente
        .map(dok => ({ dok, treffer: positionsTreffer.get(dok.id) }))
        .filter((eintrag): eintrag is { dok: LieferantDokument; treffer: PositionsTreffer } => eintrag.treffer !== undefined);

    const nachId = useMemo(() => new Map(kette.dokumente.map(dok => [dok.id, dok] as const)), [kette.dokumente]);
    const linienDokumente = useMemo(() => kette.dokumente.map(alsLinienDokument), [kette.dokumente]);
    const verbindungen = useMemo(() => kettenVerbindungen(kette.dokumente), [kette.dokumente]);

    // Alle Zuordnungen der Kette, jedes Ziel einmal
    const alleAnteile = useMemo(() => {
        const gesehen = new Set<string>();
        return kette.dokumente.flatMap(dok => dok.projektAnteile).filter(anteil => {
            const schluessel = `${anteil.projektId ?? ''}-${anteil.kostenstelleId ?? ''}`;
            if (gesehen.has(schluessel)) return false;
            gesehen.add(schluessel);
            return true;
        });
    }, [kette.dokumente]);

    const oeffne = (id: number) => {
        const dok = nachId.get(id);
        if (dok) onBearbeiten(dok);
    };

    return (
        <Card className="p-4">
            <div className="mb-3 flex items-center gap-2">
                <Link2 className="h-4 w-4 text-rose-500" aria-hidden="true" />
                <span className="text-sm font-medium text-slate-700">Kette: {kette.hauptDokumentNummer || `#${kette.id}`}</span>
                {/* Die Zeilen sind Klickflächen – das (i) zum Kennzeichen steht deshalb hier im Kopf. */}
                {kette.dokumente.some(dok => dok.ausgeblendet) && (
                    <span className="inline-flex items-center gap-0.5">
                        <AusgeblendetBadge />
                        <AusgeblendetInfo />
                    </span>
                )}
                {kette.gesamtBetrag != null && (
                    <span className="ml-auto text-sm font-semibold tabular-nums text-slate-900">{formatEur(kette.gesamtBetrag)}</span>
                )}
            </div>
            <KettenLinie
                dokumente={linienDokumente}
                verbindungen={verbindungen}
                onZeileKlick={linie => oeffne(linie.id)}
                onBearbeiten={linie => oeffne(linie.id)}
                zeilenZusatz={linie => {
                    const dok = nachId.get(linie.id);
                    const referenz = dok?.geschaeftsdaten?.referenzNummer;
                    if (!referenz && !dok?.uploadedByName && !dok?.ausgeblendet) return null;
                    return (
                        <span className="flex min-w-0 items-center gap-2">
                            {dok?.ausgeblendet && <AusgeblendetBadge />}
                            {referenz && <span className="truncate" title={referenz} data-kuerzung-erlaubt="">Ref: {referenz}</span>}
                            {dok?.uploadedByName && (
                                <span className="inline-flex min-w-0 items-center gap-1">
                                    <User className="h-3 w-3 flex-shrink-0" aria-hidden="true" />
                                    <span className="truncate" data-kuerzung-erlaubt="">{dok.uploadedByName}</span>
                                </span>
                            )}
                        </span>
                    );
                }}
                zeilenFuss={linie => {
                    // Ohne E-Rechnung keine leere Zeile unter dem Beleg
                    const dok = nachId.get(linie.id);
                    if (!dok || !erechnungArt(dok)) return null;
                    return (
                        <ERechnungHinweis
                            originalXmlUrl={dok.originalXmlUrl}
                            lesefassung={dok.lesefassung}
                            dateiname={dok.originalDateiname}
                            belegName={`${getConfig(dok.typ).label} ${dok.geschaeftsdaten?.dokumentNummer || dok.id}`}
                        />
                    );
                }}
                suchbegriff={suchbegriff}
                listenName={`Belege der Kette ${kette.hauptDokumentNummer || kette.id}`}
            />

            {trefferInKette.length > 0 && (
                <div className="mt-2 space-y-1">
                    {trefferInKette.map(({ dok, treffer }) => (
                        <div key={dok.id} className="flex min-w-0 items-start gap-2">
                            <span className={cn('shrink-0 text-[11px] font-semibold uppercase leading-5', getConfig(dok.typ).color)}>
                                {getConfig(dok.typ).label}
                                {dok.geschaeftsdaten?.dokumentNummer ? ` ${dok.geschaeftsdaten.dokumentNummer}` : ''}
                            </span>
                            <PositionsTrefferZeile trefferText={treffer.trefferText} weitereTreffer={treffer.weitereTreffer} suchbegriff={suchbegriff} className="leading-5" />
                        </div>
                    ))}
                </div>
            )}

            {alleAnteile.length > 0 && (
                <div className="mt-3 border-t border-slate-200/60 pt-3">
                    <p className="mb-1.5 text-xs font-medium uppercase tracking-wide text-slate-500">Zuordnungen</p>
                    <ZuordnungsAnzeige anteile={alleAnteile} onNavigate={onNavigate} />
                </div>
            )}

            <div className="mt-3 flex justify-end border-t border-slate-200/60 pt-3">
                <Button
                    size="sm"
                    variant="outline"
                    onClick={onDokumentHinzufuegen}
                    aria-label={kette.hauptDokumentNummer ? `Dokument zur Kette ${kette.hauptDokumentNummer} hinzufügen` : 'Dokument zur Kette hinzufügen'}
                    title="Fehlendes Dokument suchen, z. B. ein Werkstoffzeugnis oder die Rechnung"
                >
                    <FilePlus2 className="h-4 w-4" aria-hidden="true" />
                    Dokument hinzufügen
                </Button>
            </div>
        </Card>
    );
}
