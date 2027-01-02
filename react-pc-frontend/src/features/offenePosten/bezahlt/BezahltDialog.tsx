import { useId, useState } from 'react';
import { AlertTriangle } from 'lucide-react';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { formatDatum } from '../../../lib/datum';
import { formatEur, formatProzent } from '../../../lib/dezimalZahl';
import type { Eingangsrechnung } from '../eingangsrechnung';
import { BetragFeld, MehrAlsHinweis } from './BetragFeld';
import { betragEntwurf, mehrAlsRechnung, pruefeGezahlt, skontoWahl, vorbelegung, type BezahltModus } from './gezahltBetrag';
import { SkontoSchnellwahl } from './SkontoSchnellwahl';
import { ZahlungDialogRahmen } from './ZahlungDialogRahmen';

interface Props {
    rechnung: Eingangsrechnung;
    modus: BezahltModus;
    speichert: boolean;
    /** Liefert true, wenn gespeichert wurde; dann schließt der Dialog. */
    onSpeichern: (gezahltBrutto: number) => Promise<boolean>;
    onSchliessen: () => void;
}

/**
 * „Wie viel hast du bezahlt?“ – kommt bei jedem Haken „Bezahlt“ einer Eingangsrechnung und beim
 * Ändern des gezahlten Betrags. Vorbelegt mit dem Vorschlag des Servers; bei Skonto mit Schnellwahl.
 */
export function BezahltDialog({ rechnung, modus, speichert, onSpeichern, onSchliessen }: Props) {
    const id = useId();
    const [entwurf, setEntwurf] = useState(() => vorbelegung(rechnung, modus));
    const [versucht, setVersucht] = useState(false);
    const geprueft = pruefeGezahlt(entwurf);
    const wert = 'wert' in geprueft ? geprueft.wert : null;
    const fehler = versucht && 'fehler' in geprueft ? geprueft.fehler : null;
    const wahl = skontoWahl(rechnung);
    const bestaetigen = modus === 'aendern' && rechnung.gezahltBestaetigen === true;
    const knopfText = modus === 'bezahlt' ? 'Als bezahlt markieren' : bestaetigen ? 'Betrag bestätigen' : 'Betrag speichern';

    const fokussiereFeld = () => document.getElementById(`${id}-betrag`)?.focus();
    const speichern = async () => {
        setVersucht(true);
        if (wert === null) { fokussiereFeld(); return; }
        if (await onSpeichern(wert)) onSchliessen();
    };

    return (
        <ZahlungDialogRahmen
            titel="Wie viel hast du bezahlt?"
            beschreibung={`Rechnung ${rechnung.dokumentNummer || rechnung.id} · ${rechnung.lieferantName || 'Lieferant unbekannt'}`}
            hinweis={bestaetigen && (
                <p className="flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-900">
                    <AlertTriangle aria-hidden className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
                    Die Rechnung wurde automatisch als bezahlt markiert. Weil Skonto möglich war, prüfe bitte den Betrag.
                </p>
            )}
            knopfText={knopfText}
            speichert={speichert}
            onSpeichern={() => void speichern()}
            onSchliessen={onSchliessen}
        >
            <BetragFeld
                id={`${id}-betrag`}
                beschriftung="Gezahlter Betrag (brutto)"
                info={
                    <HintergrundInfo
                        titel="Gezahlter Betrag"
                        hintergrund="Der Betrag wird an der Rechnung gespeichert."
                        wirkung="Die Erfolgsanalyse rechnet mit dem, was wirklich bezahlt wurde (auf netto zurückgerechnet), nicht mit dem Rechnungsbetrag. Du kannst ihn später in der Zeile ändern. Nimmst du den Haken heraus, wird er zurückgesetzt."
                    />
                }
                entwurf={entwurf}
                onChange={setEntwurf}
                fehler={fehler}
                autoFocus
            />
            {wert !== null && mehrAlsRechnung(wert, rechnung.betragBrutto) && (
                <MehrAlsHinweis was="der Rechnungsbetrag" betrag={rechnung.betragBrutto ?? 0} />
            )}
            {wahl && (
                <div className="space-y-2 rounded-lg bg-slate-50 px-3 py-3">
                    <p className="text-sm text-slate-700 tabular-nums">
                        <span className="whitespace-nowrap">{`Rechnungsbetrag ${formatEur(wahl.brutto)}`}</span>
                        {' · '}
                        <span className="whitespace-nowrap">{`mit ${formatProzent(wahl.prozent)} Skonto ${formatEur(wahl.mitSkonto)}`}</span>
                    </p>
                    {wahl.fristAbgelaufen && wahl.frist && (
                        <p className="text-xs text-slate-500">{`Skontofrist ist am ${formatDatum(wahl.frist)} abgelaufen.`}</p>
                    )}
                    <SkontoSchnellwahl
                        mitSkonto={wahl.mitSkonto}
                        brutto={wahl.brutto}
                        wert={wert}
                        onWaehle={betrag => { setEntwurf(betragEntwurf(betrag)); fokussiereFeld(); }}
                    />
                </div>
            )}
        </ZahlungDialogRahmen>
    );
}
