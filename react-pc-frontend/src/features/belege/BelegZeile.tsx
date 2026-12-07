import { AlertCircle, ArrowRightLeft, BookOpen, CheckCircle2, FileText, Receipt, Truck } from 'lucide-react';
import { KATEGORIE_FARBE, KATEGORIE_LABELS, KI_LABEL, formatDate } from '../../components/kasse/belegFormat';
import { formatBetrag } from '../../lib/dezimalZahl';
import type { Beleg } from '../../types';

/** Eine Zeile der Belegliste: ganze Zeile ist ein Knopf, der den Prüfdialog öffnet. */
export function BelegZeile({ beleg, onClick }: { beleg: Beleg; onClick: () => void }) {
    const ki = KI_LABEL[beleg.kiAnalyseStatus];
    // Issue #58: Bei TEILWEISE-Belegen ist die relevante Buchhaltungs-Summe
    // der Firma-Anteil — nicht der Gesamt-Brutto. Sonst sieht der Buchhalter
    // bei einem Mischbeleg ueber 178,50 € am Listenrand 178,50 €, obwohl
    // davon nur 30 € fuer die Firma gebucht werden.
    const teilweise = beleg.aufteilungsModus === 'TEILWEISE' && beleg.betragFirmaBrutto != null;
    const anzeigeBrutto = teilweise ? beleg.betragFirmaBrutto : beleg.betragBrutto;
    return (
        <button
            type="button"
            onClick={onClick}
            className="w-full text-left bg-white border border-slate-200 rounded-xl p-4 hover:border-rose-200 hover:shadow-sm transition-[border-color,box-shadow] flex items-center gap-4"
        >
            <div className="w-12 h-12 rounded-lg bg-rose-50 flex items-center justify-center flex-shrink-0">
                <Receipt className="w-6 h-6 text-rose-600" aria-hidden="true" />
            </div>
            <div className="flex-1 min-w-0">
                <div className="flex items-center gap-2 mb-1 flex-wrap">
                    <span className="font-semibold text-slate-900 truncate">
                        {beleg.belegNummer || beleg.lieferantName || beleg.kiVorgeschlagenerLieferant || beleg.originalDateiname || `Beleg #${beleg.id}`}
                    </span>
                    <span className={`text-xs px-2 py-0.5 rounded-full ${KATEGORIE_FARBE[beleg.belegKategorie]}`}>
                        {KATEGORIE_LABELS[beleg.belegKategorie]}
                    </span>
                    {teilweise && (
                        <span className="text-xs px-2 py-0.5 rounded-full bg-rose-50 text-rose-700 border border-rose-200 inline-flex items-center gap-1"
                              title="Mischbeleg – nur ein Teil ist betrieblich">
                            Mischbeleg
                        </span>
                    )}
                    {beleg.status === 'NEU' && (
                        <span className="text-xs px-2 py-0.5 rounded-full bg-amber-100 text-amber-700 inline-flex items-center gap-1">
                            <AlertCircle className="w-3 h-3" aria-hidden="true" /> Zu prüfen
                        </span>
                    )}
                    {beleg.status === 'VALIDIERT' && (
                        <span className="text-xs px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-700 inline-flex items-center gap-1">
                            <CheckCircle2 className="w-3 h-3" aria-hidden="true" /> Validiert
                        </span>
                    )}
                    {beleg.istUmbuchung && (
                        <span className="text-xs px-2 py-0.5 rounded-full bg-slate-200 text-slate-700 inline-flex items-center gap-1">
                            <ArrowRightLeft className="w-3 h-3" aria-hidden="true" /> Umbuchung
                        </span>
                    )}
                    {beleg.eingangsrechnungId != null && (
                        <span className="text-xs px-2 py-0.5 rounded-full bg-rose-100 text-rose-700 inline-flex items-center gap-1"
                              title="Auch unter Eingangsrechnungen sichtbar">
                            <FileText className="w-3 h-3" aria-hidden="true" /> Eingangsrechnung
                        </span>
                    )}
                    {!beleg.istUmbuchung && (
                        <span className={`text-xs px-2 py-0.5 rounded-full ${ki.cls}`}>{ki.label}</span>
                    )}
                </div>
                <div className="text-sm text-slate-500 flex items-center gap-4 flex-wrap">
                    <span>{formatDate(beleg.belegDatum)}</span>
                    {beleg.lieferantName && <span className="inline-flex items-center gap-1"><Truck className="w-3 h-3" aria-hidden="true" />{beleg.lieferantName}</span>}
                    {beleg.sachkontoBezeichnung && (
                        <span className="inline-flex items-center gap-1 text-slate-600">
                            <BookOpen className="w-3 h-3" aria-hidden="true" />
                            {beleg.sachkontoNummer ? `${beleg.sachkontoNummer} ` : ''}{beleg.sachkontoBezeichnung}
                        </span>
                    )}
                    {beleg.uploadedByName && <span>Hochgeladen von {beleg.uploadedByName}</span>}
                </div>
            </div>
            <div className="text-right flex-shrink-0">
                <div className="font-semibold text-slate-900 tabular-nums">{formatBetrag(anzeigeBrutto)} €</div>
                {teilweise ? (
                    <div className="text-xs text-rose-700">
                        davon Firma · Gesamt {formatBetrag(beleg.betragBrutto)} €
                    </div>
                ) : beleg.mwstSatz != null && (
                    <div className="text-xs text-slate-500">MwSt {beleg.mwstSatz}%</div>
                )}
            </div>
        </button>
    );
}
