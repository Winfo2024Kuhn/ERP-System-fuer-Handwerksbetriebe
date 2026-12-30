import { Info } from 'lucide-react';
import { STUNDENART_TEXT } from '../../../../../features/monatsabschluss/datevRegeln';
import { Select } from '../../../../ui/select-custom';
import { AuswahlKarten } from '../../../../ui/auswahl-karten';
import { StundenartInfo } from '../ZeiterfassungInfos';
import { DatevAbschnitt, NummerFeld, type DatevTeilProps } from './DatevFelder';

/** DATEV-Nummern des Betriebs und welche Stunden als „Arbeit“ übergeben werden. */
export function DatevZugang({ config, speichert, onChange }: DatevTeilProps) {
    const sollImSpiel = config.stundenart === 'SOLL' || config.personalnummern.some((p) => p.stundenart === 'SOLL');
    return (
        <div className="space-y-5">
            <DatevAbschnitt titel="DATEV-Zugang" erklaerung="Diese Nummern stehen auf den Unterlagen deines Steuerbüros.">
                <div className="grid gap-4 md:grid-cols-3">
                    <div>
                        <p className="mb-1.5 block text-sm text-slate-800">Zielprogramm</p>
                        <Select aria-label="Zielprogramm" value={config.ziel} options={[{ value: 'LODAS', label: 'DATEV LODAS' }]}
                            disabled={speichert} onChange={(ziel) => onChange({ ...config, ziel })} />
                    </div>
                    <NummerFeld label="Beraternummer" hinweis="4 bis 7 Ziffern" value={config.beraterNr ?? ''}
                        onChange={(beraterNr) => onChange({ ...config, beraterNr })} />
                    <NummerFeld label="Mandantennummer" hinweis="1 bis 5 Ziffern" value={config.mandantenNr ?? ''}
                        onChange={(mandantenNr) => onChange({ ...config, mandantenNr })} />
                </div>
            </DatevAbschnitt>

            <DatevAbschnitt titel="Welche Stunden gehen als „Arbeit“ ans Steuerbüro?" info={<StundenartInfo />}
                erklaerung="Gilt für den ganzen Betrieb. Einzelne Mitarbeiter kannst du unter „Mitarbeiter“ abweichend einstellen.">
                <AuswahlKarten
                    beschriftung="Stunden ans Steuerbüro für den Betrieb"
                    wert={config.stundenart}
                    onChange={(stundenart) => onChange({ ...config, stundenart })}
                    optionen={[
                        { wert: 'SOLL', titel: STUNDENART_TEXT.SOLL.lang, zusatz: 'Standard', text: 'Monats-Soll laut Arbeitszeitkonto, abzüglich Urlaub, Krankheit und Feiertage, unabhängig davon, wie lange tatsächlich gearbeitet wurde.' },
                        { wert: 'IST', titel: STUNDENART_TEXT.IST.lang, text: 'Die tatsächlich gearbeiteten Stunden aus der Zeiterfassung.' },
                    ]}
                />
                {sollImSpiel && (
                    <div role="note" className="mt-3 flex items-start gap-3 rounded-lg border border-slate-200 bg-slate-50 p-3 text-sm text-slate-700">
                        <Info aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-rose-600" />
                        <p className="max-w-[90ch]">
                            Bei Soll-Stunden gilt: Monats-Soll minus Urlaub, Krankheit, Feiertage usw. ergibt die
                            Stunden für „Arbeit“. Urlaub, Krankheit und Feiertage gehen mit ihrer eigenen Lohnart
                            raus. Zusammen ergibt das genau das Soll, nichts wird doppelt gezählt. Steht eine Art
                            auf „Nicht exportieren“, fehlen ihre Stunden in der Datei.
                        </p>
                    </div>
                )}
            </DatevAbschnitt>
        </div>
    );
}
