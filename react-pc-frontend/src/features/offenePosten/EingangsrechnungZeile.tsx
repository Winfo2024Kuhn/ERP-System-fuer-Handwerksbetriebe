import { AlertTriangle, FileText, RefreshCw, ShieldCheck } from 'lucide-react';
import { cn } from '../../lib/utils';
import { zahlungsartLabel } from '../../lib/zahlungsart';
import { ERechnungHinweis } from '../lieferanten/dokumente/ERechnungHinweis';
import { BittePruefenSchild, PruefGruende } from './BittePruefen';
import { BankWegHinweis } from './BankWegHinweis';
import { ZeilenSchild } from './ZeilenSchild';
import { GezahltAnzeige } from './bezahlt/GezahltAnzeige';
import { ZurueckgestelltGrund, ZurueckgestelltSchild } from './zurueckgestellt/Zurueckgestellt';
import { AuswahlHaken } from './sammelueberweisung/AuswahlHaken';
import { fehlendeAngabenVon, formatDate, formatEuro, zeilenHintergrund, zurueckstellungVon, type Eingangsrechnung } from './eingangsrechnung';

export interface EingangsrechnungZeileProps {
    item: Eingangsrechnung;
    /** Gutschrift, eingerückt unter ihrer Rechnung. */
    isChild?: boolean;
    /** Haken dieser Zeile werden gerade gespeichert. */
    inArbeit: boolean;
    canApprove: boolean;
    /** Bearbeiten-Dialog dieser Zeile wird gerade geladen. */
    oeffnet: boolean;
    onLieferant: (lieferantId: number) => void;
    onOeffnen: (item: Eingangsrechnung) => void;
    onBezahlt: (id: number, aktuell: boolean) => void;
    onGenehmigt: (id: number, aktuell: boolean) => void;
    /** Gezahlten Betrag einer bezahlten Rechnung ändern bzw. bestätigen. */
    onGezahltAendern: (item: Eingangsrechnung) => void;
    /** Ankreuzen für die Sammelüberweisung. */
    auswahl: { gewaehlt: boolean; onUmschalten: () => void };
}

/** Eine Zeile im Reiter „Eingangsrechnungen“ der offenen Posten. */
export function EingangsrechnungZeile({
    item, isChild = false, inArbeit, canApprove, oeffnet, onLieferant, onOeffnen, onBezahlt, onGenehmigt, onGezahltAendern, auswahl,
}: EingangsrechnungZeileProps) {
    const gruende = fehlendeAngabenVon(item);
    return (
        <tr
            aria-busy={inArbeit || undefined}
            data-zu-pruefen={gruende.length > 0 || undefined}
            className={cn('align-top transition-colors', zeilenHintergrund(item, isChild))}
        >
            <td className="w-10 py-3 pl-3 pr-0 align-top">
                <AuswahlHaken
                    nummer={item.dokumentNummer || `Rechnung ${item.id}`}
                    sperrgrund={item.ueberweisungSperrgrund === undefined ? 'Kann gerade nicht überwiesen werden.' : item.ueberweisungSperrgrund}
                    gewaehlt={auswahl.gewaehlt}
                    onUmschalten={auswahl.onUmschalten}
                />
            </td>
            {/* Lieferant */}
            <td className="px-4 py-3 text-sm">
                {!isChild ? (
                    item.lieferantId ? (
                        <button
                            onClick={() => onLieferant(item.lieferantId)}
                            className="text-left font-medium text-rose-600 hover:text-rose-800 hover:underline transition-colors"
                        >
                            {item.lieferantName || '–'}
                        </button>
                    ) : (
                        <span className="font-medium text-slate-900">{item.lieferantName || '–'}</span>
                    )
                ) : (
                    <div className="flex items-center gap-2 text-slate-500 pl-4">
                        <span className="text-xl leading-none">↳</span>
                        <span className="text-rose-600 font-medium">Gutschrift</span>
                    </div>
                )}
            </td>
            {/* Rechnungsnummer */}
            <td className="px-4 py-3 text-sm text-slate-900">
                <div className="flex flex-wrap items-center gap-2">
                    <span>{item.dokumentNummer || '–'}</span>
                    {item.bereitsGezahlt && (
                        <ZeilenSchild ton="grau" title="Beim Eingang als bezahlt markiert">
                            {zahlungsartLabel(item.zahlungsart) ?? 'Automatisch bezahlt'}
                        </ZeilenSchild>
                    )}
                    {item.ueberfaellig && !item.bezahlt && (
                        <ZeilenSchild ton="rot" icon={AlertTriangle}>Überfällig</ZeilenSchild>
                    )}
                    {zurueckstellungVon(item) && <ZurueckgestelltSchild />}
                    {gruende.length > 0 && <BittePruefenSchild />}
                </div>
                <ZurueckgestelltGrund item={item} />
                <PruefGruende gruende={gruende} />
                <BankWegHinweis item={item} />
                <ERechnungHinweis
                    originalXmlUrl={item.originalXmlUrl}
                    lesefassung={item.lesefassung}
                    dateiname={item.dateiname}
                    belegName={`Rechnung ${item.dokumentNummer || item.id}`}
                    className="mt-1"
                />
            </td>
            {/* Datum */}
            <td className="px-4 py-3 text-sm text-slate-600 whitespace-nowrap">
                {formatDate(item.dokumentDatum)}
            </td>
            {/* Fällig */}
            <td className="px-4 py-3 text-sm whitespace-nowrap">
                <span className={item.ueberfaellig && !item.bezahlt ? 'text-red-600 font-semibold' : 'text-slate-600'}>
                    {formatDate(item.zahlungsziel)}
                </span>
            </td>
            {/* Skonto */}
            <td className="px-4 py-3 text-center text-sm whitespace-nowrap">
                <SkontoZelle item={item} />
            </td>
            {/* Netto */}
            <td className="px-4 py-3 text-right text-sm text-slate-600 whitespace-nowrap">
                {item.betragNetto != null ? `${formatEuro(item.betragNetto)} €` : '–'}
            </td>
            {/* Brutto */}
            <td className="px-4 py-3 text-right text-sm font-semibold text-slate-900 whitespace-nowrap">
                {item.betragBrutto != null ? `${formatEuro(item.betragBrutto)} €` : '–'}
                <div>
                    <GezahltAnzeige item={item} gesperrt={inArbeit} onAendern={() => onGezahltAendern(item)} />
                </div>
            </td>

            {/* Dokument öffnen */}
            <td className="px-4 py-3 text-center">
                {item.pdfUrl ? (
                    <button
                        onClick={() => onOeffnen(item)}
                        disabled={oeffnet}
                        className="inline-flex h-9 w-9 items-center justify-center rounded-full border border-slate-200 bg-white text-slate-600 transition-colors hover:border-rose-200 hover:text-rose-600 disabled:opacity-60"
                        title={item.genehmigt ? 'Rechnung öffnen' : 'Rechnung bearbeiten'}
                        aria-label={`Rechnung ${item.dokumentNummer || item.id} ${item.genehmigt ? 'öffnen' : 'bearbeiten'}`}
                    >
                        {oeffnet ? (
                            <RefreshCw className="w-5 h-5 animate-spin" />
                        ) : (
                            <FileText className="w-5 h-5" />
                        )}
                    </button>
                ) : (
                    <span className="inline-flex h-9 w-9 items-center justify-center rounded-full border border-dashed border-slate-200 text-slate-300">
                        <FileText className="w-5 h-5" />
                    </span>
                )}
            </td>

            {/* Genehmigt */}
            <td className="px-4 py-3 text-center">
                <div className="flex justify-center">
                    <label
                        className={cn(
                            'inline-flex items-center justify-center p-1.5 rounded-full transition-colors focus-within:ring-2 focus-within:ring-rose-500',
                            !canApprove ? 'cursor-not-allowed opacity-70'
                                : inArbeit ? 'cursor-wait opacity-60'
                                    : 'cursor-pointer hover:bg-slate-100'
                        )}
                        title={!canApprove ? 'Nur mit dem Abteilungsrecht „Rechnungen genehmigen“'
                            : inArbeit ? 'Wird gespeichert …' : 'Status ändern'}
                    >
                        <input
                            type="checkbox"
                            className="sr-only"
                            aria-label={item.genehmigt ? 'Genehmigung zurücknehmen' : 'Rechnung genehmigen'}
                            checked={item.genehmigt}
                            onChange={() => onGenehmigt(item.id, item.genehmigt)}
                            disabled={!canApprove || inArbeit}
                        />
                        <ShieldCheck className={cn('w-5 h-5', item.genehmigt ? 'text-emerald-600' : 'text-slate-300')} />
                    </label>
                </div>
            </td>

            {/* Bezahlt */}
            <td className="px-4 py-3 text-center">
                <label
                    title={inArbeit ? 'Wird gespeichert …' : undefined}
                    className={cn(
                        'inline-flex items-center gap-2 text-sm font-medium',
                        inArbeit ? 'cursor-wait opacity-60' : 'cursor-pointer'
                    )}
                >
                    <input
                        type="checkbox"
                        checked={item.bezahlt}
                        disabled={inArbeit}
                        onChange={() => onBezahlt(item.id, item.bezahlt)}
                        className="h-4 w-4 rounded border-slate-300 text-green-600 focus:ring-green-500"
                    />
                    <span className={item.bezahlt ? 'text-green-600' : 'text-slate-600'}>
                        {item.bezahlt ? 'Bezahlt' : 'Offen'}
                    </span>
                </label>
            </td>
        </tr>
    );
}

/** Skonto-Prozent mit verbleibenden Tagen, „abgelaufen“ oder „✓ genutzt“. */
function SkontoZelle({ item }: { item: Eingangsrechnung }) {
    if (item.skontoProzent == null || item.skontoTage == null) {
        return <span className="text-slate-400">–</span>;
    }
    return (
        <div className="flex flex-col items-center gap-1">
            <span className="text-slate-700 font-medium">{item.skontoProzent}%</span>
            {!item.bezahlt && (
                item.skontoAbgelaufen ? (
                    <span className="inline-flex items-center rounded-full bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-500">
                        abgelaufen
                    </span>
                ) : item.skontoVerbleibendeTage != null ? (
                    <span className={cn('inline-flex items-center rounded-full px-2 py-0.5 text-xs font-medium',
                        item.skontoVerbleibendeTage <= 2 ? 'bg-red-100 text-red-700'
                            : item.skontoVerbleibendeTage <= 5 ? 'bg-amber-100 text-amber-700'
                                : 'bg-green-100 text-green-700')}>
                        noch {item.skontoVerbleibendeTage} {item.skontoVerbleibendeTage === 1 ? 'Tag' : 'Tage'}
                    </span>
                ) : null
            )}
            {item.bezahlt && item.mitSkonto && (
                <span className="inline-flex items-center rounded-full bg-green-100 px-2 py-0.5 text-xs font-medium text-green-700">
                    ✓ genutzt
                </span>
            )}
        </div>
    );
}
