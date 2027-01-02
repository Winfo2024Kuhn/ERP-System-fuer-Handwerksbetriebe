import { useEffect, useId, useState } from 'react';
import { AlertTriangle } from 'lucide-react';
import { DatePicker } from '../../../components/ui/datepicker';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { formatDatum, heuteIso } from '../../../lib/datum';
import { formatEur, formatProzent } from '../../../lib/dezimalZahl';
import type { OffenerPosten } from '../../../types';
import { BetragFeld, MehrAlsHinweis } from '../bezahlt/BetragFeld';
import { betragEntwurf, pruefeGezahlt } from '../bezahlt/gezahltBetrag';
import { SkontoSchnellwahl } from '../bezahlt/SkontoSchnellwahl';
import { ZahlungDialogRahmen } from '../bezahlt/ZahlungDialogRahmen';
import { ABZUG_NAME, beurteileZahlung, erwarteZahlung, mitDatum, pruefeZahltag, startEntwurf, type Zahlungserwartung } from './kundenzahlung';
import type { Kundenzahlung } from './useKundenzahlung';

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
    const { bezahltAm, eigenerBetrag, restErlassen } = entwurf;

    const erwartung = erwarteZahlung(rechnung, bezahltAm);
    const feldOffen = eigenerBetrag !== null || erwartung.betrag === null;
    const geprueft = feldOffen ? pruefeGezahlt(eigenerBetrag ?? '') : { wert: erwartung.betrag ?? 0 };
    const gezahlt = 'wert' in geprueft ? geprueft.wert : null;
    const urteil = gezahlt === null ? null : beurteileZahlung(erwartung, gezahlt);
    const fehlt = urteil?.fehlt ?? 0;
    const tagFehler = pruefeZahltag(bezahltAm, rechnung.rechnungsdatum, heute);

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
            knopfText={rechnung.bezahlt ? 'Speichern' : feldOffen ? 'Als bezahlt markieren' : 'Stimmt, als bezahlt markieren'}
            gesperrt={fehlt > 0 && !restErlassen}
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
                    min={rechnung.rechnungsdatum?.slice(0, 10)}
                    max={heute}
                    error={versucht ? tagFehler ?? undefined : undefined}
                    onChange={tag => setEntwurf(alt => mitDatum(alt, rechnung, tag))}
                />
            </div>
            {erwartung.betrag !== null && <ErwarteterBetrag betrag={erwartung.betrag} grund={begruende(erwartung, rechnung, bezahltAm)} />}
            {feldOffen ? (
                <>
                    <BetragFeld
                        id={`${id}-betrag`}
                        beschriftung="Eingegangener Betrag"
                        entwurf={eigenerBetrag ?? ''}
                        onChange={setzeBetrag}
                        fehler={versucht && 'fehler' in geprueft ? geprueft.fehler : null}
                    />
                    {erwartung.skonto && erwartung.offen !== null && (
                        <SkontoSchnellwahl mitSkonto={erwartung.skonto.mitSkonto} brutto={erwartung.offen} wert={gezahlt} onWaehle={betrag => setzeBetrag(betragEntwurf(betrag))} />
                    )}
                    {urteil?.mehrAlsOffen && <MehrAlsHinweis was="der offene Betrag" betrag={erwartung.offen ?? 0} />}
                    {!!urteil?.mehrAlsMitSkonto && (
                        <p role="status" className="text-sm text-slate-700 tabular-nums">{formatEur(urteil.mehrAlsMitSkonto)} mehr, als mit Skonto nötig war.</p>
                    )}
                    {fehlt > 0 && (
                        <RestHinweis
                            text={`${erwartung.skonto && !erwartung.skontoGilt && bezahltAm ? `Die Skontofrist ist am ${formatDatum(erwartung.skonto.frist)} abgelaufen. ` : ''}Es fehlen ${formatEur(fehlt)}.`}
                            erlassen={restErlassen}
                            onErlassen={wert => setEntwurf(alt => ({ ...alt, restErlassen: wert }))}
                        />
                    )}
                </>
            ) : (
                <button
                    type="button"
                    onClick={() => setzeBetrag(betragEntwurf(erwartung.betrag ?? 0))}
                    className="rounded text-sm font-medium text-rose-700 underline-offset-2 hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                >
                    Anderer Betrag eingegangen
                </button>
            )}
            <GespeicherterAbzug rechnung={rechnung} />
        </ZahlungDialogRahmen>
    );
}

/** Warum genau dieser Betrag erwartet wird. */
function begruende({ offen, skonto, skontoGilt }: Zahlungserwartung, rechnung: OffenerPosten, bezahltAm: string): string {
    const mitGutschrift = (rechnung.gutgeschrieben ?? 0) > 0;
    if (!skonto) return mitGutschrift ? 'Rest nach Gutschrift' : 'Rechnungsbetrag';
    if (!skontoGilt) {
        return bezahltAm
            ? `Voller Betrag, die Skontofrist ist am ${formatDatum(skonto.frist)} abgelaufen.`
            : `Voller Betrag. Skonto gibt es bei Zahlung bis ${formatDatum(skonto.frist)}.`;
    }
    return `${mitGutschrift ? 'Rest nach Gutschrift' : 'Rechnung'} ${formatEur(offen ?? 0)} − ${formatProzent(skonto.prozent)} Skonto ${formatEur(skonto.betrag)}, Frist bis ${formatDatum(skonto.frist)}`;
}

function ErwarteterBetrag({ betrag, grund }: { betrag: number; grund: string }) {
    return (
        <div aria-live="polite" className="rounded-lg bg-slate-50 px-4 py-3 tabular-nums">
            <p className="text-sm text-slate-700">So viel muss auf dem Konto sein</p>
            <p data-testid="erwarteter-betrag" className="text-2xl font-semibold text-slate-900">{formatEur(betrag)}</p>
            <p className="mt-0.5 text-xs text-slate-600">{grund}</p>
        </div>
    );
}

function RestHinweis({ text, erlassen, onErlassen }: { text: string; erlassen: boolean; onErlassen: (erlassen: boolean) => void }) {
    return (
        <div className="space-y-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2.5 text-sm text-amber-900">
            <p role="status" className="flex items-start gap-2">
                <AlertTriangle aria-hidden className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
                {text}
            </p>
            <label className="flex cursor-pointer items-center gap-2 font-medium">
                <input
                    type="checkbox"
                    checked={erlassen}
                    onChange={e => onErlassen(e.target.checked)}
                    className="h-4 w-4 rounded border-slate-300 accent-rose-600 focus:ring-rose-500"
                />
                Den Rest verlange ich nicht mehr
            </label>
            {!erlassen && <p>Sonst lass die Rechnung offen.</p>}
        </div>
    );
}

/** Was beim letzten Speichern abgezogen wurde, aufgeteilt für die Umsatzsteuer. */
function GespeicherterAbzug({ rechnung: { abzugArt, abzugBrutto, abzugNetto, abzugSteuer } }: { rechnung: OffenerPosten }) {
    if (!abzugArt || !abzugBrutto) return null;
    const aufteilung = abzugNetto != null && abzugSteuer ? `, davon Netto ${formatEur(abzugNetto)} und Umsatzsteuer ${formatEur(abzugSteuer)}` : '';
    return <p className="text-xs text-slate-600 tabular-nums">{`Gespeichert: ${ABZUG_NAME[abzugArt]} ${formatEur(abzugBrutto)}${aufteilung}.`}</p>;
}
