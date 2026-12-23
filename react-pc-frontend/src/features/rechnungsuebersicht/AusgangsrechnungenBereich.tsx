import { useMemo } from 'react';
import { HintergrundInfo } from '../../components/ui/info-button';
import { BetragNettoBrutto } from '../../components/BetragNettoBrutto';
import type { PreviewDoc } from '../../components/DocumentPreviewModal';
import { RechnungsKacheln } from './RechnungsKacheln';
import { AuswahlKaestchen, BezahltChip, DokumentKnopf, RechnungsTabelle } from './RechnungsTabelle';
import { formatDatum, KOPF, zeilenKlasse } from './rechnungsTabelleFormat';
import { ausgangKennzahlen } from './rechnungsSummen';
import type { AusgangsrechnungDto } from './rechnungsuebersichtTypen';
import type { Auswahl } from './useAuswahl';

const GESAMTSUMME_INFO = (
    <HintergrundInfo
        titel="Gesamtsumme"
        hintergrund="Zusammengezählt werden die Nettobeträge aller angezeigten Rechnungen. Gutschriften und Stornorechnungen sind negativ und ziehen ab."
        wirkung="Die Zahl ist dieselbe wie der Umsatz in der Erfolgsanalyse für denselben Zeitraum. Der Bruttobetrag steht klein darunter."
    />
);

function ZahlStatus({ r }: { r: AusgangsrechnungDto }) {
    if (r.storniert || r.storno) {
        return (
            <span className="inline-flex px-2 py-1 rounded-full bg-slate-100 text-slate-700 text-xs font-medium">
                {r.storniert ? 'Storniert' : 'Storno'}
            </span>
        );
    }
    if (r.bezahlt == null) {
        return (
            <span className="inline-flex px-2 py-1 rounded-full bg-slate-100 text-slate-600 text-xs font-medium" title="Für diese Rechnung ist noch kein Zahlungsstatus hinterlegt.">
                Unbekannt
            </span>
        );
    }
    return <BezahltChip bezahlt={r.bezahlt} />;
}

interface Props {
    rechnungen: AusgangsrechnungDto[];
    laedt: boolean;
    auswahl: Auswahl;
    onVorschau: (doc: PreviewDoc) => void;
}

/** Reiter „Ausgangsrechnungen“: Kacheln und Tabelle der Kundenrechnungen, Beträge netto. */
export function AusgangsrechnungenBereich({ rechnungen, laedt, auswahl, onVorschau }: Props) {
    const kennzahlen = useMemo(() => ausgangKennzahlen(rechnungen), [rechnungen]);
    const alleIds = useMemo(() => rechnungen.map(r => r.id), [rechnungen]);

    return (
        <>
            <RechnungsKacheln kennzahlen={kennzahlen} summenTon="bg-rose-50 text-rose-600" summenInfo={GESAMTSUMME_INFO} />
            <RechnungsTabelle
                laedt={laedt}
                leer={rechnungen.length === 0}
                leerText="Keine Ausgangsrechnungen gefunden."
                kopf={(
                    <>
                        <th className="px-4 py-2.5 text-left">
                            <AuswahlKaestchen checked={auswahl.alleGewaehlt(alleIds)} onChange={() => auswahl.alleUmschalten(alleIds)} label="Alle Ausgangsrechnungen auswählen" />
                        </th>
                        <th className={`${KOPF} text-left`}>Projekt</th>
                        <th className={`${KOPF} text-left`}>Kunde</th>
                        <th className={`${KOPF} text-left`}>Rechnungsnr.</th>
                        <th className={`${KOPF} text-left`}>Datum</th>
                        <th className={`${KOPF} text-right`}>Betrag (netto)</th>
                        <th className={`${KOPF} text-center`}>Status</th>
                        <th className={`${KOPF} text-center`}>Dokument</th>
                    </>
                )}
            >
                {rechnungen.map(r => (
                    <tr key={r.id} className={zeilenKlasse(r.bezahlt)}>
                        <td className="px-4 py-3">
                            <AuswahlKaestchen checked={auswahl.ids.has(r.id)} onChange={() => auswahl.umschalten(r.id)} label={`${r.dokumentid || 'Rechnung'} auswählen`} />
                        </td>
                        <td className="px-4 py-3 text-sm text-rose-600 font-medium"><span className="block min-w-[7rem] max-w-[16rem] [overflow-wrap:anywhere]">{r.projektAuftragsnummer || '–'}</span></td>
                        <td className="px-4 py-3 text-sm text-slate-600">{r.projektKunde || '–'}</td>
                        <td className="px-4 py-3 text-sm text-slate-900 font-medium">
                            {r.editorUrl ? (
                                <a href={r.editorUrl} target="_blank" rel="noopener noreferrer"
                                    aria-label={`${r.dokumentid} im Dokumenteditor öffnen`}
                                    className="block min-w-[9rem] max-w-[16rem] [overflow-wrap:anywhere] text-rose-600 hover:underline">
                                    {r.dokumentid || '–'}
                                </a>
                            ) : r.dokumentid || '–'}
                            <div className="text-xs font-normal text-slate-500">{r.geschaeftsdokumentart}</div>
                        </td>
                        <td className="px-4 py-3 text-sm text-slate-600 whitespace-nowrap">{formatDatum(r.rechnungsdatum)}</td>
                        <td className="px-4 py-3"><BetragNettoBrutto netto={r.nettoBetrag} brutto={r.bruttoBetrag} /></td>
                        <td className="px-4 py-3 text-center"><ZahlStatus r={r} /></td>
                        <td className="px-4 py-3 text-center">
                            <DokumentKnopf pdfUrl={r.pdfUrl} onOeffnen={() => onVorschau({ url: r.pdfUrl!, title: r.dokumentid || 'Rechnung' })} />
                        </td>
                    </tr>
                ))}
            </RechnungsTabelle>
        </>
    );
}
