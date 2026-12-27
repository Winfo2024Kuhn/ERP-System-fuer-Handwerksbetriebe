import { useId, type ReactNode } from 'react';
import { CalendarCheck, CalendarDays, Check, Loader2, MessageCircle, Plane, type LucideIcon } from 'lucide-react';
import { WarnHinweis } from '../../components/pdfDialog/WarnHinweis';
import { Button } from '../../components/ui/button';
import { HintergrundInfo } from '../../components/ui/info-button';
import { Schrittleiste } from '../../components/ui/schrittleiste';
import { formatDatum, heuteIso } from '../../lib/datum';
import { cn } from '../../lib/utils';
import { naechsterSchritt, schritteFuer } from './ablauf';
import type { Krankmeldung, UrlaubInKrankheit } from './krankmeldung';

interface Props {
    meldung: Krankmeldung;
    beschaeftigt: boolean;
    onUmstellen: () => void;
    onBeenden: () => void;
    onUrlaubZurueckgeben: () => void;
    onGespraechAngeboten: () => void;
}

/** Wo die lange Krankheit steht und was jetzt dran ist: fünf Schritte, ein Kasten, höchstens ein Hauptknopf. */
export function AblaufAnzeige({ meldung, beschaeftigt, onUmstellen, onBeenden, onUrlaubZurueckgeben, onGespraechAngeboten }: Props) {
    const titelId = useId();
    const heute = heuteIso();
    const schritte = schritteFuer(meldung, heute);
    const jetzt = naechsterSchritt(meldung, heute);
    const { urlaubInKrankheit, attestBestaetigtAm, bemFaellig, bemAngebotenAm, hinweise } = meldung;
    if (schritte.length === 0) return null;

    return (
        <div className="mt-4 flex flex-col gap-3">
            <Schrittleiste schritte={schritte} beschriftung="Ablauf der langen Krankheit" handyUntereinander />
            {jetzt && (
                <section
                    aria-labelledby={titelId}
                    className={cn('flex flex-col gap-3 rounded-lg border p-3 md:flex-row md:items-center md:justify-between', jetzt.dringend ? 'border-amber-200 bg-amber-50' : 'border-slate-200 bg-slate-50')}
                >
                    <div className="min-w-0">
                        <h4 id={titelId} className={cn('text-sm font-semibold', jetzt.dringend ? 'text-amber-900' : 'text-slate-900')}>Jetzt dran</h4>
                        <p className={cn('text-sm', jetzt.dringend ? 'text-amber-900' : 'text-slate-700')}>{jetzt.satz}</p>
                    </div>
                    <div className="flex shrink-0 flex-col gap-2 sm:flex-row-reverse sm:justify-end">
                        {jetzt.knopf === 'umstellen' && (
                            <Button size="sm" onClick={onUmstellen} disabled={beschaeftigt}>
                                {beschaeftigt && <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" />}
                                Auf Krankengeld umstellen
                            </Button>
                        )}
                        <Button size="sm" variant={jetzt.knopf === 'zurueck' ? 'default' : 'outline'} onClick={onBeenden} disabled={beschaeftigt}>
                            Wieder voll im Einsatz
                        </Button>
                    </div>
                </section>
            )}
            {jetzt && (
                <ul className="flex flex-col gap-2 text-sm text-slate-700">
                    {urlaubInKrankheit && (
                        <Punkt
                            symbol={Plane}
                            text={urlaubsSatz(urlaubInKrankheit)}
                            info={<HintergrundInfo
                                titel="Urlaub in der Krankheit"
                                hintergrund="Die Urlaubstage werden zu Krankheitstagen. Kommt in dieser Krankheit noch mehr Urlaub, wird er auch zurückgegeben."
                                wirkung="Der Resturlaub steigt wieder. Das gilt nur mit Attest (§ 9 Bundesurlaubsgesetz)."
                            />}
                            knopf={<Button size="sm" variant="outline" onClick={onUrlaubZurueckgeben} disabled={beschaeftigt}>Attest liegt vor, Urlaub zurückgeben</Button>}
                        />
                    )}
                    {bemFaellig && (
                        <Punkt
                            symbol={MessageCircle}
                            text="Seit über sechs Wochen krank. Biete ein Gespräch zur Rückkehr an."
                            info={<HintergrundInfo
                                titel="Gespräch zur Rückkehr"
                                hintergrund="Der Klick merkt sich nur das heutige Datum. Es geht keine Nachricht raus."
                                wirkung="Die Erinnerung in der Glocke verschwindet. Wer in einem Jahr über sechs Wochen krank ist, muss dieses Gespräch angeboten bekommen (§ 167 SGB IX)."
                            />}
                            knopf={<Button size="sm" variant="outline" onClick={onGespraechAngeboten} disabled={beschaeftigt}>Gespräch angeboten</Button>}
                        />
                    )}
                    {attestBestaetigtAm && <Punkt symbol={CalendarCheck} text={`Attest bestätigt am ${formatDatum(attestBestaetigtAm)}. Urlaub in dieser Krankheit wird zurückgegeben.`} />}
                    {bemAngebotenAm && <Punkt symbol={Check} text={`Gespräch angeboten am ${formatDatum(bemAngebotenAm)}.`} />}
                    <Punkt
                        symbol={CalendarDays}
                        text={meldung.krankheitstageBis ? `Krankheitstage eingetragen bis ${formatDatum(meldung.krankheitstageBis)}.` : 'Die Krankheitstage trägt das Programm selbst ein.'}
                        info={<HintergrundInfo
                            titel="Krankheitstage"
                            hintergrund="Das Programm trägt jeden Arbeitstag bis heute als Krankheitstag ein, solange die lange Krankheit läuft. Ganze Feiertage, freie Tage und abgeschlossene Monate lässt es aus. Tage mit einer anderen Abwesenheit, etwa Urlaub, bleiben, wie sie sind."
                            wirkung="An diesen Tagen entstehen keine Minusstunden, und niemand muss sie von Hand eintragen. Während der Wiedereingliederung wird normal gestempelt."
                        />}
                    />
                </ul>
            )}
            {hinweise.map((hinweis) => <WarnHinweis key={hinweis} text={hinweis} />)}
        </div>
    );
}

function urlaubsSatz({ tage, von, bis }: UrlaubInKrankheit): string {
    const zeitraum = von === bis ? formatDatum(von) : `${formatDatum(von)} bis ${formatDatum(bis)}`;
    return `${tage.toLocaleString('de-DE')} ${tage === 1 ? 'Urlaubstag liegt' : 'Urlaubstage liegen'} in der Krankheit (${zeitraum}).`;
}

function Punkt({ symbol: Symbol, text, info, knopf }: { symbol: LucideIcon; text: string; info?: ReactNode; knopf?: ReactNode }) {
    return (
        <li className="flex flex-col gap-2 md:flex-row md:items-center md:justify-between">
            <span className="flex min-w-0 items-start gap-2">
                <Symbol aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" />
                <span className="min-w-0">{text}</span>
                {info}
            </span>
            {knopf}
        </li>
    );
}
