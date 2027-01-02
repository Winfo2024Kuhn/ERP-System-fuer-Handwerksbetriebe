import { useEffect, useRef } from 'react';
import { AlertTriangle } from 'lucide-react';
import { formatDatum } from '../../../lib/datum';
import { formatEur, formatProzent } from '../../../lib/dezimalZahl';
import { BetragFeld, MehrAlsHinweis } from '../bezahlt/BetragFeld';
import { betragEntwurf } from '../bezahlt/gezahltBetrag';
import { SkontoSchnellwahl } from '../bezahlt/SkontoSchnellwahl';
import type { Forderung, Zahlungserwartung, Zahlungsstand } from './kundenzahlung';

export interface ZahlungsTexte {
    /** Über dem berechneten Betrag. */
    soll: string;
    /** Knopf, der das Betragsfeld öffnet. */
    anderer: string;
    /** Beschriftung des Betragsfelds. */
    feld: string;
    /** Was zu tun ist, wenn der Rest nicht erlassen wird. */
    restOffen: string;
}

interface Props {
    /** DOM-Id des Betragsfelds. */
    id: string;
    forderung: Forderung;
    bezahltAm: string;
    eigenerBetrag: string | null;
    restErlassen: boolean;
    /** Ergebnis von `werteZahlung` zu genau diesen Angaben. */
    stand: Zahlungsstand;
    texte: ZahlungsTexte;
    fehler?: string | null;
    onBetrag: (entwurf: string) => void;
    onErlassen: (erlassen: boolean) => void;
}

/**
 * Was der Kunde an diesem Tag zahlen muss, mit Begründung; auf Wunsch ein anderer Betrag samt Haken für
 * den erlassenen Rest. Gemeinsam für „Ist das Geld da?“ in den Offenen Posten und „Geld eingenommen“ in der Kasse.
 */
export function ZahlungsBetrag({ id, forderung, bezahltAm, eigenerBetrag, restErlassen, stand, texte, fehler = null, onBetrag, onErlassen }: Props) {
    const { erwartung, feldOffen, gezahlt, fehlt, mehrAlsOffen, mehrAlsMitSkonto } = stand;
    const { betrag, offen, skonto, skontoGilt } = erwartung;
    return (
        <>
            {betrag !== null && (
                <div aria-live="polite" className="rounded-lg bg-slate-50 px-4 py-3 tabular-nums">
                    <p className="text-sm text-slate-700">{texte.soll}</p>
                    <p data-testid="erwarteter-betrag" className="text-2xl font-semibold text-slate-900">{formatEur(betrag)}</p>
                    <p className="mt-0.5 text-xs text-slate-600">{begruende(erwartung, forderung, bezahltAm)}</p>
                </div>
            )}
            {feldOffen ? (
                <>
                    <BetragFeld id={id} beschriftung={texte.feld} entwurf={eigenerBetrag ?? ''} onChange={onBetrag} fehler={fehler} />
                    {skonto && offen !== null && (
                        <SkontoSchnellwahl mitSkonto={skonto.mitSkonto} brutto={offen} wert={gezahlt} onWaehle={wert => onBetrag(betragEntwurf(wert))} />
                    )}
                    {mehrAlsOffen && <MehrAlsHinweis was="der offene Betrag" betrag={offen ?? 0} />}
                    {mehrAlsMitSkonto > 0 && (
                        <p role="status" className="text-sm text-slate-700 tabular-nums">{formatEur(mehrAlsMitSkonto)} mehr, als mit Skonto nötig war.</p>
                    )}
                    {fehlt > 0 && (
                        <RestHinweis
                            text={`${skonto && !skontoGilt && bezahltAm ? `Die Skontofrist ist am ${formatDatum(skonto.frist)} abgelaufen. ` : ''}Es fehlen ${formatEur(fehlt)}.`}
                            restOffen={texte.restOffen}
                            erlassen={restErlassen}
                            onErlassen={onErlassen}
                        />
                    )}
                </>
            ) : (
                <button
                    type="button"
                    onClick={() => onBetrag(betragEntwurf(betrag ?? 0))}
                    className="rounded text-sm font-medium text-rose-700 underline-offset-2 hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                >
                    {texte.anderer}
                </button>
            )}
        </>
    );
}

/** Warum genau dieser Betrag erwartet wird. */
function begruende({ offen, skonto, skontoGilt }: Zahlungserwartung, forderung: Forderung, bezahltAm: string): string {
    const mitGutschrift = (forderung.gutgeschrieben ?? 0) > 0;
    if (!skonto) return mitGutschrift ? 'Rest nach Gutschrift' : 'Rechnungsbetrag';
    if (!skontoGilt) {
        return bezahltAm
            ? `Voller Betrag, die Skontofrist ist am ${formatDatum(skonto.frist)} abgelaufen.`
            : `Voller Betrag. Skonto gibt es bei Zahlung bis ${formatDatum(skonto.frist)}.`;
    }
    return `${mitGutschrift ? 'Rest nach Gutschrift' : 'Rechnung'} ${formatEur(offen ?? 0)} − ${formatProzent(skonto.prozent)} Skonto ${formatEur(skonto.betrag)}, Frist bis ${formatDatum(skonto.frist)}`;
}

interface RestProps {
    text: string;
    restOffen: string;
    erlassen: boolean;
    onErlassen: (erlassen: boolean) => void;
}

function RestHinweis({ text, restOffen, erlassen, onErlassen }: RestProps) {
    const ref = useRef<HTMLDivElement>(null);
    // Erscheint oft unterhalb des sichtbaren Teils, ohne den Haken lässt sich aber nicht speichern.
    useEffect(() => { ref.current?.scrollIntoView?.({ block: 'nearest' }); }, []);
    return (
        <div ref={ref} className="space-y-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2.5 text-sm text-amber-900">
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
            {!erlassen && <p>{restOffen}</p>}
        </div>
    );
}
