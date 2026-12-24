import { Link } from 'react-router-dom';
import { AlertTriangle, Wrench } from 'lucide-react';
import { behebenZiel } from './datenLuecken';
import { GeschaetztMarke, HINWEIS_KNOPF, SchrittKarte, TABELLEN_KOPF, ZAHL_ZELLE, ZahlKopf } from './SchrittKarte';
import { LohnHerkunftInfo } from './stundensatzInfos';
import { lohnQuelleText } from './stundensatzFormat';
import { formatEur } from '../../lib/dezimalZahl';
import { bgSatzZeile, type BgSatzInfo } from '../../lib/bgSatz';
import { NIE_GESCHAETZTE_LOHN_QUELLEN, type DatenLuecke, type StundensatzErgebnis } from './stundensatzTypen';
import { firmaPfad } from '../firma/firmaThemen';

/** Schritt 1 „Meine Leute“: Lohnkosten je Person und fehlende Daten. */
export function SchrittLeute({ ergebnis }: { ergebnis: StundensatzErgebnis }) {
    return (
        <div className="space-y-4">
            {ergebnis.datenLuecken.length > 0 && <DatenLueckenHinweis luecken={ergebnis.datenLuecken} jahr={ergebnis.jahr} />}
            <SchrittKarte
                titel="Lohnkosten pro Jahr"
                beschreibung="Brutto, Arbeitgeber-Anteil zur Sozialversicherung, Berufsgenossenschaft und Sachbezüge je Person."
                aktionen={<span className="text-lg font-semibold tabular-nums text-slate-900">{formatEur(ergebnis.lohnsummeGesamt)}</span>}
            >
                {ergebnis.lohnzeilen.length === 0
                    ? <p className="rounded-lg border border-dashed border-slate-200 p-4 text-sm text-slate-600">Für {ergebnis.jahr} sind keine Mitarbeiter hinterlegt.</p>
                    : <LohnTabelle ergebnis={ergebnis} />}
                {ergebnis.bgSatz && <BgSatzHinweis satz={ergebnis.bgSatz} />}
            </SchrittKarte>
        </div>
    );
}

function LohnTabelle({ ergebnis }: { ergebnis: StundensatzErgebnis }) {
    return (
        <div className="overflow-x-auto">
            <table className="w-full text-sm">
                <thead>
                    <tr className={TABELLEN_KOPF}>
                        <th scope="col" className="py-2 pr-4 font-medium">Mitarbeiter</th>
                        <th scope="col" className="py-2 pr-4 font-medium">
                            <span className="inline-flex items-center gap-1">Woher <LohnHerkunftInfo /></span>
                        </th>
                        <ZahlKopf>Brutto im Jahr</ZahlKopf>
                        <ZahlKopf>Sozialversicherung</ZahlKopf>
                        <ZahlKopf>BG</ZahlKopf>
                        <ZahlKopf>Sachbezug</ZahlKopf>
                        <ZahlKopf>Kosten im Jahr</ZahlKopf>
                    </tr>
                </thead>
                <tbody>
                    {ergebnis.lohnzeilen.map(z => (
                        <tr key={z.mitarbeiterId} className="border-b border-slate-100 align-top">
                            <td className="whitespace-nowrap py-2 pr-4">
                                <span className="font-medium text-slate-900">{z.name}</span>
                                {z.istGeschaeftsfuehrer && <span className="ml-2 rounded bg-slate-100 px-1.5 py-0.5 text-xs text-slate-700">Chef</span>}
                                <div className="text-xs text-slate-500">{z.beschaeftigungsart}</div>
                            </td>
                            <td className="py-2 pr-4 text-slate-700">
                                {lohnQuelleText(z.quelle, z.lohnabrechnungenMonate)}
                                {z.bruttoIstDefault && !NIE_GESCHAETZTE_LOHN_QUELLEN.includes(z.quelle) && <div><GeschaetztMarke /></div>}
                            </td>
                            <td className={ZAHL_ZELLE}>{formatEur(z.bruttoJahr)}</td>
                            <td className={`${ZAHL_ZELLE} text-slate-600`}>{formatEur(z.agAnteilSv)}</td>
                            <td className={`${ZAHL_ZELLE} text-slate-600`}>{formatEur(z.bgBeitrag)}</td>
                            <td className={`${ZAHL_ZELLE} text-slate-600`}>{formatEur(z.geldwerterVorteilJahr)}</td>
                            <td className={`${ZAHL_ZELLE} font-medium text-slate-900`}>{formatEur(z.gesamtkosten)}</td>
                        </tr>
                    ))}
                </tbody>
                <tfoot>
                    <tr>
                        <td colSpan={6} className="pt-3 text-right font-semibold text-slate-900">Lohnkosten gesamt</td>
                        <td className={`${ZAHL_ZELLE} pt-3 font-semibold text-slate-900`}>{formatEur(ergebnis.lohnsummeGesamt)}</td>
                    </tr>
                </tfoot>
            </table>
        </div>
    );
}

/** „BG-Satz 2,14 % aus Ihrem Bescheid für 2025 · ändern“ unter der Tabelle (Spalte „BG“). */
function BgSatzHinweis({ satz }: { satz: BgSatzInfo }) {
    return (
        <p className="mt-3 text-sm text-slate-600">
            {bgSatzZeile(satz)}
            {' · '}
            <Link to={firmaPfad('unfallversicherung', 'gewerk')} aria-label="BG-Satz bearbeiten"
                className="font-medium text-rose-700 underline-offset-2 hover:underline focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 rounded">
                bearbeiten
            </Link>
        </p>
    );
}

function DatenLueckenHinweis({ luecken, jahr }: { luecken: DatenLuecke[]; jahr: number }) {
    return (
        <div role="status" className="rounded-lg border border-amber-200 bg-amber-50 p-4">
            <p className="flex items-center gap-2 text-sm font-semibold text-amber-900">
                <AlertTriangle aria-hidden="true" className="h-4 w-4" />
                Für {jahr} fehlen Daten. Der Stundensatz ist deshalb nur eine Schätzung.
            </p>
            <ul className="mt-3 space-y-2">
                {luecken.map((luecke, i) => {
                    const ziel = behebenZiel(luecke, jahr);
                    return (
                        <li key={`${luecke.mitarbeiterId}-${i}`} className="flex flex-wrap items-center justify-between gap-2 text-sm text-amber-900">
                            <span><span className="font-medium">{luecke.mitarbeiterName}:</span> {luecke.problem}</span>
                            {ziel && (
                                <Link
                                    to={ziel.pfad}
                                    className={HINWEIS_KNOPF}
                                >
                                    <Wrench aria-hidden="true" className="h-4 w-4" />
                                    Beheben: {ziel.text}
                                </Link>
                            )}
                        </li>
                    );
                })}
            </ul>
        </div>
    );
}
