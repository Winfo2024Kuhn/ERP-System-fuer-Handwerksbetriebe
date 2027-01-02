import { Printer, RefreshCw } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { formatDatum } from '../../../lib/datum';
import type { OffenerPosten } from '../../../types';
import { formatDate, formatEuro } from '../eingangsrechnung';
import { ZeilenSchild } from '../ZeilenSchild';
import { beschreibeFaelligkeit, mahnstufeLabel, mussGedrucktWerden, tageText } from './ausgangsrechnung';
import { PdfKnopf } from './PdfKnopf';
import type { MahnungDruck } from './useMahnungDruck';

/** Gelbe Zeile unter der Rechnung: eine Zahlungserinnerung oder Mahnung. */
export function MahnungZeile({ mahnung, onVorschau, drucken }: {
    mahnung: OffenerPosten;
    onVorschau: (url: string, titel: string) => void;
    drucken: MahnungDruck;
}) {
    const stufe = mahnstufeLabel(mahnung);
    const ungedruckt = mussGedrucktWerden(mahnung);
    // Vor dem Druck läuft keine Frist, auch wenn der Server noch ein altes Datum liefert.
    const faellig = beschreibeFaelligkeit(ungedruckt ? null : mahnung.faelligkeitsdatum);
    return (
        <tr className="bg-amber-50 align-top border-l-4 border-amber-200 hover:bg-amber-100">
            {/* Über Projekt und Kunde: Beides steht schon in der Rechnungszeile darüber. */}
            <td colSpan={2} className="px-2 py-3 2xl:px-3 text-sm text-amber-700">
                <div className="flex items-center gap-2">
                    <span className="text-lg leading-none text-amber-500">↳</span>
                    <span className="font-semibold">{stufe}</span>
                </div>
            </td>
            <td className="px-2 py-3 2xl:px-3 text-sm text-slate-900">
                <span className="block min-w-[7rem] max-w-[16rem] [overflow-wrap:anywhere]">{mahnung.rechnungsnummer || '–'}</span>
                {ungedruckt && (
                    <span className="mt-1 block max-w-[13rem] text-xs text-amber-800">
                        Keine E-Mail-Adresse hinterlegt. Bitte drucken und per Post verschicken.
                    </span>
                )}
            </td>
            <td className="px-2 py-3 2xl:px-3 text-sm text-slate-600 whitespace-nowrap">{formatDate(mahnung.rechnungsdatum)}</td>
            <td className="px-2 py-3 2xl:px-3 text-sm text-slate-600 whitespace-nowrap"><Versandt mahnung={mahnung} /></td>
            <td className="px-2 py-3 2xl:px-3 text-sm text-slate-600 whitespace-nowrap">{ungedruckt ? 'ab Druck' : formatDate(mahnung.faelligkeitsdatum)}</td>
            <td className={`px-2 py-3 2xl:px-3 text-sm ${faellig.className}`} title={faellig.label || undefined}>{tageText(faellig.diffTage)}</td>
            {/* Skonto gibt es nur für die Rechnung selbst. */}
            <td />
            <td className="px-2 py-3 2xl:px-3 text-right text-sm font-semibold text-slate-900 whitespace-nowrap">
                {mahnung.rechnungsbetrag != null ? `${formatEuro(mahnung.rechnungsbetrag)} €` : '–'}
            </td>
            <td className="px-2 py-3 2xl:px-3 text-center">
                <PdfKnopf url={mahnung.url} titel={ungedruckt ? 'Vorschau öffnen. Datum und Frist setzt erst „Drucken“.' : 'Mahnung öffnen'} mahnung
                    onOeffnen={url => onVorschau(url, ungedruckt ? `${stufe} (Vorschau, noch nicht gedruckt)` : stufe)} />
            </td>
            <td className="px-2 py-3 2xl:px-3 text-center text-sm text-slate-400">
                {mahnung.perPost ? <DruckKnopf mahnung={mahnung} dringend={ungedruckt} drucken={drucken} /> : '–'}
            </td>
        </tr>
    );
}

/** Druckdatum des Briefs, sonst der Versandtag der E-Mail, sonst „Nicht versendet“. */
function Versandt({ mahnung }: { mahnung: OffenerPosten }) {
    if (mussGedrucktWerden(mahnung)) return <ZeilenSchild ton="amber">Nicht versendet</ZeilenSchild>;
    if (!mahnung.perPost || !mahnung.gedrucktAm) return formatDate(mahnung.emailVersandDatum);
    return (
        <>
            {/* Darf vor dem Datum umbrechen, sonst drückt die Zeile auf 14 Zoll den Drucken-Knopf aus dem Bild. */}
            <span className="block whitespace-normal">{`Gedruckt\u00a0am ${formatDatum(mahnung.gedrucktAm)}`}</span>
            <span className="block text-xs">Per Post</span>
        </>
    );
}

/** „Drucken“ in der Zeile; umrandet, solange der Brief noch raus muss, danach zurückhaltend. */
function DruckKnopf({ mahnung, dringend, drucken: { inArbeit, drucken } }: { mahnung: OffenerPosten; dringend: boolean; drucken: MahnungDruck }) {
    const laeuft = inArbeit === mahnung.id;
    const Symbol = laeuft ? RefreshCw : Printer;
    return (
        <Button
            size="sm"
            className="px-2"
            variant={dringend ? 'outline' : 'ghost'}
            disabled={inArbeit !== null}
            title={laeuft ? 'Wird gedruckt …' : inArbeit !== null ? 'Eine andere Mahnung wird gerade gedruckt.'
                : mahnung.gedrucktAm ? 'Noch einmal drucken, das Druckdatum bleibt' : undefined}
            aria-label={`${mahnung.rechnungsnummer || mahnstufeLabel(mahnung)} drucken`}
            onClick={() => void drucken(mahnung)}
        >
            <Symbol aria-hidden className={`h-4 w-4 ${laeuft ? 'motion-safe:animate-spin' : ''}`} />
            Drucken
        </Button>
    );
}
