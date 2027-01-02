import { useState } from 'react';
import { HintergrundInfo } from '../../ui/info-button';
import { Schalter } from '../../ui/schalter';
import { SkontoFelder } from '../../skonto/SkontoFelder';
import { tiefGleich } from '../../../lib/aenderungsVerlauf';
import { SKONTO_AUSGESCHALTET, entwurfAus, istSkontoRechnung, pruefeSkonto, type SkontoEntwurf, type SkontoWerte } from '../../../lib/skonto';
import { zugesagtText, type SkontoZusage } from '../../../lib/skontoZusage';
import { AnkerPopover } from '../chip/AnkerPopover';
import type { Anker } from '../chip/ankerLage';
import { skontoOhneDatum, skontoVorschau } from './skontoVorschau';

interface Props {
    anker: Anker;
    dokumentTyp: string;
    skonto: SkontoWerte | null;
    /** Werte beim Einschalten, wenn hier noch keine standen. */
    vorschlag: SkontoWerte | null;
    /** In den Einstellungen ausgeschaltet: lässt sich nur noch abschalten oder auf die Zusage zurückstellen. */
    ausgeschaltet: boolean;
    /** Was dem Kunden in einem früheren Dokument schon zugesagt ist. */
    zusage: SkontoZusage | null;
    rechnungsdatum: string;
    /** Zahlbetrag mit Umsatzsteuer; `null`, solange er nicht feststeht. */
    brutto: number | null;
    /** `undefined` = Eingabe unfertig. */
    onAendern: (skonto: SkontoWerte | null | undefined) => void;
    onSchliessen: () => void;
}

const werteIn = (entwurf: SkontoEntwurf): SkontoWerte | null => {
    const pruefung = pruefeSkonto(entwurf);
    return pruefung.gueltig ? pruefung.werte : null;
};

const DIESES_DOKUMENT: Readonly<Record<string, string>> = {
    ANGEBOT: 'diesem Angebot', NACHTRAGSANGEBOT: 'diesem Nachtragsangebot', AUFTRAGSBESTAETIGUNG: 'dieser Auftragsbestätigung',
};

/** Skonto dieses Dokuments. Fertige Eingaben gelten sofort, halbe oder falsche bleiben nur im Feld stehen. */
export function SkontoPopover({ anker, dokumentTyp, skonto, vorschlag, ausgeschaltet, zusage, rechnungsdatum, brutto, onAendern, onSchliessen }: Props) {
    const [an, setAn] = useState(skonto !== null);
    const [entwurf, setEntwurf] = useState(() => entwurfAus(skonto ?? vorschlag));

    // Von außen geändert (Rückgängig bei offenem Popover): Schalter und Felder nachziehen.
    const [bekannt, setBekannt] = useState(skonto);
    if (skonto !== bekannt) {
        setBekannt(skonto);
        if (!tiefGleich(skonto, an ? werteIn(entwurf) : null)) {
            setAn(skonto !== null);
            if (skonto) setEntwurf(entwurfAus(skonto));
        }
    }

    const schalte = (neu: boolean) => {
        // Im Betrieb ausgeschaltet: Wieder an geht es nur mit genau dem, was zugesagt ist.
        const start = neu && ausgeschaltet && zusage ? entwurfAus(zusage) : entwurf;
        setAn(neu);
        setEntwurf(start);
        onAendern(neu ? werteIn(start) ?? undefined : null);
    };
    const tippe = (neu: SkontoEntwurf) => {
        setEntwurf(neu);
        onAendern(werteIn(neu) ?? undefined);
    };
    const werte = an ? werteIn(entwurf) : null;
    const vorschau = werte && (istSkontoRechnung(dokumentTyp) ? skontoVorschau(werte, rechnungsdatum, brutto) : skontoOhneDatum(werte));

    return (
        <AnkerPopover
            anker={anker}
            titel="Skonto"
            breite={440}
            onSchliessen={onSchliessen}
            info={(
                <HintergrundInfo
                    titel="Skonto"
                    hintergrund="Was im Angebot steht, übernimmt das Programm in Auftragsbestätigung und Rechnung. Steht dort kein Skonto, haben sie auch keines. Steht {{SKONTO}} in einem Textbaustein, erscheint der Satz dort. Sonst steht er automatisch unter der Summe."
                    wirkung="Auf der Rechnung kommen der letzte Tag und der Betrag nach Abzug dazu, in der E-Rechnung steht dasselbe. Nach dem Buchen lässt es sich nicht mehr ändern. Bei Abschlägen gilt es für den einzelnen Abschlag, bei der Schlussrechnung nur für den Rest."
                />
            )}
        >
            <Schalter an={an} onChange={schalte} beschriftung={`Skonto auf ${DIESES_DOKUMENT[dokumentTyp] ?? 'dieser Rechnung'}`} disabled={ausgeschaltet && !an && !zusage} />
            {zusage && <p className="mt-1 px-1 text-sm text-slate-700">{zugesagtText(zusage)}</p>}
            {ausgeschaltet && <p className="mt-1 px-1 text-sm text-slate-600">{SKONTO_AUSGESCHALTET}</p>}
            {an && (
                <div className="mt-2 space-y-2 px-1">
                    <SkontoFelder entwurf={entwurf} onChange={tippe} zeigeFehlende disabled={ausgeschaltet} />
                    {vorschau && <p data-testid="skonto-vorschau" className="text-sm font-medium text-slate-900 tabular-nums">{vorschau}</p>}
                </div>
            )}
        </AnkerPopover>
    );
}
