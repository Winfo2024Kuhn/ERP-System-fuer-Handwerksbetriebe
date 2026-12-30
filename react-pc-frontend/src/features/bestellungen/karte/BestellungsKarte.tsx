import { useId } from 'react';
import { Card } from '../../../components/ui/card';
import { naechsterSchritt } from '../naechsterSchritt';
import { AufklappKnopf } from '../teile/AufklappKnopf';
import { Betrag, BetragHerkunft, LetzteBewegung } from '../teile/BestellungsAngaben';
import { BestellungsDetails } from '../teile/BestellungsDetails';
import { BestellungsKnoepfe } from '../teile/BestellungsKnoepfe';
import { LieferungKarte } from '../teile/Lieferung';
import { SchrittStatus } from '../teile/SchrittStatus';
import type { EineBestellung } from '../umfeld';
import { BestellungsVorschlaege } from '../vorschlag/BestellungsVorschlaege';
import { hatVorschlaege } from '../vorschlag/vorschlagTexte';
import { KartenFortschritt } from './KartenFortschritt';

/**
 * Eine Bestellung als Karte. Zugeklappt hat jede Zone eine feste Höhe, deshalb sind alle Karten
 * eines Reiters gleich hoch. Nur eine Karte, auf der das Programm etwas fragt, bekommt darunter eine
 * Zone dazu. Was mehr Platz braucht, gehört in `BestellungsDetails`.
 */
export function BestellungsKarte({ kette, ort, heute, aktionen, beschaeftigt, offen, onAufklappen, fundort, mitLieferung }: EineBestellung) {
    const bereichId = useId();
    const schritt = naechsterSchritt(kette, ort, heute);
    const lieferant = kette.lieferantName || 'Unbekannter Lieferant';
    return (
        <Card data-kette-id={kette.id} className="min-w-0 overflow-hidden rounded-xl">
            <div className="space-y-4 px-6 pb-3 pt-6">
                <div>
                    <div className="flex h-6 items-start justify-between gap-4">
                        <h3 className="min-w-0 truncate text-base font-semibold leading-6 text-slate-900" title={lieferant} data-kuerzung-erlaubt="">{lieferant}</h3>
                        <Betrag kette={kette} />
                    </div>
                    <div className="flex h-5 items-center justify-between gap-4">
                        <LetzteBewegung kette={kette} heute={heute} fundort={fundort} />
                        <BetragHerkunft kette={kette} className="truncate leading-5" />
                    </div>
                </div>
                {mitLieferung && <LieferungKarte kette={kette} heute={heute} />}
                <KartenFortschritt dokumente={kette.dokumente} onOeffnen={aktionen.oeffnePdf} offen={offen} onAufklappen={onAufklappen} bereichId={bereichId} />
                <div className="flex items-center justify-between gap-3 border-t border-slate-100 pt-4">
                    <SchrittStatus kette={kette} schritt={schritt} onOeffnen={aktionen.oeffnePdf} zweizeilig />
                    <BestellungsKnoepfe kette={kette} ort={ort} aktionen={aktionen} beschaeftigt={beschaeftigt} schritt={schritt} />
                </div>
            </div>
            {hatVorschlaege(kette) && (
                <div className="border-t border-slate-100 px-6 py-4"><BestellungsVorschlaege kette={kette} aktionen={aktionen} gesperrt={beschaeftigt} /></div>
            )}
            <AufklappKnopf kette={kette} offen={offen} onUmschalten={onAufklappen} bereichId={bereichId}
                className="h-9 w-full border-t border-slate-100 bg-slate-50 px-6 hover:bg-rose-50 focus-visible:ring-inset" />
            {offen && <div className="bg-slate-50 px-6 pb-6 pt-3"><BestellungsDetails id={bereichId} kette={kette} schritt={schritt} aktionen={aktionen} gesperrt={beschaeftigt} /></div>}
        </Card>
    );
}
