import { Pencil } from 'lucide-react';
import { useNavigate } from 'react-router-dom';
import { cn } from '../../../lib/utils';
import type { OffenerPosten } from '../../../types';
import { tageBis } from '../../../lib/datum';
import { formatDate, formatEuro } from '../eingangsrechnung';
import { SkontoZelle } from '../SkontoZelle';
import {
    beschreibeFaelligkeit, mahnstufeLabel, mussGedrucktWerden, offenerBetragVon, tageText, type RechnungMitMahnungen,
} from './ausgangsrechnung';
import { istDurchGutschriftErledigt } from './kundenzahlung';
import { MahnungZeile } from './MahnungZeile';
import { PdfKnopf } from './PdfKnopf';
import type { MahnungDruck } from './useMahnungDruck';
import { ZahlungAnzeige } from './ZahlungAnzeige';

export interface AusgangsrechnungZeileProps {
    gruppe: RechnungMitMahnungen;
    /** Schon bezahlt („Bezahlte anzeigen“): blass, ohne Mahnungen und Fälligkeit. */
    erledigt: boolean;
    /** Der Haken „Bezahlt“ wird gerade gespeichert. */
    inArbeit: boolean;
    /** Haken umgestellt: offene Rechnung → Zahlung eintragen, bezahlte → wieder offen. */
    onBezahlt: (rechnung: OffenerPosten) => void;
    onZahlungBearbeiten: (rechnung: OffenerPosten) => void;
    onVorschau: (url: string, titel: string) => void;
    drucken: MahnungDruck;
}

/** Eine Kundenrechnung im Reiter „Ausgangsrechnungen“ mit ihren Mahnungen darunter. */
export function AusgangsrechnungZeile({ gruppe, erledigt, inArbeit, onBezahlt, onZahlungBearbeiten, onVorschau, drucken }: AusgangsrechnungZeileProps) {
    const navigate = useNavigate();
    const { invoice } = gruppe;
    // Bei bezahlten Rechnungen sind Mahnungen und Fälligkeit erledigt.
    const mahnungen = erledigt ? [] : gruppe.mahnungen;
    const faellig = erledigt
        ? { label: 'Bezahlt', className: 'text-slate-400', diffTage: null }
        : beschreibeFaelligkeit(invoice.faelligkeitsdatum);

    return (
        <>
            <tr
                data-dokument-id={invoice.id}
                data-bezahlt={erledigt || undefined}
                aria-busy={inArbeit || undefined}
                className={cn(
                    'align-top transition-colors',
                    erledigt ? 'bg-slate-50/70 text-slate-500 hover:bg-slate-100/70'
                        : mahnungen.length > 0 ? 'border-l-4 border-amber-300 bg-white hover:bg-rose-50/30' : 'bg-white hover:bg-slate-50/80',
                )}
            >
                {/* Projekt */}
                <td className="px-2 py-3 2xl:px-3 text-sm">
                    {invoice.projektId ? (
                        <button
                            type="button"
                            onClick={() => navigate(`/projekte?projektId=${invoice.projektId}`)}
                            className="block min-w-[7rem] max-w-[16rem] text-left text-rose-600 hover:text-rose-800 hover:underline font-medium transition-colors [overflow-wrap:anywhere]"
                        >
                            {invoice.projektAuftragsnummer || '–'}
                        </button>
                    ) : (
                        <span className="block min-w-[7rem] max-w-[16rem] text-slate-400 [overflow-wrap:anywhere]">{invoice.projektAuftragsnummer || '–'}</span>
                    )}
                </td>
                {/* Kunde */}
                <td className="px-2 py-3 2xl:px-3 text-sm text-slate-600">{invoice.projektKunde || '–'}</td>
                {/* Rechnungsnummer */}
                <td className="px-2 py-3 2xl:px-3 text-sm text-slate-900">
                    <div className="space-y-1">
                        <span className="block min-w-[7rem] max-w-[16rem] [overflow-wrap:anywhere]">{invoice.rechnungsnummer || '–'}</span>
                        <LetzteMahnstufe mahnung={mahnungen.at(-1)} />
                    </div>
                </td>
                {/* Rechnungsdatum, Versandt, Fällig */}
                <td className="px-2 py-3 2xl:px-3 text-sm text-slate-600 whitespace-nowrap">{formatDate(invoice.rechnungsdatum)}</td>
                <td className="px-2 py-3 2xl:px-3 text-sm text-slate-600 whitespace-nowrap">{formatDate(invoice.emailVersandDatum)}</td>
                <td className="px-2 py-3 2xl:px-3 text-sm text-slate-600 whitespace-nowrap">{formatDate(invoice.faelligkeitsdatum)}</td>
                {/* Tage */}
                <td className={`px-2 py-3 2xl:px-3 text-sm ${faellig.className}`} title={faellig.label}>{tageText(faellig.diffTage)}</td>
                {/* Skonto */}
                <td className="px-2 py-3 2xl:px-3 text-center text-sm">
                    <SkontoZelle
                        prozent={invoice.skontoProzent}
                        verbleibendeTage={tageBis(invoice.skontoFrist)}
                        abgelaufen={invoice.skontoAbgelaufen === true}
                        bezahlt={erledigt}
                        genutzt={invoice.abzugArt === 'SKONTO'}
                    />
                </td>
                {/* Betrag */}
                <td className={cn('px-2 py-3 2xl:px-3 text-right text-sm font-semibold whitespace-nowrap', erledigt ? 'text-slate-500' : 'text-slate-900')}>
                    <OffenerBetrag rechnung={invoice} />
                    {erledigt && <ZahlungAnzeige rechnung={invoice} />}
                </td>
                {/* Dokument */}
                <td className="px-2 py-3 2xl:px-3 text-center">
                    <PdfKnopf url={invoice.url} titel="Rechnung ansehen" onOeffnen={url => onVorschau(url, invoice.rechnungsnummer || 'Rechnung')} />
                </td>
                {/* Bezahlt */}
                <td className="px-2 py-3 2xl:px-3 text-center">
                    <label
                        title={inArbeit ? 'Wird gespeichert …' : undefined}
                        className={cn(
                            'inline-flex items-center gap-2 text-sm font-medium',
                            erledigt ? 'text-slate-500' : 'text-slate-600',
                            inArbeit ? 'cursor-wait opacity-60' : 'cursor-pointer',
                        )}
                    >
                        <input
                            type="checkbox"
                            checked={invoice.bezahlt}
                            disabled={inArbeit}
                            onChange={() => onBezahlt(invoice)}
                            className="h-4 w-4 rounded border-slate-300 text-rose-600 focus:ring-rose-500"
                        />
                        Bezahlt
                    </label>
                    {erledigt && !istDurchGutschriftErledigt(invoice) && (
                        <button
                            type="button"
                            disabled={inArbeit}
                            onClick={() => onZahlungBearbeiten(invoice)}
                            aria-label={`Zahlung von ${invoice.rechnungsnummer || invoice.id} bearbeiten`}
                            className="mx-auto mt-1 flex items-center gap-1 rounded text-xs font-medium text-slate-600 hover:text-rose-700 hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:opacity-60"
                        >
                            <Pencil aria-hidden className="h-3 w-3" />
                            Bearbeiten
                        </button>
                    )}
                </td>
            </tr>
            {mahnungen.map(mahnung => <MahnungZeile key={mahnung.id} mahnung={mahnung} onVorschau={onVorschau} drucken={drucken} />)}
        </>
    );
}

/** Schild mit der letzten Mahnstufe; darunter, wenn sie noch gedruckt werden muss. */
function LetzteMahnstufe({ mahnung }: { mahnung: OffenerPosten | undefined }) {
    if (!mahnung) return null;
    return (
        <span className="flex flex-col items-start gap-0.5">
            <span className="inline-flex items-center rounded-full bg-amber-100 px-2 py-1 text-xs font-semibold text-amber-700">
                {mahnstufeLabel(mahnung)}
            </span>
            {mussGedrucktWerden(mahnung) && <span className="text-xs text-amber-800">Noch nicht gedruckt</span>}
        </span>
    );
}

/** Offener Betrag; bei Gutschriften darunter klein, wie er zustande kommt. */
function OffenerBetrag({ rechnung }: { rechnung: OffenerPosten }) {
    const offen = offenerBetragVon(rechnung);
    const gutschrift = rechnung.gutgeschrieben ?? 0;
    return (
        <>
            {offen != null ? `${formatEuro(offen)} €` : '–'}
            {gutschrift > 0 && rechnung.rechnungsbetrag != null && (
                <span className="block text-xs font-normal text-slate-500">
                    Rechnung {formatEuro(rechnung.rechnungsbetrag)} € · Gutschrift −{formatEuro(gutschrift)} €
                </span>
            )}
        </>
    );
}
