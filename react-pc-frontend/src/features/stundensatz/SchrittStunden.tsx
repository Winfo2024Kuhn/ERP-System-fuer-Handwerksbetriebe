import { GeschaetztMarke, SchrittKarte, TABELLEN_KOPF, ZAHL_ZELLE, ZahlKopf } from './SchrittKarte';
import { ProduktiveStundenHinweis } from './ProduktiveStundenHinweis';
import { ZahlFeld } from './ZahlFeld';
import { InterneStundenInfo } from './stundensatzInfos';
import { formatStunden, pluralWort } from './stundensatzFormat';
import { formatProzent } from '../../lib/dezimalZahl';
import type { StundenZeile, StundensatzErgebnis } from './stundensatzTypen';
import type { useEinstellungen } from './useEinstellungen';

interface SchrittStundenProps {
    ergebnis: StundensatzErgebnis;
    einstellungen: ReturnType<typeof useEinstellungen>;
}

/** Schritt 3 „Verkaufbare Stunden“: Stunden je Person und Anteil interner Stunden. */
export function SchrittStunden({ ergebnis, einstellungen }: SchrittStundenProps) {
    return (
        <div className="space-y-4">
            <SchrittKarte
                titel="Interne Stunden"
                info={<InterneStundenInfo />}
                beschreibung={ergebnis.modus === 'RUECKWIRKEND'
                    ? `Für ${ergebnis.jahr} zählen die echten Zeitbuchungen auf internen Projekten.`
                    : (
                        <>
                            <span className="block">Werkstatt aufräumen, Angebote schreiben, Fortbildung: Zeit, die kein Kunde bezahlt.</span>
                            <span className="block">Gilt nur für Mitarbeiter ohne genug Zeitbuchungen. Wer schon bucht, bekommt seinen eigenen Anteil.</span>
                        </>
                    )}
                aktionen={(
                    <ZahlFeld
                        startWert={einstellungen.entwuerfe.interne}
                        beschriftung="Interne Stunden in Prozent"
                        einheit="%"
                        onUebernehmen={entwurf => einstellungen.uebernimm({ interne: entwurf })}
                    />
                )}
            />
            <SchrittKarte
                titel="Stunden pro Jahr"
                beschreibung="Sollstunden minus Urlaub, Krankheit, Feiertage und interne Stunden."
                aktionen={<span className="text-lg font-semibold tabular-nums text-slate-900">{formatStunden(ergebnis.verkaeuflicheStundenGesamt)}</span>}
            >
                {ergebnis.stundenzeilen.length === 0
                    ? <p className="rounded-lg border border-dashed border-slate-200 p-4 text-sm text-slate-600">Für {ergebnis.jahr} sind keine Arbeitszeiten hinterlegt.</p>
                    : <StundenTabelle ergebnis={ergebnis} />}
            </SchrittKarte>
        </div>
    );
}

function Wert({ stunden, geschaetzt }: { stunden: number; geschaetzt: boolean }) {
    return (
        <span className={geschaetzt ? 'text-amber-700' : undefined} title={geschaetzt ? 'Geschätzter Wert, bitte prüfen' : undefined}>
            {formatStunden(stunden)}{geschaetzt && <span aria-hidden="true"> ≈</span>}
            {geschaetzt && <span className="sr-only"> (geschätzt)</span>}
        </span>
    );
}

function StundenTabelle({ ergebnis }: { ergebnis: StundensatzErgebnis }) {
    const mitAusgeklammert = ergebnis.stundenzeilen.filter(z => z.ausgeklammerteTage > 0);
    const tage = mitAusgeklammert.reduce((summe, z) => summe + z.ausgeklammerteTage, 0);
    const geschaetzt = ergebnis.stundenzeilen.some(z => z.sollIstDefault || z.urlaubIstDefault || z.krankheitIstDefault || z.interneIstDefault);
    return (
        <div className="space-y-3">
            <div className="overflow-x-auto">
                <table className="w-full text-sm">
                    <thead>
                        <tr className={TABELLEN_KOPF}>
                            <th scope="col" className="py-2 pr-4 font-medium">Mitarbeiter</th>
                            <ZahlKopf>Soll</ZahlKopf>
                            <ZahlKopf>Urlaub</ZahlKopf>
                            <ZahlKopf>Krank</ZahlKopf>
                            <ZahlKopf>Feiertage</ZahlKopf>
                            {mitAusgeklammert.length > 0 && <ZahlKopf>Krankengeld/Wiedereingliederung</ZahlKopf>}
                            <ZahlKopf>Intern</ZahlKopf>
                            <ZahlKopf>Verkaufbar</ZahlKopf>
                        </tr>
                    </thead>
                    <tbody>
                        {ergebnis.stundenzeilen.map(z => <StundenReihe key={z.mitarbeiterId} zeile={z} mitAusgeklammert={mitAusgeklammert.length > 0} />)}
                    </tbody>
                    <tfoot>
                        <tr>
                            <td colSpan={mitAusgeklammert.length > 0 ? 7 : 6} className="pt-3 text-right font-semibold text-slate-900">Verkaufbare Stunden gesamt</td>
                            <td className={`${ZAHL_ZELLE} pt-3 font-semibold text-slate-900`}>{formatStunden(ergebnis.verkaeuflicheStundenGesamt)}</td>
                        </tr>
                    </tfoot>
                </table>
            </div>
            {geschaetzt && <GeschaetztMarke text="Mit ≈ markierte Werte sind geschätzt, bitte prüfen." />}
            {mitAusgeklammert.length > 0 && (
                <p className="text-sm text-slate-600">
                    Bei {mitAusgeklammert.length} {pluralWort(mitAusgeklammert.length, 'Mitarbeiter', 'Mitarbeitern')} sind Krankengeld- und
                    Wiedereingliederungszeiten aus Soll und Lohnkosten herausgerechnet, zusammen {tage} {pluralWort(tage, 'Tag', 'Tage')}.
                </p>
            )}
        </div>
    );
}

function StundenReihe({ zeile: z, mitAusgeklammert }: { zeile: StundenZeile; mitAusgeklammert: boolean }) {
    return (
        <tr className="border-b border-slate-100">
            <td className="py-2 pr-4">
                <span className="font-medium text-slate-900">{z.name}</span>
                {z.keineVerkaufbarenStunden && <div className="text-xs text-slate-500">Büro, keine verkaufbaren Stunden</div>}
                <ProduktiveStundenHinweis zeile={z} />
            </td>
            <td className={ZAHL_ZELLE}><Wert stunden={z.sollstunden} geschaetzt={z.sollIstDefault} /></td>
            <td className={ZAHL_ZELLE}><Wert stunden={z.urlaubsstunden} geschaetzt={z.urlaubIstDefault} /></td>
            <td className={ZAHL_ZELLE}><Wert stunden={z.krankheitsstunden} geschaetzt={z.krankheitIstDefault} /></td>
            <td className={ZAHL_ZELLE}>{formatStunden(z.feiertagsstunden)}</td>
            {mitAusgeklammert && (
                <td className={ZAHL_ZELLE}>{z.ausgeklammerteTage > 0 ? `${z.ausgeklammerteTage} ${pluralWort(z.ausgeklammerteTage, 'Tag', 'Tage')}` : '–'}</td>
            )}
            <td className={ZAHL_ZELLE}>
                <Wert stunden={z.interneStunden} geschaetzt={z.interneIstDefault} />
                <InternHerkunft zeile={z} />
            </td>
            <td className={`${ZAHL_ZELLE} font-medium text-slate-900`}>{formatStunden(z.verkaeuflicheStunden)}</td>
        </tr>
    );
}

/** Kleine Zeile unter den internen Stunden: eigener Anteil aus Zeitbuchungen oder eingestellte Quote. */
function InternHerkunft({ zeile: z }: { zeile: StundenZeile }) {
    if (z.interneQuelle === 'ZEITBUCHUNGEN') {
        return <div className="whitespace-nowrap text-xs text-slate-500">aus Zeitbuchungen: {formatProzent(z.interneAnteilProzent)}</div>;
    }
    if (z.interneQuelle === 'STANDARD') {
        return <div className="whitespace-nowrap text-xs text-amber-700">Standard {formatProzent(z.interneAnteilProzent)}</div>;
    }
    return null;
}
