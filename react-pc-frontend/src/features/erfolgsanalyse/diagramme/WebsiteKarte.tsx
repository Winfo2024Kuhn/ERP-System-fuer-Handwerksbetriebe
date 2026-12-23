import { useMemo, type ReactNode } from 'react';
import { BarChart3, Globe, Mail, MapPin, Monitor, Package, Phone, Send, TrendingUp, Users, type LucideIcon } from 'lucide-react';
import type { WebsiteAnalyticsSnapshotDto } from '../erfolgsanalyseTypen';
import { DiagrammKarte, DiagrammLeer } from './DiagrammKarte';
import { baueGeraeteDaten, baueTrichterDaten } from './diagrammDaten';
import { BALKEN_OPTIONEN, Bar, Doughnut, RING_OPTIONEN } from './diagrammGrundlagen';

const TRICHTER_OPTIONEN = {
    ...BALKEN_OPTIONEN,
    indexAxis: 'y' as const,
    plugins: { legend: { display: false } },
    scales: {
        x: { beginAtZero: true },
    },
};

const GERAETE_OPTIONEN = {
    ...RING_OPTIONEN,
    plugins: { legend: { position: 'bottom' as const } },
    cutout: '60%',
};

const anzahlText = (anzahl: number) => anzahl.toLocaleString('de-DE');

/** Zahlen der Firmen-Website aus dem letzten nächtlichen Snapshot. */
export function WebsiteKarte({ website }: { website: WebsiteAnalyticsSnapshotDto | null }) {
    return (
        <DiagrammKarte
            symbol={Globe}
            titel="Website-Daten"
            rechts={website && (
                <p className="text-xs text-slate-500">
                    Stand {website.snapshotDate.split('-').reverse().join('.')}
                    {' '}({anzahlText(website.totals.visitors)} Besucher gesamt)
                </p>
            )}
        >
            {!website ? (
                <div className="py-12 flex flex-col items-center justify-center text-slate-400 gap-2 border-2 border-dashed border-slate-100 rounded-xl">
                    <Globe className="w-8 h-8 text-slate-300" />
                    <p className="font-medium">Noch kein Website-Snapshot vorhanden</p>
                    <p className="text-xs">Die Webseite liefert ihren ersten Snapshot heute Nacht (~02:00).</p>
                </div>
            ) : (
                <>
                    <div className="grid grid-cols-2 sm:grid-cols-3 lg:grid-cols-6 gap-3 mb-6">
                        <Kachel symbol={Users} titel="Besucher heute" wert={anzahlText(website.visitorsToday)} betont />
                        <Kachel symbol={Users} symbolFarbe="text-slate-600" titel="Besucher gestern" wert={anzahlText(website.visitorsYesterday)} />
                        <Kachel symbol={TrendingUp} titel="Conversion" wert={`${website.conversion}%`} betont />
                        <Kachel symbol={Phone} titel="Klicks Anrufen" wert={anzahlText(website.totals.leadsPhone)} />
                        <Kachel symbol={Mail} titel="Klicks E-Mail" wert={anzahlText(website.totals.leadsMail)} />
                        <Kachel symbol={Send} titel="Anfragen" wert={anzahlText(website.totals.submissions)} />
                    </div>
                    <WebsiteDiagramme website={website} />
                    <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
                        <Rangliste
                            symbol={Package}
                            titel="Top-Seiten"
                            nameKlasse="truncate text-slate-700 font-mono text-xs"
                            zeilen={website.topPages.slice(0, 8).map(p => ({ name: p.path || '/', anzahl: p.count }))}
                        />
                        <Rangliste
                            symbol={Globe}
                            titel="Browser"
                            zeilen={website.browsers.map(b => ({ name: b.browser || 'Unbekannt', anzahl: b.count }))}
                        />
                        <Rangliste
                            symbol={MapPin}
                            titel="Top-Städte"
                            zeilen={website.cities.map(c => ({
                                name: c.city || 'Unbekannt',
                                zusatz: c.country && <span className="text-slate-400 ml-1">({c.country})</span>,
                                anzahl: c.count,
                            }))}
                        />
                    </div>
                </>
            )}
        </DiagrammKarte>
    );
}

interface KachelProps {
    symbol: LucideIcon;
    symbolFarbe?: string;
    titel: string;
    wert: string;
    /** Rosa hinterlegt statt grau. */
    betont?: boolean;
}

function Kachel({ symbol: Symbol, symbolFarbe = 'text-rose-600', titel, wert, betont = false }: KachelProps) {
    return (
        <div className={`p-4 rounded-xl ${betont ? 'bg-rose-50' : 'bg-slate-50'}`}>
            <div className="flex items-center gap-2 mb-1">
                <Symbol className={`w-4 h-4 ${symbolFarbe}`} />
                <p className={`text-xs font-semibold uppercase ${betont ? 'text-rose-600' : 'text-slate-500'}`}>{titel}</p>
            </div>
            <p className={`text-lg font-bold ${betont ? 'text-rose-700' : 'text-slate-900'}`}>{wert}</p>
        </div>
    );
}

function WebsiteDiagramme({ website }: { website: WebsiteAnalyticsSnapshotDto }) {
    const trichter = useMemo(() => baueTrichterDaten(website.funnel), [website]);
    const geraete = useMemo(() => baueGeraeteDaten(website.devices), [website]);
    return (
        <div className="grid grid-cols-1 lg:grid-cols-3 gap-6 mb-6">
            <div className="lg:col-span-2 p-4 rounded-xl bg-slate-50/50">
                <BlockTitel symbol={BarChart3} titel="Anfrage-Trichter (lifetime)" />
                <div className="h-[260px] w-full relative">
                    {trichter
                        ? <Bar key={`web-funnel-${website.snapshotDate}`} data={trichter} options={TRICHTER_OPTIONEN} />
                        : <DiagrammLeer art="schlicht" text="Keine Funnel-Daten" />}
                </div>
            </div>
            <div className="p-4 rounded-xl bg-slate-50/50">
                <BlockTitel symbol={Monitor} titel="Geräte" />
                <div className="h-[260px] w-full relative">
                    {geraete
                        ? <Doughnut key={`web-dev-${website.snapshotDate}`} data={geraete} options={GERAETE_OPTIONEN} />
                        : <DiagrammLeer art="schlicht" text="Keine Daten" />}
                </div>
            </div>
        </div>
    );
}

function BlockTitel({ symbol: Symbol, titel }: { symbol: LucideIcon; titel: string }) {
    return (
        <h3 className="text-sm font-bold text-slate-700 mb-3 flex items-center gap-2">
            <Symbol className="w-4 h-4 text-rose-600" />
            {titel}
        </h3>
    );
}

interface RanglisteProps {
    symbol: LucideIcon;
    titel: string;
    zeilen: { name: string; zusatz?: ReactNode; anzahl: number }[];
    nameKlasse?: string;
}

function Rangliste({ symbol, titel, zeilen, nameKlasse = 'truncate text-slate-700' }: RanglisteProps) {
    return (
        <div className="p-4 rounded-xl bg-slate-50/50">
            <BlockTitel symbol={symbol} titel={titel} />
            {zeilen.length === 0 ? (
                <p className="text-sm text-slate-400">Keine Daten</p>
            ) : (
                <ul className="space-y-2">
                    {zeilen.map((z, idx) => (
                        <li key={`${z.name}-${idx}`} className="flex items-center justify-between gap-2 text-sm">
                            <span className={nameKlasse}>{z.name}{z.zusatz}</span>
                            <span className="font-semibold text-slate-900 shrink-0">{anzahlText(z.anzahl)}</span>
                        </li>
                    ))}
                </ul>
            )}
        </div>
    );
}
