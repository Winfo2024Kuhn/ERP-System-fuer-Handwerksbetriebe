import { useEffect, useId, useState, type ReactNode } from 'react';
import { Briefcase, Package, RefreshCw, Save, X } from 'lucide-react';
import { Button } from './ui/button';
import { ProjektSearchModal } from './ProjektSearchModal';
import { KostenstelleSelectModal } from './KostenstelleSelectModal';
import { VorschlagsChip } from './kasse/VorschlagsChip';
import { AnteilListe } from './zuordnung/AnteilListe';
import { BelegDaten } from './zuordnung/BelegDaten';
import { BelegVorschau } from './zuordnung/BelegVorschau';
import { belegWoerter } from './zuordnung/belegWoerter';
import { ModusAuswahl } from './zuordnung/ModusAuswahl';
import { NeuAufteilenHinweis } from './zuordnung/NeuAufteilenHinweis';
import { PositionsBereich } from './zuordnung/PositionsBereich';
import { useZuordnung } from './zuordnung/useZuordnung';

export interface ZuordnungModalProps {
    geschaeftsdokumentId?: number | null;
    belegId?: number | null;
    /** RECHNUNG oder GUTSCHRIFT, falls schon bekannt. Sonst zeigt es sich nach dem Laden. */
    dokumentTyp?: string | null;
    dokumentNummer?: string | null;
    lieferantName?: string | null;
    pdfUrl?: string | null;
    previewMimeType?: string | null;
    /** Optional: Leiste unter dem Kopf, z. B. die Rechnungen einer Bestellung zum Wechseln. */
    belegLeiste?: ReactNode;
    onClose: () => void;
    /**
     * Nach erfolgreichem Speichern. Gibt der Aufrufer `'offen-lassen'` zurück,
     * bleibt der Dialog offen (z. B. weil er zur nächsten Rechnung springt).
     */
    onSuccess: () => void | 'offen-lassen' | Promise<void>;
}

/** Rechnung, Gutschrift oder Kassenbeleg auf Projekte und Kostenstellen aufteilen, links der Beleg. */
export function ZuordnungModal({ geschaeftsdokumentId, belegId, dokumentTyp, dokumentNummer, lieferantName, pdfUrl, previewMimeType, belegLeiste, onClose, onSuccess }: ZuordnungModalProps) {
    const titelId = useId();
    const istBeleg = belegId != null;
    const [auswahl, setAuswahl] = useState<'projekt' | 'kostenstelle' | null>(null);
    const zuordnung = useZuordnung({
        id: istBeleg ? belegId : geschaeftsdokumentId,
        istBeleg,
        onGespeichert: () => { if (onSuccess() !== 'offen-lassen') onClose(); },
    });
    const { daten, nachPositionen, gesperrtGrund, zielHinzufuegen, speichert } = zuordnung;
    const woerter = belegWoerter(istBeleg, daten?.dokumentTyp ?? dokumentTyp);
    const nummer = daten?.dokumentNummer || dokumentNummer || '–';
    const vorschlag = daten?.vorschlagKostenstelle;

    useEffect(() => {
        const beiEscape = (e: KeyboardEvent) => {
            if (e.key !== 'Escape' || speichert) return;
            // Offene Auswahlfenster zuerst schließen, nicht gleich den ganzen Dialog.
            if (auswahl) setAuswahl(null);
            else onClose();
        };
        window.addEventListener('keydown', beiEscape);
        return () => window.removeEventListener('keydown', beiEscape);
    }, [onClose, auswahl, speichert]);

    const waehleKostenstelle = (k: { id: number; bezeichnung: string }) => {
        zielHinzufuegen({ kostenstelleId: k.id, kostenstelleName: k.bezeichnung });
        setAuswahl(null);
    };
    const auswahlKnopf = 'flex-1 justify-start gap-2 text-slate-600 hover:border-rose-300 hover:text-rose-700';

    return (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 backdrop-blur-sm">
            <div role="dialog" aria-modal="true" aria-labelledby={titelId} className="relative mx-10 flex h-full max-h-[90vh] w-full flex-col overflow-hidden rounded-xl bg-white shadow-2xl" onClick={e => e.stopPropagation()}>
                <div className="flex items-center justify-between border-b border-slate-200 bg-rose-50 px-6 py-4">
                    <div className="min-w-0">
                        <h3 id={titelId} className="truncate text-lg font-semibold text-slate-900" title={`${woerter.name} ${nummer}`}>{woerter.name} {nummer}</h3>
                        <p className="truncate text-sm text-slate-500">{daten?.lieferantName || lieferantName || 'Kein Lieferant angegeben'}</p>
                    </div>
                    <button type="button" onClick={onClose} disabled={speichert} aria-label="Schließen" className="rounded-lg p-2 transition-colors hover:bg-rose-100 disabled:opacity-50">
                        <X className="h-5 w-5 text-slate-500" aria-hidden="true" />
                    </button>
                </div>

                {belegLeiste && <fieldset disabled={speichert} className="min-w-0 shrink-0">{belegLeiste}</fieldset>}

                <div className="flex flex-1 overflow-hidden">
                    <div className={`${nachPositionen ? 'w-1/3' : 'w-1/2'} flex flex-col border-r border-slate-200 bg-slate-100`}>
                        <BelegVorschau url={pdfUrl} mimeType={previewMimeType} name={nummer} />
                    </div>
                    <div className={`${nachPositionen ? 'w-2/3' : 'w-1/2'} overflow-auto p-6`}>
                        {zuordnung.laedt ? (
                            <div role="status" aria-label="Zuordnung wird geladen" className="flex items-center justify-center py-12">
                                <RefreshCw className="h-8 w-8 text-slate-400 motion-safe:animate-spin" aria-hidden="true" />
                            </div>
                        ) : (
                            // `inert` hält auch das Ziehen von Positionen an, das `disabled` nicht kennt
                            <fieldset disabled={speichert} inert={speichert} className={`min-w-0 ${nachPositionen ? 'space-y-4' : 'space-y-6'}`}>
                                {zuordnung.neuAufteilenHinweis && <NeuAufteilenHinweis text={zuordnung.neuAufteilenHinweis} />}
                                <BelegDaten daten={daten} woerter={woerter} einzeilig={nachPositionen} />
                                <ModusAuswahl modus={zuordnung.modus} onWechsel={zuordnung.wechsleModus} belegName={woerter.name} mitPositionen={!istBeleg && zuordnung.positionen.verfuegbar} />
                                <div className="flex gap-2">
                                    <Button variant="outline" onClick={() => setAuswahl('projekt')} className={auswahlKnopf}>
                                        <Briefcase className="h-4 w-4" aria-hidden="true" />
                                        Projekt hinzufügen...
                                    </Button>
                                    <Button variant="outline" onClick={() => setAuswahl('kostenstelle')} className={auswahlKnopf}>
                                        <Package className="h-4 w-4" aria-hidden="true" />
                                        Kostenstelle...
                                    </Button>
                                </div>
                                {vorschlag && (
                                    <VorschlagsChip
                                        vorschlag={vorschlag}
                                        aktuelleId={zuordnung.anteile.some(a => a.kostenstelleId === vorschlag.id) ? vorschlag.id : null}
                                        onUebernehmen={() => waehleKostenstelle(vorschlag)}
                                        was="Kostenstelle"
                                    />
                                )}
                                {nachPositionen
                                    ? <PositionsBereich zuordnung={zuordnung} onProjektHinzufuegen={() => setAuswahl('projekt')} />
                                    : <AnteilListe zuordnung={zuordnung} />}
                            </fieldset>
                        )}
                    </div>
                </div>

                <div className="flex items-center justify-end gap-3 border-t border-slate-200 bg-slate-50 px-6 py-4">
                    {nachPositionen && gesperrtGrund && <p className="mr-auto text-sm text-amber-700">{gesperrtGrund}</p>}
                    <Button variant="outline" onClick={onClose} disabled={speichert}>Abbrechen</Button>
                    <span title={gesperrtGrund ?? undefined}>
                        <Button onClick={zuordnung.speichern} disabled={speichert || gesperrtGrund != null} className="bg-rose-600 text-white hover:bg-rose-700">
                            {speichert ? <RefreshCw className="mr-2 h-4 w-4 motion-safe:animate-spin" aria-hidden="true" /> : <Save className="mr-2 h-4 w-4" aria-hidden="true" />}
                            Speichern
                        </Button>
                    </span>
                </div>
            </div>

            {/* Alle Projekte, auch beendete: Rechnungen vom Lieferanten kommen oft nach Abschluss */}
            <ProjektSearchModal
                isOpen={auswahl === 'projekt'}
                onSelect={p => {
                    zielHinzufuegen({ projektId: p.id, projektName: p.bauvorhaben, projektAuftragsnummer: p.auftragsnummer, projektKunde: p.kunde });
                    setAuswahl(null);
                }}
                onClose={() => setAuswahl(null)}
            />
            {auswahl === 'kostenstelle' && <KostenstelleSelectModal onSelect={waehleKostenstelle} onClose={() => setAuswahl(null)} />}
        </div>
    );
}
