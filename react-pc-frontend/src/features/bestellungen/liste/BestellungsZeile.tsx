import { useId } from 'react';
import { stufen } from '../belegAngaben';
import { TYP_LABELS } from '../bestellungenListe';
import type { KetteDokument } from '../ketteTypen';
import { naechsterSchritt } from '../naechsterSchritt';
import { AufklappKnopf } from '../teile/AufklappKnopf';
import { Betrag, BetragHerkunft, LetzteBewegung } from '../teile/BestellungsAngaben';
import { BestellungsDetails } from '../teile/BestellungsDetails';
import { BestellungsKnoepfe } from '../teile/BestellungsKnoepfe';
import { LieferungZelle } from '../teile/Lieferung';
import { SchrittBelege } from '../teile/SchrittBelege';
import { SchrittStatus } from '../teile/SchrittStatus';
import type { EineBestellung } from '../umfeld';
import { BestellungsVorschlaege } from '../vorschlag/BestellungsVorschlaege';
import { hatVorschlaege } from '../vorschlag/vorschlagTexte';

/** So viele Schritte zeigt die Zeile; die übrigen stehen im aufgeklappten Teil. */
const SCHRITTE_ZEIGEN = 2;

/** Die Nummern der letzten Schritte, je Belegart eine Spalte. „AB“ steht nicht doppelt da, wenn die Nummer schon so anfängt. */
function LetzteSchritte({ dokumente, ...belege }: { dokumente: KetteDokument[]; onOeffnen: (dokument: KetteDokument) => void; offen: boolean; onAufklappen: () => void; bereichId: string }) {
    const mitBeleg = stufen(dokumente).filter(s => s.zeilen.length > 0).slice(-SCHRITTE_ZEIGEN);
    return (
        <ul className="flex min-h-10 gap-x-4 text-sm leading-5">
            {mitBeleg.map(stufe => (
                <li key={stufe.typ} className="flex min-w-0 gap-1.5">
                    {stufe.erreicht && !stufe.zeilen[0].dokument.dokumentNummer?.startsWith(TYP_LABELS[stufe.typ]) && <span className="shrink-0 text-slate-500">{TYP_LABELS[stufe.typ]}</span>}
                    <SchrittBelege stufe={stufe} {...belege} />
                </li>
            ))}
        </ul>
    );
}

/** Eine Bestellung als Tabellenzeile; aufgeklappt folgt der Rest über die volle Breite. */
export function BestellungsZeile({ kette, ort, heute, aktionen, beschaeftigt, offen, onAufklappen, fundort, mitLieferung, spalten }: EineBestellung & { spalten: number }) {
    const bereichId = useId();
    const schritt = naechsterSchritt(kette, ort, heute);
    const lieferant = kette.lieferantName || 'Unbekannter Lieferant';
    return (
        <tbody data-kette-id={kette.id} className="border-t border-slate-100 first-of-type:border-t-slate-200">
            <tr>
                <th scope="row" className="py-4 pl-6 pr-3 text-left font-normal">
                    <span className="block truncate text-[15px] font-semibold leading-6 text-slate-900" title={lieferant} data-kuerzung-erlaubt="">{lieferant}</span>
                    <LetzteBewegung kette={kette} heute={heute} fundort={fundort} />
                </th>
                {mitLieferung && <td className="px-3 py-4"><LieferungZelle kette={kette} heute={heute} /></td>}
                <td className="px-3 py-4">
                    <LetzteSchritte dokumente={kette.dokumente} onOeffnen={aktionen.oeffnePdf} offen={offen} onAufklappen={onAufklappen} bereichId={bereichId} />
                    <AufklappKnopf kette={kette} offen={offen} onUmschalten={onAufklappen} bereichId={bereichId} className="mt-1 rounded py-0.5" />
                </td>
                <td className="px-3 py-4">
                    <Betrag kette={kette} />
                    <BetragHerkunft kette={kette} className="line-clamp-2 leading-[18px]" />
                </td>
                <td className="py-4 pl-3 pr-6">
                    <div className="flex flex-col items-end gap-1.5">
                        <SchrittStatus kette={kette} schritt={schritt} onOeffnen={aktionen.oeffnePdf} className="max-w-full" />
                        <BestellungsKnoepfe kette={kette} ort={ort} aktionen={aktionen} beschaeftigt={beschaeftigt} schritt={schritt} />
                    </div>
                </td>
            </tr>
            {hatVorschlaege(kette) && (
                <tr>
                    <td colSpan={spalten} className="px-6 pb-5 pt-1"><BestellungsVorschlaege kette={kette} aktionen={aktionen} gesperrt={beschaeftigt} /></td>
                </tr>
            )}
            {offen && (
                <tr>
                    <td colSpan={spalten} className="border-t border-slate-100 bg-slate-50 px-6 pb-7 pt-5">
                        <BestellungsDetails id={bereichId} kette={kette} schritt={schritt} aktionen={aktionen} gesperrt={beschaeftigt} zweispaltig />
                    </td>
                </tr>
            )}
        </tbody>
    );
}
