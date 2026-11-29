import { SchrittKarte, TABELLEN_KOPF, ZAHL_ZELLE, ZahlKopf } from './SchrittKarte';
import { ZahlFeld } from './ZahlFeld';
import { rechenweg } from './rechenweg';
import { WagnisInfo } from './stundensatzInfos';
import { formatEur } from '../../lib/dezimalZahl';
import type { StundensatzErgebnis } from './stundensatzTypen';
import type { useEinstellungen } from './useEinstellungen';

interface SchrittGewinnProps {
    ergebnis: StundensatzErgebnis;
    einstellungen: ReturnType<typeof useEinstellungen>;
}

/** Schritt 4 „Gewinn & Wagnis“: Prozent auf die Selbstkosten und Auf-/Abschlag je Abteilung. */
export function SchrittGewinn({ ergebnis, einstellungen }: SchrittGewinnProps) {
    const { entwuerfe, uebernimm } = einstellungen;
    const weg = rechenweg(ergebnis);
    return (
        <div className="space-y-4">
            <SchrittKarte titel="Gewinn und Wagnis" beschreibung="Beides kommt als Prozent auf die Selbstkosten pro Stunde.">
                <div className="grid gap-6 sm:grid-cols-2">
                    <div>
                        <div className="mb-1.5 text-sm text-slate-800">Gewinn</div>
                        <ZahlFeld startWert={entwuerfe.gewinn} beschriftung="Gewinn in Prozent" einheit="%" onUebernehmen={e => uebernimm({ gewinn: e })} />
                        <p className="mt-1 text-sm text-slate-600">= {formatEur(weg.gewinn)} pro Stunde</p>
                    </div>
                    <div>
                        <div className="mb-1.5 flex items-center gap-1 text-sm text-slate-800">Wagnis <WagnisInfo /></div>
                        <ZahlFeld startWert={entwuerfe.wagnis} beschriftung="Wagnis in Prozent" einheit="%" onUebernehmen={e => uebernimm({ wagnis: e })} />
                        <p className="mt-1 text-sm text-slate-600">= {formatEur(weg.wagnis)} pro Stunde</p>
                    </div>
                </div>
            </SchrittKarte>
            <SchrittKarte
                titel="Auf- oder Abschlag je Abteilung"
                beschreibung="Zum Beispiel mehr für Montage auf der Baustelle, weniger für einfache Werkstattarbeit. Abschlag mit Minus."
            >
                {weg.abteilungen.length === 0 ? (
                    <p className="text-sm text-slate-500">Es sind keine Abteilungen angelegt.</p>
                ) : (
                    <table className="w-full text-sm">
                        <thead>
                            <tr className={TABELLEN_KOPF}>
                                <th scope="col" className="py-2 pr-4 font-medium">Abteilung</th>
                                <ZahlKopf>Auf- oder Abschlag</ZahlKopf>
                                <ZahlKopf>Satz pro Stunde</ZahlKopf>
                            </tr>
                        </thead>
                        <tbody>
                            {weg.abteilungen.map(a => (
                                <tr key={a.abteilungId} className="border-b border-slate-100">
                                    <td className="py-2 pr-4 font-medium text-slate-900">{a.name}</td>
                                    <td className="py-2 pl-4">
                                        <ZahlFeld
                                            className="ml-auto w-fit"
                                            startWert={entwuerfe.aufschlaege[a.abteilungId] ?? '0'}
                                            beschriftung={`Auf- oder Abschlag für ${a.name} in Euro`}
                                            einheit="€"
                                            onUebernehmen={e => uebernimm({ aufschlag: { abteilungId: a.abteilungId, entwurf: e } })}
                                        />
                                    </td>
                                    <td className={`${ZAHL_ZELLE} font-medium ${a.endsatz <= 0 ? 'text-red-600' : 'text-slate-900'}`}>{formatEur(a.endsatz)}</td>
                                </tr>
                            ))}
                        </tbody>
                    </table>
                )}
            </SchrittKarte>
        </div>
    );
}
