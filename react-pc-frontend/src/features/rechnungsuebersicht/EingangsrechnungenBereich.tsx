import { useMemo } from 'react';
import { BetragNettoBrutto } from '../../components/BetragNettoBrutto';
import type { PreviewDoc } from '../../components/DocumentPreviewModal';
import { ERechnungHinweis } from '../lieferanten/dokumente/ERechnungHinweis';
import { RechnungsKacheln } from './RechnungsKacheln';
import { AuswahlKaestchen, BezahltChip, DokumentKnopf, RechnungsTabelle } from './RechnungsTabelle';
import { formatDatum, KOPF, zeilenKlasse } from './rechnungsTabelleFormat';
import { eingangKennzahlen } from './rechnungsSummen';
import type { EingangsrechnungDto } from './rechnungsuebersichtTypen';
import type { Auswahl } from './useAuswahl';

interface Props {
    rechnungen: EingangsrechnungDto[];
    laedt: boolean;
    auswahl: Auswahl;
    onVorschau: (doc: PreviewDoc) => void;
}

/** Reiter „Eingangsrechnungen“: Kacheln und Tabelle der Lieferantenrechnungen, Beträge netto. */
export function EingangsrechnungenBereich({ rechnungen, laedt, auswahl, onVorschau }: Props) {
    const kennzahlen = useMemo(() => eingangKennzahlen(rechnungen), [rechnungen]);
    const alleIds = useMemo(() => rechnungen.map(r => r.id), [rechnungen]);

    return (
        <>
            <RechnungsKacheln kennzahlen={kennzahlen} summenTon="bg-amber-50 text-amber-600" />
            <RechnungsTabelle
                laedt={laedt}
                leer={rechnungen.length === 0}
                leerText="Keine Eingangsrechnungen gefunden."
                kopf={(
                    <>
                        <th className="px-4 py-2.5 text-left">
                            <AuswahlKaestchen checked={auswahl.alleGewaehlt(alleIds)} onChange={() => auswahl.alleUmschalten(alleIds)} label="Alle Eingangsrechnungen auswählen" />
                        </th>
                        <th className={`${KOPF} text-left`}>Lieferant</th>
                        <th className={`${KOPF} text-left`}>Rechnungsnr.</th>
                        <th className={`${KOPF} text-left`}>Datum</th>
                        <th className={`${KOPF} text-right`}>Betrag (netto)</th>
                        <th className={`${KOPF} text-center`}>Bezahlt</th>
                        <th className={`${KOPF} text-center`}>Dokument</th>
                    </>
                )}
            >
                {rechnungen.map(r => (
                    <tr key={r.id} className={zeilenKlasse(r.bezahlt)}>
                        <td className="px-4 py-3">
                            <AuswahlKaestchen checked={auswahl.ids.has(r.id)} onChange={() => auswahl.umschalten(r.id)} label={`${r.dokumentNummer || 'Rechnung'} auswählen`} />
                        </td>
                        <td className="px-4 py-3 text-sm text-slate-900 font-medium">{r.lieferantName || '–'}</td>
                        <td className="px-4 py-3 text-sm text-slate-600">
                            {r.dokumentNummer || '–'}
                            <ERechnungHinweis
                                originalXmlUrl={r.originalXmlUrl}
                                lesefassung={r.lesefassung}
                                dateiname={r.originalDateiname}
                                belegName={`Rechnung ${r.dokumentNummer || r.id}`}
                                className="mt-1"
                            />
                        </td>
                        <td className="px-4 py-3 text-sm text-slate-600 whitespace-nowrap">{formatDatum(r.dokumentDatum)}</td>
                        <td className="px-4 py-3"><BetragNettoBrutto netto={r.betragNetto} brutto={r.betragBrutto} /></td>
                        <td className="px-4 py-3 text-center"><BezahltChip bezahlt={r.bezahlt} /></td>
                        <td className="px-4 py-3 text-center">
                            <DokumentKnopf pdfUrl={r.pdfUrl} onOeffnen={() => onVorschau({ url: r.pdfUrl!, title: r.dokumentNummer || 'Rechnung' })} />
                        </td>
                    </tr>
                ))}
            </RechnungsTabelle>
        </>
    );
}
