import { useCallback, useMemo, useState } from 'react';
import { Filter, Loader2, RefreshCw } from 'lucide-react';

import { useOptionalAuth } from '../auth/AuthContext';
import { Button } from '../components/ui/button';
import { Card } from '../components/ui/card';
import { JahrRasterAuswahl } from '../components/ui/jahr-auswahl';
import { Select } from '../components/ui/select-custom';
import { PageLayout } from '../components/layout/PageLayout';
import { LieferantenDetailsModal } from '../components/LieferantenDetailsModal';
import { KategorienDiagramm } from '../features/erfolgsanalyse/diagramme/KategorienDiagramm';
import { KonversionDiagramm } from '../features/erfolgsanalyse/diagramme/KonversionDiagramm';
import { KostenstellenDiagramm } from '../features/erfolgsanalyse/diagramme/KostenstellenDiagramm';
import { LieferantenDiagramme } from '../features/erfolgsanalyse/diagramme/LieferantenDiagramme';
import { OrteDiagramm } from '../features/erfolgsanalyse/diagramme/OrteDiagramm';
import { VerlaufDiagramm } from '../features/erfolgsanalyse/diagramme/VerlaufDiagramm';
import { WebsiteKarte } from '../features/erfolgsanalyse/diagramme/WebsiteKarte';
import { ErfolgsUebersicht } from '../features/erfolgsanalyse/ErfolgsUebersicht';
import { FehlendeLohnabrechnungen } from '../features/erfolgsanalyse/FehlendeLohnabrechnungen';
import { TopKundenTabelle } from '../features/erfolgsanalyse/TopKundenTabelle';
import { useErfolgsanalyseDaten } from '../features/erfolgsanalyse/useErfolgsanalyseDaten';
import { MONATSNAMEN } from '../lib/datum';

const MONATE = [
    { value: '', label: 'Alle Monate' },
    ...MONATSNAMEN.map((label, i) => ({ value: String(i + 1), label })),
];

export default function ErfolgsanalyseEditor() {
    const istAdmin = useOptionalAuth()?.isAdmin === true;
    const [jahr, setJahr] = useState(new Date().getFullYear());
    const [monat, setMonat] = useState('');
    const daten = useErfolgsanalyseDaten(jahr, monat);
    const { loading, statistiken, lieferantPerformance, hervorgehobenerRang, neuLaden, stillNachladen } = daten;

    // Vollständige Lieferantenliste inkl. der Plätze hinter den Top 10. Das Fenster liegt außerhalb
    // der Diagramme, damit es offen bleibt, wenn die Zahlen neu geladen werden.
    const [lieferantenDetailsOffen, setLieferantenDetailsOffen] = useState(false);
    // Stabile Referenz, damit der Escape-Listener im Modal nicht bei jedem Render neu hängt.
    const schliesseLieferantenDetails = useCallback(() => setLieferantenDetailsOffen(false), []);

    const zeitraumLabel = useMemo(() => {
        const monatsName = MONATE.find(m => m.value === monat)?.label;
        return monat && monatsName ? `${monatsName} ${jahr}` : `${jahr}`;
    }, [monat, jahr]);

    const handleReset = () => {
        setJahr(new Date().getFullYear());
        setMonat('');
    };

    return (
        <PageLayout
            ribbonCategory="Controlling"
            title="Erfolgsanalyse"
            subtitle={`Geschäftsentwicklung im Überblick für ${jahr}`}
            actions={
                <Button onClick={neuLaden} variant="outline" size="sm" className="border-rose-300 text-rose-700 hover:bg-rose-50" disabled={loading}>
                    {loading ? <Loader2 className="w-4 h-4 animate-spin mr-2" /> : <RefreshCw className="w-4 h-4 mr-2" />}
                    Neu laden
                </Button>
            }
        >
            <Card className="p-4 border-0 shadow-sm rounded-xl">
                <div className="flex flex-wrap items-end gap-4">
                    <div>
                        <label className="block text-sm font-medium text-slate-600 mb-1">Geschäftsjahr</label>
                        <JahrRasterAuswahl value={jahr} onChange={setJahr} />
                    </div>
                    <div className="w-44">
                        <label className="block text-sm font-medium text-slate-600 mb-1">Monat</label>
                        <Select value={monat} onChange={setMonat} options={MONATE} placeholder="Monat wählen" />
                    </div>
                    <div className="flex gap-2">
                        <Button onClick={neuLaden} size="sm" className="bg-rose-600 text-white border border-rose-600 hover:bg-rose-700">
                            <Filter className="w-4 h-4 mr-1" />
                            Filtern
                        </Button>
                        <Button onClick={handleReset} variant="outline" size="sm">
                            Reset
                        </Button>
                    </div>
                </div>
            </Card>

            <ErfolgsUebersicht
                monate={statistiken?.monatsUmsaetze ?? null}
                jahr={jahr}
                monat={monat ? Number(monat) : null}
                laedt={loading}
                offene={statistiken?.offeneKundenrechnungen}
                bwaAbgleich={statistiken?.bwaAbgleich}
                onNeuLaden={stillNachladen}
            />

            {!loading && statistiken && (
                <FehlendeLohnabrechnungen
                    key={daten.zeitraumSchluessel}
                    eintraege={statistiken.fehlendeLohnabrechnungen}
                    keineImJahr={statistiken.keineLohnabrechnungenImJahr}
                    jahr={jahr}
                    darfAendern={istAdmin}
                    onGeaendert={stillNachladen}
                />
            )}

            {loading && (
                <div className="flex items-center justify-center py-12">
                    <Loader2 className="w-8 h-8 animate-spin text-rose-600" />
                </div>
            )}

            {!loading && (
                <div className="flex flex-col gap-6">
                    <TopKundenTabelle kunden={statistiken?.topKunden ?? []} zeitraum={zeitraumLabel} />
                    <div className="grid grid-cols-1 xl:grid-cols-3 gap-6">
                        <VerlaufDiagramm monatsUmsaetze={statistiken?.monatsUmsaetze} jahr={jahr} monat={monat} />
                        <OrteDiagramm orte={statistiken?.ortHeatmap} jahr={jahr} monat={monat} />
                    </div>
                    <LieferantenDiagramme
                        jahre={daten.lieferantenkostenJahre}
                        lieferanten={lieferantPerformance}
                        hervorgehobenerRang={hervorgehobenerRang}
                        jahr={jahr}
                        onDetails={() => setLieferantenDetailsOffen(true)}
                    />
                    <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
                        <KonversionDiagramm konversion={statistiken?.konversion} jahr={jahr} />
                        <KategorienDiagramm kategorien={statistiken?.kategorien} jahr={jahr} />
                    </div>
                    <KostenstellenDiagramm kostenstellen={daten.kostenstellenVergleich} jahr={jahr} monat={monat} />
                    <WebsiteKarte website={daten.websiteAnalytics} />
                </div>
            )}

            <LieferantenDetailsModal
                isOpen={lieferantenDetailsOffen}
                onClose={schliesseLieferantenDetails}
                lieferanten={lieferantPerformance}
                zeitraum={zeitraumLabel}
                hervorgehobenerRang={hervorgehobenerRang}
                onHervorheben={daten.setHervorgehobenerRang}
            />
        </PageLayout>
    );
}
