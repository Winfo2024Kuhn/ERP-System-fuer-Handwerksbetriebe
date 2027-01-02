import { useImperativeHandle, useState, type Ref } from 'react';
import { HintergrundInfo } from '../../ui/info-button';
import { Schalter } from '../../ui/schalter';
import { useToast } from '../../ui/toast';
import { SkontoFelder } from '../../skonto/SkontoFelder';
import { tiefGleich } from '../../../lib/aenderungsVerlauf';
import { SKONTO_AUSGESCHALTET, entwurfAus, istSkontoRechnung, pruefeSkonto, skontoText, type SkontoEntwurf, type SkontoWerte } from '../../../lib/skonto';
import { zugesagtText, type SkontoZusage } from '../../../lib/skontoZusage';
import { AnkerPopover } from '../chip/AnkerPopover';
import type { Anker } from '../chip/ankerLage';
import { skontoOhneDatum, skontoVorschau } from './skontoVorschau';

export interface SkontoEingabe {
    /** Übernimmt eine fertige Eingabe, eine falsche wird gemeldet. `true`, wenn sich dadurch etwas ändert. */
    abschliessen: () => boolean;
}

interface Props {
    anker: Anker;
    dokumentTyp: string;
    skonto: SkontoWerte | null;
    /** Werte beim Einschalten, wenn hier noch keine standen. */
    vorschlag: SkontoWerte | null;
    /** In den Einstellungen ausgeschaltet: lässt sich nur noch abschalten oder auf `zurueckAuf` zurückstellen. */
    ausgeschaltet: boolean;
    /** Ausgeschaltet im Betrieb: was hier trotzdem wieder an darf, also die Zusage oder der gespeicherte Stand. */
    zurueckAuf: SkontoWerte | null;
    /** Was dem Kunden in einem früheren Dokument schon zugesagt ist. */
    zusage: SkontoZusage | null;
    rechnungsdatum: string;
    /** Zahlbetrag mit Umsatzsteuer; `null`, solange er nicht feststeht. */
    brutto: number | null;
    /** Zum Abschließen von außen, bevor gespeichert wird. */
    eingabeRef?: Ref<SkontoEingabe>;
    /** `undefined` = Eingabe unfertig. */
    onAendern: (skonto: SkontoWerte | null | undefined) => void;
    onSchliessen: () => void;
}

/** Die Meldung liegt über „Speichern“. Käme sie schon beim Drücken der Maustaste, träfe der Klick sie statt den Knopf. */
const nachDemKlick = (melde: () => void) => document.addEventListener('mouseup', () => setTimeout(melde, 0), { once: true });

const werteIn = (entwurf: SkontoEntwurf): SkontoWerte | null => {
    const pruefung = pruefeSkonto(entwurf);
    return pruefung.gueltig ? pruefung.werte : null;
};

const DIESES_DOKUMENT: Readonly<Record<string, string>> = {
    ANGEBOT: 'diesem Angebot', NACHTRAGSANGEBOT: 'diesem Nachtragsangebot', AUFTRAGSBESTAETIGUNG: 'dieser Auftragsbestätigung',
};

/**
 * Skonto dieses Dokuments. Getipptes gilt erst, wenn die Eingabe fertig ist (Feld verlassen, Enter, Schließen oder
 * Speichern): Sonst stünden von „100“ kurz 10 % im Dokument. Falsches bleibt im Feld stehen und ändert nichts.
 */
export function SkontoPopover({ anker, dokumentTyp, skonto, vorschlag, ausgeschaltet, zurueckAuf, zusage, rechnungsdatum, brutto, eingabeRef, onAendern, onSchliessen }: Props) {
    const toast = useToast();
    const [an, setAn] = useState(skonto !== null);
    const [entwurf, setEntwurf] = useState(() => entwurfAus(skonto ?? vorschlag));
    const [getippt, setGetippt] = useState(false);

    // Von außen geändert (Rückgängig bei offenem Popover): Schalter und Felder nachziehen.
    const [bekannt, setBekannt] = useState(skonto);
    if (skonto !== bekannt) {
        setBekannt(skonto);
        if (!tiefGleich(skonto, an ? werteIn(entwurf) : null)) {
            setAn(skonto !== null);
            if (skonto) setEntwurf(entwurfAus(skonto));
            setGetippt(false);
        }
    }

    const schalte = (neu: boolean) => {
        // Im Betrieb ausgeschaltet: Wieder an geht es nur mit genau diesen Werten.
        const start = neu && ausgeschaltet && zurueckAuf ? entwurfAus(zurueckAuf) : entwurf;
        setAn(neu);
        setEntwurf(start);
        onAendern(neu ? werteIn(start) ?? undefined : null);
    };
    const tippe = (neu: SkontoEntwurf) => {
        setEntwurf(neu);
        setGetippt(true);
    };
    const pruefung = pruefeSkonto(entwurf);
    const werte = an && pruefung.gueltig ? pruefung.werte : null;
    const uebernimm = () => { if (an && getippt) onAendern(werte ?? undefined); };
    const abschliessen = (daneben = false): boolean => {
        uebernimm();
        if (an && !pruefung.gueltig) {
            const bleibt = skonto ? `bei ${skontoText(skonto)}` : 'ausgeschaltet';
            const melde = () => toast.error(`Skonto nicht übernommen. ${pruefung.prozentFehler ?? pruefung.tageFehler} Es bleibt ${bleibt}.`);
            if (daneben) nachDemKlick(melde);
            else melde();
        }
        return getippt && werte !== null && !tiefGleich(werte, skonto);
    };
    useImperativeHandle(eingabeRef, () => ({ abschliessen: () => abschliessen() }));
    const schliesse = (daneben?: boolean) => {
        abschliessen(daneben);
        onSchliessen();
    };
    const vorschau = werte && (istSkontoRechnung(dokumentTyp) ? skontoVorschau(werte, rechnungsdatum, brutto) : skontoOhneDatum(werte));

    return (
        <AnkerPopover
            anker={anker}
            titel="Skonto"
            breite={440}
            onSchliessen={schliesse}
            info={(
                <HintergrundInfo
                    titel="Skonto"
                    hintergrund="Was im Angebot steht, übernimmt das Programm in Auftragsbestätigung und Rechnung. Steht dort kein Skonto, haben sie auch keines. Steht {{SKONTO}} in einem Textbaustein, erscheint der Satz dort. Sonst steht er automatisch unter der Summe."
                    wirkung="Auf der Rechnung kommen der letzte Tag und der Betrag nach Abzug dazu, in der E-Rechnung steht dasselbe. Nach dem Buchen lässt es sich nicht mehr ändern. Bei Abschlägen gilt es für den einzelnen Abschlag, bei der Schlussrechnung nur für den Rest."
                />
            )}
        >
            <Schalter an={an} onChange={schalte} beschriftung={`Skonto auf ${DIESES_DOKUMENT[dokumentTyp] ?? 'dieser Rechnung'}`} disabled={ausgeschaltet && !an && !zurueckAuf} />
            {zusage && <p className="mt-1 px-1 text-sm text-slate-700">{zugesagtText(zusage)}</p>}
            {ausgeschaltet && <p className="mt-1 px-1 text-sm text-slate-600">{SKONTO_AUSGESCHALTET}</p>}
            {an && (
                <div className="mt-2 space-y-2 px-1">
                    <SkontoFelder entwurf={entwurf} onChange={tippe} onFertig={uebernimm} zeigeFehlende disabled={ausgeschaltet} />
                    {vorschau && <p data-testid="skonto-vorschau" className="text-sm font-medium text-slate-900 tabular-nums">{vorschau}</p>}
                </div>
            )}
        </AnkerPopover>
    );
}
