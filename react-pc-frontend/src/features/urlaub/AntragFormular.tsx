import { useId, useState } from 'react';
import { CircleAlert, Loader2, Send } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { DatePicker } from '../../components/ui/datepicker';
import { HintergrundInfo } from '../../components/ui/info-button';
import { Label } from '../../components/ui/label';
import { SegmentAuswahl } from '../../components/ui/segment-auswahl';
import { useToast } from '../../components/ui/toast';
import { fehlerText } from '../../lib/apiFehler';
import { cn } from '../../lib/utils';
import { stelleAntrag, type AntragEingabe, type AntragTyp, type MeinAntrag } from './meinUrlaubApi';
import { kostenSatz, sperrGrund, TYPEN } from './urlaubsTexte';
import { useUrlaubsVorschau } from './useUrlaubsVorschau';

const LEER: AntragEingabe = { typ: 'URLAUB', von: '', bis: '', bemerkung: '' };
const MAX_BEMERKUNG = 2000;

/** Urlaub und andere Abwesenheiten beantragen. Was der Zeitraum kostet, steht da, bevor man abschickt. */
export function AntragFormular({ stand, onGestellt }: { stand: number; onGestellt: (antrag: MeinAntrag) => void }) {
    const toast = useToast();
    const titelId = useId();
    const bemerkungId = useId();
    const [eingabe, setEingabe] = useState(LEER);
    const [schickt, setSchickt] = useState(false);
    const [fehler, setFehler] = useState('');
    const { vorschau, rechnet } = useUrlaubsVorschau(eingabe, stand);
    const grund = sperrGrund(eingabe, vorschau);
    const aendere = (teil: Partial<AntragEingabe>) => { setEingabe((alt) => ({ ...alt, ...teil })); setFehler(''); };

    const absenden = async () => {
        setSchickt(true);
        setFehler('');
        try {
            const antrag = await stelleAntrag(eingabe);
            setEingabe(LEER);
            toast.success(antrag.status === 'GENEHMIGT' ? 'Antrag gestellt und gleich genehmigt.' : 'Antrag gestellt. Du bekommst Bescheid, sobald ein Admin entschieden hat.');
            onGestellt(antrag);
        } catch (err) {
            const text = fehlerText(err, 'Der Antrag konnte nicht gestellt werden.');
            setFehler(text);
            toast.error(text);
        } finally {
            setSchickt(false);
        }
    };

    return (
        <Card role="region" aria-labelledby={titelId} className="p-6">
            <div className="flex items-center gap-1.5">
                <h2 id={titelId} className="text-lg font-semibold text-slate-900">Neuer Antrag</h2>
                <HintergrundInfo titel="Neuer Antrag"
                    hintergrund="Der Antrag geht an die Admins. Sie genehmigen ihn oder lehnen ihn ab. Die Entscheidung siehst du hier und in der Glocke."
                    wirkung="Erst mit der Genehmigung stehen die Tage im Kalender. Solange der Antrag offen ist, kannst du ihn selbst zurückziehen. Ist er genehmigt, muss ein Admin zustimmen." />
            </div>
            <form className="mt-4" onSubmit={(e) => { e.preventDefault(); if (!grund) void absenden(); }}>
                <fieldset disabled={schickt} className="min-w-0 space-y-4">
                    <SegmentAuswahl beschriftung="Art" optionen={TYPEN} wert={eingabe.typ} onChange={(typ) => aendere({ typ: typ as AntragTyp })} />
                    <div>
                        <div className="grid max-w-xl gap-4 sm:grid-cols-2">
                            <div>
                                <Label htmlFor="urlaub-von">Von <Pflicht /></Label>
                                <DatePicker id="urlaub-von" aria-label="Von" placeholder="Erster Tag" value={eingabe.von} onChange={(von) => aendere({ von })} />
                            </div>
                            <div>
                                <Label htmlFor="urlaub-bis">Bis <Pflicht /></Label>
                                <DatePicker id="urlaub-bis" aria-label="Bis" placeholder="Letzter Tag" value={eingabe.bis} min={eingabe.von || undefined} onChange={(bis) => aendere({ bis })}
                                    error={eingabe.von && eingabe.bis && eingabe.bis < eingabe.von ? grund : undefined} />
                            </div>
                        </div>
                        <p aria-live="polite" className={cn('mt-2 flex min-h-6 items-center gap-1.5', vorschau && !vorschau.reicht ? 'font-medium text-red-700' : 'text-slate-900')}>
                            {rechnet && <span className="flex items-center gap-1.5 text-sm text-slate-600"><Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" />Urlaubstage werden berechnet …</span>}
                            {vorschau && <>{!vorschau.reicht && <CircleAlert aria-hidden="true" className="h-4 w-4 shrink-0" />}{kostenSatz(vorschau)}</>}
                            {!rechnet && !vorschau && <span className="text-sm text-slate-600">Der letzte Tag zählt mit.</span>}
                        </p>
                    </div>
                    <div className="max-w-xl">
                        <Label htmlFor={bemerkungId}>Bemerkung (freiwillig)</Label>
                        <textarea id={bemerkungId} rows={2} maxLength={MAX_BEMERKUNG} value={eingabe.bemerkung} onChange={(e) => aendere({ bemerkung: e.target.value })}
                            placeholder="z. B. Vertretung macht Erika Musterfrau"
                            className="block w-full rounded border border-slate-200 px-3 py-2 text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-rose-500" />
                    </div>
                    {fehler && <p role="alert" className="flex items-start gap-1.5 text-sm text-red-700"><CircleAlert aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />{fehler}</p>}
                    <div className="flex flex-wrap items-center gap-3">
                        <Button type="submit" className="px-5 py-2.5" disabled={schickt || !!grund} title={grund}>
                            {schickt ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" /> : <Send aria-hidden="true" className="h-4 w-4" />} Antrag stellen
                        </Button>
                        {grund && <span className="text-sm text-slate-600">{grund}</span>}
                    </div>
                </fieldset>
            </form>
        </Card>
    );
}

const Pflicht = () => <span aria-hidden="true" className="text-rose-600">*</span>;
