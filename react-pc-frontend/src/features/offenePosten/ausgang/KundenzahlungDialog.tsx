import { useEffect, useId, useState } from 'react';
import { DatePicker } from '../../../components/ui/datepicker';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { heuteIso } from '../../../lib/datum';
import { formatEur } from '../../../lib/dezimalZahl';
import type { OffenerPosten } from '../../../types';
import { ZahlungDialogRahmen } from '../bezahlt/ZahlungDialogRahmen';
import { ABZUG_NAME, mitDatum, pruefeZahltag, startEntwurf, werteZahlung } from './kundenzahlung';
import type { Kundenzahlung } from './useKundenzahlung';
import { ZahlungsBetrag, type ZahlungsTexte } from './ZahlungsBetrag';

const TEXTE: ZahlungsTexte = {
    soll: 'So viel muss auf dem Konto sein',
    anderer: 'Anderer Betrag eingegangen',
    feld: 'Eingegangener Betrag',
    restOffen: 'Sonst lass die Rechnung offen.',
};

interface Props {
    rechnung: OffenerPosten;
    speichert: boolean;
    /** Liefert true, wenn gespeichert wurde; dann schließt der Dialog. */
    onSpeichern: (zahlung: Kundenzahlung) => Promise<boolean>;
    onSchliessen: () => void;
}

/**
 * Kommt bei jedem Haken „Bezahlt“ einer Kundenrechnung und beim Bearbeiten der Zahlung. Der Nutzer trägt
 * nur den Tag ein; das Programm rechnet aus, was auf dem Konto sein muss. Ein Betragsfeld gibt es erst,
 * wenn ein anderer Betrag gekommen ist.
 */
export function KundenzahlungDialog({ rechnung, speichert, onSpeichern, onSchliessen }: Props) {
    const id = useId();
    const [heute] = useState(heuteIso);
    const [entwurf, setEntwurf] = useState(() => startEntwurf(rechnung, heute));
    const [versucht, setVersucht] = useState(false);
    const { bezahltAm, restErlassen } = entwurf;
    const stand = werteZahlung(rechnung, entwurf);
    const { gezahlt, fehlt } = stand;
    const gespeichertAm = rechnung.bezahlt ? rechnung.bezahltAm?.slice(0, 10) : undefined;
    const rechnungsdatum = rechnung.rechnungsdatum?.slice(0, 10);
    const tagFehler = pruefeZahltag(bezahltAm, rechnungsdatum, heute, gespeichertAm);

    useEffect(() => { document.getElementById(`${id}-datum`)?.focus(); }, [id]);

    // Die Zusage gilt nur für genau den Betrag, der gerade fehlt.
    const setzeBetrag = (betrag: string) => setEntwurf(alt => ({ ...alt, eigenerBetrag: betrag, restErlassen: false }));
    const speichern = async () => {
        setVersucht(true);
        if (tagFehler) { document.getElementById(`${id}-datum`)?.focus(); return; }
        if (gezahlt === null) { document.getElementById(`${id}-betrag`)?.focus(); return; }
        if (await onSpeichern({ bezahltAm, gezahltBrutto: gezahlt, restErlassen: fehlt > 0 && restErlassen })) onSchliessen();
    };

    return (
        <ZahlungDialogRahmen
            titel={rechnung.bezahlt ? 'Zahlung bearbeiten' : 'Ist das Geld da?'}
            beschreibung={`Rechnung ${rechnung.rechnungsnummer || rechnung.id} · ${rechnung.projektKunde || 'Kunde unbekannt'}`}
            knopfText={rechnung.bezahlt ? 'Speichern' : stand.feldOffen ? 'Als bezahlt markieren' : 'Stimmt, als bezahlt markieren'}
            gesperrt={stand.restOffen}
            speichert={speichert}
            onSpeichern={() => void speichern()}
            onSchliessen={onSchliessen}
        >
            <div>
                <div className="mb-1 flex items-center gap-1">
                    <label htmlFor={`${id}-datum`} className="text-sm font-medium text-slate-700">Bezahlt am</label>
                    <HintergrundInfo
                        titel="Zahlung vom Kunden"
                        hintergrund="Datum und Betrag werden an der Rechnung gespeichert, die Rechnung selbst bleibt unverändert. Ob das Skonto noch gilt, entscheidet das Datum."
                        wirkung="Zahlt der Kunde weniger, wird der Abzug in Netto und Umsatzsteuer aufgeteilt und zählt im Monat der Zahlung. Mahnungen gibt es für die Rechnung keine mehr. Nimmst du den Haken heraus, ist sie wieder offen."
                    />
                </div>
                <DatePicker
                    id={`${id}-datum`}
                    aria-label="Bezahlt am"
                    value={bezahltAm}
                    min={gespeichertAm && rechnungsdatum && gespeichertAm < rechnungsdatum ? gespeichertAm : rechnungsdatum}
                    max={heute}
                    error={versucht ? tagFehler ?? undefined : undefined}
                    onChange={tag => setEntwurf(alt => mitDatum(alt, rechnung, tag))}
                />
            </div>
            <ZahlungsBetrag
                id={`${id}-betrag`}
                forderung={rechnung}
                {...entwurf}
                stand={stand}
                texte={TEXTE}
                fehler={versucht ? stand.betragFehler : null}
                onBetrag={setzeBetrag}
                onErlassen={wert => setEntwurf(alt => ({ ...alt, restErlassen: wert }))}
            />
            <GespeicherterAbzug rechnung={rechnung} />
        </ZahlungDialogRahmen>
    );
}

/** Was beim letzten Speichern abgezogen wurde, aufgeteilt für die Umsatzsteuer. */
function GespeicherterAbzug({ rechnung: { abzugArt, abzugBrutto, abzugNetto, abzugSteuer } }: { rechnung: OffenerPosten }) {
    if (!abzugArt || !abzugBrutto) return null;
    const aufteilung = abzugNetto != null && abzugSteuer ? `, davon Netto ${formatEur(abzugNetto)} und Umsatzsteuer ${formatEur(abzugSteuer)}` : '';
    return <p className="text-xs text-slate-600 tabular-nums">{`Gespeichert: ${ABZUG_NAME[abzugArt]} ${formatEur(abzugBrutto)}${aufteilung}.`}</p>;
}
