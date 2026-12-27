import { AlertTriangle, Ban, Calendar, Check, Clock, FileText, Loader2, User, X } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { InfoAbschnitt, InfoButton } from '../../components/ui/info-button';
import { StatusChip } from '../../components/ui/status-chip';
import type { Resturlaub } from '../../hooks/useResturlaubJeAntrag';
import { formatUrlaubstage, formatUrlaubstageMitEinheit, vorjahresHinweis } from '../../lib/urlaubstage';
import { AntragArtChip } from './AntragArtChip';
import { AntragStatusChip } from './AntragStatusChip';
import type { Urlaubsantrag } from './genehmigenApi';
import { zeitraumText } from './urlaubsTexte';

interface AntragKarteProps {
    antrag: Urlaubsantrag;
    /** Nur bei offenen Urlaubsanträgen, zum ersten Urlaubstag. */
    resturlaub?: Resturlaub;
    /** Hinweise auf eine laufende Krankmeldung im selben Zeitraum. */
    hinweise: string[];
    laeuft: boolean;
    onGenehmigen: () => void;
    onAblehnen: () => void;
    onStornieren: () => void;
}

/** Ein Antrag in der Admin-Ansicht: wer, wann, was dafür wichtig ist, und die Entscheidung direkt daran. */
export function AntragKarte({ antrag, resturlaub, hinweise, laeuft, onGenehmigen, onAblehnen, onStornieren }: AntragKarteProps) {
    const { jahresUrlaub, status, bemerkung } = antrag;
    const offen = status === 'OFFEN';
    const vorjahr = offen && resturlaub ? vorjahresHinweis(resturlaub) : null;
    return (
        <Card data-antrag-id={antrag.id} className="flex flex-col justify-between gap-4 border-slate-200 p-4 transition-shadow md:flex-row">
            <div className="flex min-w-0 items-start gap-4">
                <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full bg-slate-100 text-slate-600"><User aria-hidden="true" className="h-5 w-5" /></span>
                <div className="min-w-0">
                    <AntragArtChip typ={antrag.typ} />
                    <h3 className="mt-1 text-lg font-bold text-slate-900">{antrag.mitarbeiterName}</h3>
                    <p className="mt-1 flex flex-wrap items-center gap-x-4 gap-y-1 text-sm text-slate-600">
                        <span className="flex items-center gap-1 tabular-nums"><Calendar aria-hidden="true" className="h-4 w-4" />{zeitraumText(antrag)}</span>
                        {!!jahresUrlaub && <span>Jahresurlaub: {formatUrlaubstage(jahresUrlaub)} Tage</span>}
                    </p>
                    {offen && resturlaub && (
                        <p className="mt-1 text-sm text-slate-600">
                            Resturlaub zum Urlaubsbeginn: <span className="font-medium text-slate-900">{formatUrlaubstageMitEinheit(resturlaub.verbleibend)}</span>
                            {vorjahr && <span className="text-slate-500"> ({vorjahr})</span>}
                        </p>
                    )}
                    {bemerkung && <Bemerkung text={bemerkung} />}
                </div>
            </div>
            <div className="flex flex-wrap items-center gap-4 md:shrink-0 md:flex-nowrap">
                <div className="flex flex-col items-end gap-1.5">
                    <AntragStatusChip status={status} />
                    {antrag.rueckzugBeantragt && <StatusChip art="achtung" symbol={Clock}>Zurückziehen beantragt</StatusChip>}
                </div>
                {(offen || status === 'GENEHMIGT') && (
                    <div className="flex min-w-0 flex-col items-start gap-2 md:items-end">
                        {offen && hinweise.length > 0 && (
                            <div className="flex max-w-sm items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-800">
                                <AlertTriangle aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />
                                <div>{hinweise.map((warnung) => <p key={warnung}>{warnung}</p>)}</div>
                            </div>
                        )}
                        <div className="flex flex-wrap items-center gap-2 md:flex-nowrap">
                            <Button onClick={onStornieren} variant="outline" className="border-rose-300 text-rose-700 hover:bg-rose-50" size="sm" disabled={laeuft}>
                                {laeuft ? <Loader2 className="mr-1 h-4 w-4 motion-safe:animate-spin" aria-hidden="true" /> : <Ban className="mr-1 h-4 w-4" aria-hidden="true" />}
                                Stornieren
                            </Button>
                            <StornierenInfo />
                            {offen && (
                                <>
                                    <span aria-hidden="true" className="mx-1 hidden h-6 w-px bg-slate-200 md:block" />
                                    <Button onClick={onAblehnen} variant="outline" className="border-rose-300 text-rose-700 hover:bg-rose-50" size="sm" disabled={laeuft}>
                                        <X className="mr-1 h-4 w-4" aria-hidden="true" /> Ablehnen
                                    </Button>
                                    <Button onClick={onGenehmigen} className="bg-rose-600 text-white hover:bg-rose-700" size="sm" disabled={laeuft}>
                                        <Check className="mr-1 h-4 w-4" aria-hidden="true" /> Genehmigen
                                    </Button>
                                </>
                            )}
                        </div>
                    </div>
                )}
            </div>
        </Card>
    );
}

/** Was der Mitarbeiter zum Antrag geschrieben hat. */
export function Bemerkung({ text }: { text: string }) {
    return <p className="mt-2 flex gap-2 rounded bg-slate-50 p-2 text-sm text-slate-700 [overflow-wrap:anywhere]"><FileText aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" />{text}</p>;
}

function StornierenInfo() {
    return (
        <InfoButton titel="Stornieren">
            <InfoAbschnitt titel="Was passiert im Hintergrund?">
                <p>Der Antrag bekommt den Stand „Storniert“. Alle Tage, die dieser Antrag im Kalender eingetragen hat, werden gelöscht. Bei Urlaub steigt der Resturlaub des Mitarbeiters entsprechend.</p>
            </InfoAbschnitt>
            <InfoAbschnitt titel="Was bewirkt das?">
                <p>Der Mitarbeiter bekommt eine Nachricht aufs Handy und findet sie in der Glocke der App. Den Antrag sieht er unter „Storniert“ und kann neu beantragen. Liegt ein Tag in einem bereits abgeschlossenen Monat, geht das Storno nicht. Setz dann zuerst den Monatsabschluss zurück.</p>
            </InfoAbschnitt>
        </InfoButton>
    );
}
