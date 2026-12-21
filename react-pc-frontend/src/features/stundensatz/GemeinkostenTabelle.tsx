import { HelpCircle, RotateCcw } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { useToast } from '../../components/ui/toast';
import { formatDecimalInput } from '../../lib/numberInput';
import { ZahlFeld } from './ZahlFeld';
import { ABSCHREIBUNG_SCHLUESSEL, betragFeldId, hatPrivatanteil } from './gemeinkostenZeilen';
import { TABELLEN_KOPF, ZAHL_ZELLE } from './SchrittKarte';
import { pruefeJahresbetrag } from './kostenEntwurf';
import { speichereGemeinkosten } from './stundensatzApi';
import { BetragProJahrInfo, PrivatanteilInfo } from './stundensatzInfos';
import { formatEur } from '../../lib/dezimalZahl';
import type { GemeinkostenZeile, StundensatzErgebnis } from './stundensatzTypen';
import type { Speichere } from './useStundensatzDaten';

interface GemeinkostenTabelleProps {
    ergebnis: StundensatzErgebnis;
    speichere: Speichere;
}

const QUELLE: Record<GemeinkostenZeile['quelle'], string> = {
    BWA: 'aus BWA',
    BWA_VORJAHR: 'aus BWA Vorjahr',
    BELEGE: 'aus Belegen',
    FESTE_KOSTEN: 'aus deinen festen Kosten',
    EIGEN: 'selbst eingetragen',
};

/** Laufende Kosten je Gruppe; der Betrag pro Jahr lässt sich je Zeile überschreiben. */
export function GemeinkostenTabelle({ ergebnis, speichere }: GemeinkostenTabelleProps) {
    const toast = useToast();
    const { jahr } = ergebnis;

    const uebernehmen = (zeile: GemeinkostenZeile, entwurf: string) => {
        const pruefung = pruefeJahresbetrag(entwurf);
        if (!pruefung.gueltig) { toast.error(pruefung.meldung); return false; }
        return speichere(() => speichereGemeinkosten(jahr, zeile.schluessel, pruefung.wert));
    };

    if (ergebnis.gemeinkostenZeilen.length === 0) {
        return <p className="rounded-lg border border-dashed border-slate-200 p-4 text-sm text-slate-600">Für {jahr} sind keine laufenden Kosten bekannt.</p>;
    }
    return (
        <div className="space-y-2">
            <div className="-m-1 overflow-x-auto p-1">
                <table className="w-full text-sm">
                    <thead>
                        <tr className={TABELLEN_KOPF}>
                            <th scope="col" className="py-2 pr-4 font-medium">Kosten</th>
                            <th scope="col" className="py-2 pr-4 font-medium">Woher</th>
                            <th scope="col" className="py-2 pl-4 text-right font-medium">
                                <span className="inline-flex items-center gap-1">Betrag pro Jahr <BetragProJahrInfo /></span>
                            </th>
                            <th scope="col" className="py-2 pl-4"><span className="sr-only">Aktionen</span></th>
                        </tr>
                    </thead>
                    <tbody>
                        {ergebnis.gemeinkostenZeilen.map(zeile => (
                            <tr key={zeile.schluessel} aria-label={zeile.bezeichnung} className="border-b border-slate-100">
                                <td className="py-2 pr-4">
                                    <span className="font-medium text-slate-900">{zeile.bezeichnung}</span>
                                    {hatPrivatanteil(zeile.schluessel) && <PrivatanteilInfo className="ml-1 align-middle" />}
                                    {zeile.gestreckt && <span className="ml-2 rounded bg-slate-100 px-1.5 py-0.5 text-xs text-slate-700">auf mehrere Jahre verteilt</span>}
                                    {zeile.fehltVermutlich && !(ergebnis.abschreibungFehlt && zeile.schluessel === ABSCHREIBUNG_SCHLUESSEL) && (
                                        <span className="ml-2 inline-flex items-center gap-1 text-xs font-medium text-amber-700">
                                            <HelpCircle aria-hidden="true" className="h-3.5 w-3.5" />
                                            Fehlt hier was?
                                        </span>
                                    )}
                                </td>
                                <td className="py-2 pr-4">
                                    <span className="whitespace-nowrap rounded-full border border-slate-200 bg-slate-50 px-2 py-0.5 text-xs text-slate-700">{QUELLE[zeile.quelle]}</span>
                                    {zeile.betragEigen !== null && (
                                        <div className="mt-1 text-xs text-slate-500">automatisch: {formatEur(zeile.betragAutomatisch)}</div>
                                    )}
                                </td>
                                <td className="py-2 pl-4">
                                    <ZahlFeld
                                        id={betragFeldId(zeile.schluessel)}
                                        className="ml-auto w-fit"
                                        startWert={formatDecimalInput(zeile.betrag)}
                                        beschriftung={`Betrag pro Jahr für ${zeile.bezeichnung}`}
                                        einheit="€"
                                        onUebernehmen={entwurf => uebernehmen(zeile, entwurf)}
                                    />
                                </td>
                                <td className="py-2 pl-4 text-right">
                                    {zeile.betragEigen !== null && (
                                        <Button variant="ghost" size="sm" aria-label={`Automatischen Wert nehmen für ${zeile.bezeichnung}`}
                                            onClick={() => void speichere(() => speichereGemeinkosten(jahr, zeile.schluessel, null))}>
                                            <RotateCcw aria-hidden="true" className="h-4 w-4" />
                                            Automatischen Wert nehmen
                                        </Button>
                                    )}
                                </td>
                            </tr>
                        ))}
                    </tbody>
                    <tfoot>
                        <tr>
                            <td colSpan={2} className="pt-3 text-right font-semibold text-slate-900">Laufende Kosten gesamt</td>
                            <td className={`${ZAHL_ZELLE} pt-3 font-semibold text-slate-900`}>{formatEur(ergebnis.gemeinkostenGesamt)}</td>
                            <td />
                        </tr>
                    </tfoot>
                </table>
            </div>
            {ergebnis.gemeinkostenQuelle === 'BWA' && (
                <p className="text-sm text-slate-500">Zum Vergleich: Belege im Programm {formatEur(ergebnis.belegeVergleichSumme)}</p>
            )}
        </div>
    );
}
