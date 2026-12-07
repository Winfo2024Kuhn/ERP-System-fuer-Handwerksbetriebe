import { useState } from 'react';
import { BarChart3, Coins, FileDown, FileQuestion, FileText, Loader2, Receipt, RefreshCw, Upload } from 'lucide-react';
import { PageLayout } from '../components/layout/PageLayout';
import { Button } from '../components/ui/button';
import { Reiter, ReiterPanel, type ReiterEintrag } from '../components/ui/reiter';
import { SuchFeld } from '../components/ui/such-feld';
import { SteuerberaterBelegExportModal } from '../components/SteuerberaterBelegExportModal';
import { SteuerberaterPaketDialog, type SteuerberaterPaketAnhang } from '../components/kasse/SteuerberaterPaketDialog';
import { KassenbuchTab } from '../components/kasse/KassenbuchTab';
import { BelegDetailModal } from '../components/kasse/BelegDetailModal';
import { AuswertungAnsicht } from '../features/belege/AuswertungAnsicht';
import { BelegListe } from '../features/belege/BelegListe';
import { BELEG_SUCHE_MAX } from '../features/belege/belegeApi';
import { MonatsExportDialog } from '../features/belege/MonatsExportDialog';
import { useAuswertung } from '../features/belege/useAuswertung';
import { useBelegHochladen } from '../features/belege/useBelegHochladen';
import { useBelegListe } from '../features/belege/useBelegListe';
import { useBelegOeffnen } from '../features/belege/useBelegOeffnen';
import { useBuchhaltungStammdaten } from '../features/belege/useBuchhaltungStammdaten';
import { useKassenbuch } from '../features/belege/useKassenbuch';

// Kein eigener 'privat'-Tab mehr: Privatentnahme und Privateinlage sind
// Bargeld-Bewegungen und gehoeren damit ins Kassenbuch. Dort stehen die
// Buchungs-Knoepfe (KasseShortcuts) und die Buchungen selbst im T-Konto —
// ein zweiter Ort dafuer war nur eine weitere Stelle zum Suchen.
type Tab = 'eingang' | 'alle' | 'kasse' | 'auswertung';

const REITER_ID = 'belege-kasse';

/**
 * Seite „Belege & Kasse“: setzt Reiter, Belegliste, Kassenbuch, Auswertung und Dialoge
 * zusammen. Laden und Logik stecken in den Hooks unter `features/belege/`.
 */
export default function BelegeKasseEditor() {
    const [activeTab, setActiveTab] = useState<Tab>('eingang');
    const [suche, setSuche] = useState('');
    const { offen: editing, oeffne: oeffneBeleg, zeige: zeigeBeleg, schliesse: schliesseBeleg } = useBelegOeffnen();
    // Reiter und Suche gehen an den Server; Kassenbuch und Auswertung brauchen keine Belegliste.
    const listenAnsicht = activeTab === 'eingang' || activeTab === 'alle' ? activeTab : null;
    const belegListe = useBelegListe(listenAnsicht, suche, editing !== null);
    const { aktualisieren: belegeAktualisieren } = belegListe;
    const { sachkonten, zahlungsarten } = useBuchhaltungStammdaten();
    const kasse = useKassenbuch(activeTab === 'kasse');
    const auswertung = useAuswertung(activeTab === 'auswertung');
    const { dateiFeld, laedtHoch, waehleDatei, beiDatei } = useBelegHochladen(belegeAktualisieren);
    const [kasseSearch, setKasseSearch] = useState('');
    const [monatsExportOpen, setMonatsExportOpen] = useState(false);
    const [steuerberaterEmailOpen, setSteuerberaterEmailOpen] = useState(false);
    const [steuerberaterPaketOpen, setSteuerberaterPaketOpen] = useState(false);
    const [steuerberaterPaketAnhang, setSteuerberaterPaketAnhang] = useState<SteuerberaterPaketAnhang | null>(null);

    const reiter: ReiterEintrag<Tab>[] = [
        { id: 'eingang', label: 'Eingang (Validierung)', icon: <FileQuestion className="w-4 h-4" aria-hidden="true" />,
            anzahl: belegListe.eingangAnzahl > 0 ? belegListe.eingangAnzahl : undefined },
        { id: 'alle', label: 'Alle Belege', icon: <Receipt className="w-4 h-4" aria-hidden="true" /> },
        { id: 'kasse', label: 'Kassenbuch', icon: <Coins className="w-4 h-4" aria-hidden="true" /> },
        { id: 'auswertung', label: 'Auswertung', icon: <BarChart3 className="w-4 h-4" aria-hidden="true" /> },
    ];

    return (
        <PageLayout
            ribbonCategory="Buchhaltung"
            title="Belege & Kasse"
            subtitle="Mobile-Scans validieren, Kassenbuch und Privatentnahmen führen"
            actions={
                <div className="flex items-center gap-2">
                    <Button variant="outline" onClick={belegeAktualisieren} disabled={belegListe.laedt}>
                        <RefreshCw className={belegListe.laedt ? 'w-4 h-4 mr-2 motion-safe:animate-spin' : 'w-4 h-4 mr-2'} aria-hidden="true" />
                        Aktualisieren
                    </Button>
                    {activeTab === 'kasse' && (
                        <Button variant="outline" onClick={() => setMonatsExportOpen(true)}
                                title="Monatsexport für den Steuerberater als PDF">
                            <FileDown className="w-4 h-4 mr-2" aria-hidden="true" />
                            Monats-Export (PDF)
                        </Button>
                    )}
                    <Button variant="outline" onClick={() => setSteuerberaterPaketOpen(true)}
                            title="Kassenunterlagen für den Steuerberater zusammenstellen">
                        <FileText className="w-4 h-4 mr-2" aria-hidden="true" />
                        Für den Steuerberater
                    </Button>
                    <input
                        ref={dateiFeld}
                        type="file"
                        accept="image/*,application/pdf"
                        onChange={beiDatei}
                        className="hidden"
                    />
                    <Button onClick={waehleDatei} disabled={laedtHoch}>
                        {laedtHoch ? <Loader2 className="w-4 h-4 mr-2 motion-safe:animate-spin" aria-hidden="true" /> : <Upload className="w-4 h-4 mr-2" aria-hidden="true" />}
                        Beleg hochladen
                    </Button>
                </div>
            }
        >
            <Reiter reiter={reiter} aktiv={activeTab} onWechsel={setActiveTab} ariaLabel="Bereiche von Belege & Kasse" idPrefix={REITER_ID} />

            <ReiterPanel idPrefix={REITER_ID} id={activeTab} className="space-y-4">
            {listenAnsicht !== null && (
                <SuchFeld
                    wert={suche}
                    onSuche={setSuche}
                    beschriftung="Belege durchsuchen"
                    platzhalter="Suche: Nummer, Beschreibung, Lieferant, Dateiname …"
                    maxLaenge={BELEG_SUCHE_MAX}
                    className="max-w-md"
                />
            )}

            {activeTab === 'kasse' ? (
                <KassenbuchTab
                    sachkonten={sachkonten}
                    kassenbuch={kasse.kassenbuch}
                    kassenLoading={kasse.laedt}
                    kasseVon={kasse.von}
                    kasseBis={kasse.bis}
                    onVonChange={kasse.setVon}
                    onBisChange={kasse.setBis}
                    kasseSearch={kasseSearch}
                    onSearchChange={setKasseSearch}
                    onSelectBeleg={oeffneBeleg}
                    onGeaendert={() => { belegeAktualisieren(); kasse.neuLaden(); }}
                />
            ) : activeTab === 'auswertung' ? (
                <AuswertungAnsicht
                    auswertung={auswertung.auswertung}
                    loading={auswertung.laedt}
                    von={auswertung.von}
                    bis={auswertung.bis}
                    onVonChange={auswertung.setVon}
                    onBisChange={auswertung.setBis}
                    onReload={auswertung.neuLaden}
                />
            ) : listenAnsicht !== null && (
                <BelegListe
                    ansicht={listenAnsicht}
                    suche={suche}
                    eintraege={belegListe.eintraege}
                    gesamt={belegListe.gesamt}
                    laedt={belegListe.laedt}
                    laedtMehr={belegListe.laedtMehr}
                    fehler={belegListe.fehler}
                    keinRecht={belegListe.keinRecht}
                    onMehrLaden={belegListe.mehrLaden}
                    onNeuLaden={belegeAktualisieren}
                    onOeffne={zeigeBeleg}
                />
            )}
            </ReiterPanel>

            {editing && (
                <BelegDetailModal
                    beleg={editing}
                    sachkonten={sachkonten}
                    zahlungsarten={zahlungsarten}
                    onClose={schliesseBeleg}
                    onSaved={() => { schliesseBeleg(); belegeAktualisieren(); }}
                    onDeleted={() => { schliesseBeleg(); belegeAktualisieren(); }}
                />
            )}

            {monatsExportOpen && (
                <MonatsExportDialog offen onClose={() => setMonatsExportOpen(false)} />
            )}

            <SteuerberaterBelegExportModal
                isOpen={steuerberaterEmailOpen}
                onClose={() => { setSteuerberaterEmailOpen(false); setSteuerberaterPaketAnhang(null); }}
                anhang={steuerberaterPaketAnhang}
            />
            <SteuerberaterPaketDialog
                offen={steuerberaterPaketOpen}
                onClose={() => setSteuerberaterPaketOpen(false)}
                onEmailPaket={anhang => { setSteuerberaterPaketAnhang(anhang); setSteuerberaterEmailOpen(true); }}
            />
        </PageLayout>
    );
}
