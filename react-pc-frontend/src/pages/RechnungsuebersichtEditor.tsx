import { useState } from 'react';
import { ArrowUpRight, Building2, Printer, RefreshCw, Search, type LucideIcon } from 'lucide-react';
import { Card } from '../components/ui/card';
import { Button } from '../components/ui/button';
import { Select } from '../components/ui/select-custom';
import { Input } from '../components/ui/input';
import { PageLayout } from '../components/layout/PageLayout';
import DocumentPreviewModal, { type PreviewDoc } from '../components/DocumentPreviewModal';
import { MONATSNAMEN } from '../lib/datum';
import { cn } from '../lib/utils';
import { AusgangsrechnungenBereich } from '../features/rechnungsuebersicht/AusgangsrechnungenBereich';
import { EingangsrechnungenBereich } from '../features/rechnungsuebersicht/EingangsrechnungenBereich';
import { useAuswahl } from '../features/rechnungsuebersicht/useAuswahl';
import { useGesamtPdf } from '../features/rechnungsuebersicht/useGesamtPdf';
import { useRechnungsuebersichtDaten } from '../features/rechnungsuebersicht/useRechnungsuebersichtDaten';

type Reiter = 'ausgang' | 'eingang';

const aktuellesJahr = new Date().getFullYear();
const JAHRE = Array.from({ length: 10 }, (_, i) => ({ value: String(aktuellesJahr - i), label: String(aktuellesJahr - i) }));
const MONATE = [{ value: '', label: 'Alle Monate' }, ...MONATSNAMEN.map((name, i) => ({ value: String(i + 1), label: name }))];

function ReiterKnopf({ aktiv, onClick, icon: Icon, children }: { aktiv: boolean; onClick: () => void; icon: LucideIcon; children: string }) {
    return (
        <button
            type="button"
            onClick={onClick}
            aria-pressed={aktiv}
            className={cn(
                'flex items-center gap-2 px-4 py-2.5 text-sm font-medium border-b-2 transition-colors',
                aktiv ? 'border-rose-500 text-rose-600' : 'border-transparent text-slate-500 hover:text-slate-900 hover:border-slate-300',
            )}
        >
            <Icon className="w-4 h-4" aria-hidden />
            {children}
        </button>
    );
}

/** Rechnungsübersicht: Kunden- und Lieferantenrechnungen nach Monat, Beträge netto, Gesamt-PDF für die Auswahl. */
export default function RechnungsuebersichtEditor() {
    const [reiter, setReiter] = useState<Reiter>('ausgang');
    const [jahr, setJahr] = useState(String(aktuellesJahr));
    const [monat, setMonat] = useState('');
    const [suche, setSuche] = useState('');
    const [vorschau, setVorschau] = useState<PreviewDoc | null>(null);

    const { ausgang, eingang, laedt, neuLaden } = useRechnungsuebersichtDaten({ jahr, monat, suche });
    const auswahlAusgang = useAuswahl();
    const auswahlEingang = useAuswahl();
    const { exportieren, exportiert } = useGesamtPdf(eingang);

    // Reiter- oder Filterwechsel leert die Auswahl, damit nichts Unsichtbares im Gesamt-PDF landet.
    const [ansicht, setAnsicht] = useState({ reiter, jahr, monat, suche });
    if (ansicht.reiter !== reiter || ansicht.jahr !== jahr || ansicht.monat !== monat || ansicht.suche !== suche) {
        setAnsicht({ reiter, jahr, monat, suche });
        auswahlAusgang.leeren();
        auswahlEingang.leeren();
    }

    const anzahlGewaehlt = reiter === 'ausgang' ? auswahlAusgang.ids.size : auswahlEingang.ids.size;
    const gesamtPdf = () => void exportieren(
        Array.from(auswahlAusgang.ids),
        Array.from(auswahlEingang.ids),
        `Rechnungen_${jahr}${monat ? '_' + monat.padStart(2, '0') : ''}.pdf`,
    );

    return (
        <PageLayout
            ribbonCategory="Buchhaltung"
            title="RECHNUNGSÜBERSICHT"
            subtitle="Alle Eingangs- und Ausgangsrechnungen nach Monat, Beträge netto"
            actions={
                <div className="flex items-center gap-2">
                    {anzahlGewaehlt > 0 && (
                        <Button size="sm" onClick={gesamtPdf} disabled={exportiert}>
                            <Printer className={cn('w-4 h-4 mr-1', exportiert && 'motion-safe:animate-spin')} />
                            {exportiert ? 'Erstelle PDF …' : `Gesamt-PDF (${anzahlGewaehlt})`}
                        </Button>
                    )}
                    <Button variant="outline" size="sm" onClick={() => void neuLaden()} disabled={laedt}>
                        <RefreshCw className={cn('w-4 h-4 mr-1', laedt && 'motion-safe:animate-spin')} />
                        Aktualisieren
                    </Button>
                </div>
            }
        >
            <Card className="p-4 mb-5 border-0 shadow-sm rounded-xl">
                <div className="flex flex-wrap items-center gap-4">
                    <div className="flex items-center gap-2">
                        <span className="text-sm font-medium text-slate-600">Jahr:</span>
                        <Select value={jahr} onChange={setJahr} options={JAHRE} className="w-28" />
                    </div>
                    <div className="flex items-center gap-2">
                        <span className="text-sm font-medium text-slate-600">Monat:</span>
                        <Select value={monat} onChange={setMonat} options={MONATE} className="w-40" />
                    </div>
                    <div className="flex-1 min-w-[200px] flex items-center gap-2 relative">
                        <div className="absolute left-3 top-1/2 -translate-y-1/2 text-slate-400">
                            <Search className="w-4 h-4" aria-hidden />
                        </div>
                        <Input
                            value={suche}
                            onChange={(e) => setSuche(e.target.value)}
                            placeholder="Suchen nach Nr, Betrag, Name..."
                            aria-label="Rechnungen durchsuchen"
                            className="pl-9 w-full"
                        />
                    </div>
                </div>
            </Card>

            <div className="flex gap-1 mb-5 border-b border-slate-200">
                <ReiterKnopf aktiv={reiter === 'ausgang'} onClick={() => setReiter('ausgang')} icon={ArrowUpRight}>Ausgangsrechnungen</ReiterKnopf>
                <ReiterKnopf aktiv={reiter === 'eingang'} onClick={() => setReiter('eingang')} icon={Building2}>Eingangsrechnungen</ReiterKnopf>
            </div>

            {reiter === 'ausgang'
                ? <AusgangsrechnungenBereich rechnungen={ausgang} laedt={laedt} auswahl={auswahlAusgang} onVorschau={setVorschau} />
                : <EingangsrechnungenBereich rechnungen={eingang} laedt={laedt} auswahl={auswahlEingang} onVorschau={setVorschau} />}

            {vorschau && <DocumentPreviewModal doc={vorschau} onClose={() => setVorschau(null)} />}
        </PageLayout>
    );
}
