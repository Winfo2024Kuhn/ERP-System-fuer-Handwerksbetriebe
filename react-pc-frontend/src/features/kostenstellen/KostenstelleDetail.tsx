import { useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, CalendarOff, Download, Edit2, Loader2, SearchX } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { PageLayout } from '../../components/layout/PageLayout';
import { VerbindungsHinweis } from '../../components/ui/lade-anzeige';
import { useToast } from '../../components/ui/toast';
import { cn } from '../../lib/utils';
import { ArtChip } from './Bausteine';
import { BuchungenBereich } from './BuchungenBereich';
import { GroessteLieferanten } from './GroessteLieferanten';
import { KostenstelleDetailKennzahlen } from './KostenstelleDetailKennzahlen';
import { KostenstelleDialog } from './KostenstelleDialog';
import { MonatsDiagramm } from './MonatsDiagramm';
import { ZeitraumAuswahl } from './ZeitraumAuswahl';
import { uebersichtAdresse } from './adresse';
import { exportHinweis } from './buchungFormat';
import { useBuchungenExport } from './useBuchungenExport';
import { useDarfKostenstellenVerwalten } from './useDarfKostenstellenVerwalten';
import { useKostenstelleDialog } from './useKostenstelleDialog';
import { KOSTENSTELLE_FEHLT, useKostenstelleKennzahlen } from './useKostenstelleKennzahlen';
import { useDetailAdresse } from './useKostenstellenAdresse';

const EYEBROW = 'Finanzen & Controlling';
const LINK = 'inline-flex items-center gap-1.5 rounded px-1 py-1 text-sm font-medium text-rose-700 hover:bg-rose-50 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500';

function ZurueckLink({ adresse }: { adresse: string }) {
    return (
        <Link to={adresse} className={LINK}>
            <ArrowLeft className="h-4 w-4" aria-hidden="true" />
            Zurück zu Kostenstellen
        </Link>
    );
}

/** Zustand „Diese Kostenstelle gibt es nicht mehr.“ (404 oder Adresse ohne gültige Nummer). */
export function KostenstelleFehlt({ meldung = KOSTENSTELLE_FEHLT }: { meldung?: string }) {
    const { filter, jahrHeute } = useDetailAdresse();
    return (
        <PageLayout ribbonCategory={EYEBROW} title="Kostenstelle">
            <Card className="flex flex-col items-center gap-3 px-4 py-12 text-center">
                <SearchX className="h-8 w-8 text-slate-400" aria-hidden="true" />
                <p className="font-medium text-slate-800">{meldung}</p>
                <ZurueckLink adresse={uebersichtAdresse(filter, jahrHeute)} />
            </Card>
        </PageLayout>
    );
}

function OhneDatumHinweis({ anzahl, onAlleJahre }: { anzahl: number; onAlleJahre: () => void }) {
    return (
        <div className="flex flex-wrap items-center gap-3 rounded-lg border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900">
            <CalendarOff className="h-4 w-4 shrink-0 text-amber-700" aria-hidden="true" />
            <p className="min-w-0 flex-1">
                {anzahl === 1
                    ? '1 Buchung hat kein Datum und fehlt deshalb in der Jahresansicht.'
                    : `${anzahl} Buchungen haben kein Datum und fehlen deshalb in der Jahresansicht.`}
            </p>
            <Button variant="secondary" size="sm" onClick={onAlleJahre}>Alle Jahre anzeigen</Button>
        </div>
    );
}

function LadePlatzhalter() {
    return (
        <div role="status" aria-label="Kostenstelle wird geladen" className="space-y-6 motion-safe:animate-pulse">
            <div className="grid grid-cols-4 gap-4">
                {Array.from({ length: 4 }, (_, i) => <Card key={i} className="h-24 bg-slate-100" />)}
            </div>
            <Card className="h-72 bg-slate-100" />
        </div>
    );
}

/** Detailseite einer Kostenstelle: Kopf, Zeitraum, Kennzahlen, Monatsdiagramm, größte Lieferanten und Buchungen. */
export function KostenstelleDetail({ kostenstelleId }: { kostenstelleId: number }) {
    const toast = useToast();
    const darfVerwalten = useDarfKostenstellenVerwalten();
    const { filter, setze, jahrHeute } = useDetailAdresse();
    const { kennzahlen, fehlt, laedt, veraltet, fehler, neuLaden } = useKostenstelleKennzahlen(kostenstelleId, filter.jahr, filter.monat, toast.error);
    const dialog = useKostenstelleDialog(neuLaden);
    const exportieren = useBuchungenExport(kostenstelleId, filter);
    const [buchungenGesamt, setBuchungenGesamt] = useState(0);

    if (fehlt) return <KostenstelleFehlt meldung={fehlt} />;

    const kopf = kennzahlen?.kostenstelle;
    // Zahlen nur zeigen, wenn sie zum gewählten Jahr gehören können (nicht der Kopf aus „Alle Jahre“).
    const mitZahlen = filter.jahr !== null && kennzahlen !== null && (veraltet || kennzahlen.jahr !== null);
    const zahlenVeraltet = veraltet || kennzahlen?.jahr !== filter.jahr;

    return (
        <PageLayout
            ribbonCategory={EYEBROW}
            title={kopf?.bezeichnung ?? 'Kostenstelle'}
            subtitle={kopf?.beschreibung ?? undefined}
            titelInfo={kopf && (
                <span className="ml-2 flex flex-wrap items-center gap-2">
                    <ArtChip typ={kopf.typ} />
                    {!kopf.aktiv && <span className="rounded border border-slate-300 bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-700">gelöscht</span>}
                </span>
            )}
            actions={kopf && (
                <>
                    {darfVerwalten && kopf.aktiv && (
                        <Button variant="outline" onClick={() => dialog.oeffneBearbeiten(kopf)}>
                            <Edit2 className="h-4 w-4" aria-hidden="true" />
                            Bearbeiten
                        </Button>
                    )}
                    <Button
                        variant="outline"
                        onClick={exportieren.starten}
                        disabled={exportieren.laeuft}
                        aria-busy={exportieren.laeuft}
                        title={exportHinweis(buchungenGesamt)}
                    >
                        {exportieren.laeuft
                            ? <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />
                            : <Download className="h-4 w-4" aria-hidden="true" />}
                        Für Excel herunterladen
                    </Button>
                </>
            )}
        >
            <div className="flex flex-wrap items-end justify-between gap-4">
                <ZurueckLink adresse={uebersichtAdresse(filter, jahrHeute)} />
                <div className="flex items-end gap-4">
                    <ZeitraumAuswahl
                        jahr={filter.jahr}
                        monat={filter.monat}
                        jahrHeute={jahrHeute}
                        onJahr={jahr => setze({ jahr, monat: jahr === null ? null : filter.monat })}
                        onMonat={monat => setze({ monat })}
                        mitAlleJahre
                    />
                </div>
            </div>

            {!kennzahlen && fehler && (
                <Card className="flex justify-center px-4 py-12" role="alert">
                    <VerbindungsHinweis text={fehler} onErneut={neuLaden} />
                </Card>
            )}
            {!kennzahlen && !fehler && laedt && <LadePlatzhalter />}

            {kennzahlen && (
                <>
                    {filter.jahr !== null && !zahlenVeraltet && kennzahlen.anzahlOhneDatum > 0 && (
                        <OhneDatumHinweis anzahl={kennzahlen.anzahlOhneDatum} onAlleJahre={() => setze({ jahr: null, monat: null })} />
                    )}
                    {mitZahlen && filter.jahr !== null && (
                        <>
                            <KostenstelleDetailKennzahlen kennzahlen={kennzahlen} jahr={filter.jahr} monat={filter.monat} laedt={zahlenVeraltet} />
                            {kennzahlen.jahr === filter.jahr && (
                                <div className={cn('grid grid-cols-3 gap-4', veraltet && 'opacity-60')} aria-busy={veraltet}>
                                    <div className="col-span-2 min-w-0">
                                        <MonatsDiagramm jahr={filter.jahr} monate={kennzahlen.monate} gewaehlterMonat={filter.monat} onMonat={monat => setze({ monat })} />
                                    </div>
                                    <GroessteLieferanten
                                        lieferanten={kennzahlen.lieferanten}
                                        summe={kennzahlen.summe ?? 0}
                                        aktiverLieferant={filter.lieferant}
                                        onLieferant={lieferant => setze({ lieferant })}
                                    />
                                </div>
                            )}
                        </>
                    )}
                    <BuchungenBereich kostenstelleId={kostenstelleId} filter={filter} onFilter={setze} onGesamt={setBuchungenGesamt} />
                </>
            )}
            <KostenstelleDialog dialog={dialog} />
        </PageLayout>
    );
}
