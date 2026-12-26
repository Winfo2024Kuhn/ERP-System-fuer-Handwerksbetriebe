import { useEffect, useId, useRef, useState, type ReactNode } from 'react';
import { CalendarCheck, CircleAlert, Info } from 'lucide-react';
import { KartenFuss } from '../../../components/themen/KartenFuss';
import { Button } from '../../../components/ui/button';
import { Card } from '../../../components/ui/card';
import { DatePicker } from '../../../components/ui/datepicker';
import { Label } from '../../../components/ui/label';
import { Schalter } from '../../../components/ui/schalter';
import { useToast } from '../../../components/ui/toast';
import { fehlerText } from '../../../lib/apiFehler';
import { heuteIso } from '../../../lib/datum';
import { MailNachrichtFeld } from '../editor/MailNachrichtFeld';
import { Abschnitt, Achtung } from '../gemeinsam/FormularTeile';
import { FormularMitVorschau } from '../gemeinsam/FormularMitVorschau';
import type { Abwesenheit } from './abwesenheitApi';
import { pruefeEntwurf, type AbwesenheitEntwurf } from './abwesenheitEntwurf';
import { dauerText, type Wer } from './abwesenheitTexte';
import { AntwortVorschau, type Absender } from './AntwortVorschau';
import { MehrEinstellungen } from './MehrEinstellungen';
import { useNachrichtFeld } from './useNachrichtFeld';
import { useVerlassen } from './useVerlassen';

export interface FormularStart {
    entwurf: AbwesenheitEntwurf;
    /** Woher die Vorbelegung kommt, z. B. aus dem genehmigten Urlaub. */
    herkunft?: string;
}

interface AbwesenheitFormularProps {
    /** Überschrift, z. B. „Neue Abwesenheit“. */
    titel: string;
    start: FormularStart;
    wer: Wer;
    andere?: Abwesenheit[];
    absender: (entwurf: AbwesenheitEntwurf) => Absender;
    signaturHtml: string | null;
    /** Nur Betrieb: Auswahl der Postfächer, direkt nach dem Zeitraum. */
    postfachWahl?: (entwurf: AbwesenheitEntwurf, onChange: (teil: Partial<AbwesenheitEntwurf>) => void) => ReactNode;
    onSpeichern: (entwurf: AbwesenheitEntwurf) => Promise<void>;
    onSchliessen: () => void;
}

const frage = (wer: Wer) => {
    if (wer.art === 'du') return 'Wann bist du weg?';
    return wer.art === 'betrieb' ? 'Wann habt ihr zu?' : `Wann ist ${wer.name} weg?`;
};

/** Neue oder bestehende Abwesenheit in der Reihenfolge, in der man denkt: wann, was, speichern. Alles andere ist vorbelegt. */
export function AbwesenheitFormular({ titel, start, wer, andere, absender, signaturHtml, postfachWahl, onSpeichern, onSchliessen }: AbwesenheitFormularProps) {
    const toast = useToast();
    const verlassen = useVerlassen();
    const titelId = useId();
    const vonId = useId();
    const bisId = useId();
    const [entwurf, setEntwurf] = useState(start.entwurf);
    const [speichert, setSpeichert] = useState(false);
    const [serverFehler, setServerFehler] = useState('');
    const neu = start.entwurf.id === null;
    const fehler = pruefeEntwurf(entwurf, { heute: heuteIso(), andere, betrieb: wer.art === 'betrieb' });

    const aendere = (teil: Partial<AbwesenheitEntwurf>) => {
        setEntwurf((alt) => ({ ...alt, ...teil }));
        setServerFehler('');
    };
    const aendereRef = useRef(aendere);
    useEffect(() => { aendereRef.current = aendere; });
    const [meldeNachricht] = useState(() => (nachricht: string) => aendereRef.current({ nachricht }));
    const feld = useNachrichtFeld(start.entwurf.nachricht, meldeNachricht);

    // Gleich loslegen: Der Cursor steht auf dem ersten Feld, das noch fehlt.
    useEffect(() => { document.getElementById(vonId)?.focus({ preventScroll: true }); }, [vonId]);

    const speichern = async () => {
        setSpeichert(true);
        setServerFehler('');
        try {
            await onSpeichern(entwurf);
        } catch (err) {
            const text = fehlerText(err, 'Abwesenheit konnte nicht gespeichert werden.');
            setServerFehler(text);
            toast.error(text);
            setSpeichert(false);
        }
    };

    return (
        <FormularMitVorschau vorschauUnten vorschau={<AntwortVorschau absender={absender(entwurf)} antwort={entwurf} signaturHtml={signaturHtml} />}>
            <Card role="region" aria-labelledby={titelId}>
                <div className="px-6 pt-4"><h3 id={titelId} className="text-lg font-semibold text-slate-900">{titel}</h3></div>
                <fieldset disabled={speichert} className="min-w-0 px-6 pb-5 pt-3">
                    {start.herkunft && (
                        <p className="mb-4 flex items-start gap-2 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-sm text-slate-800">
                            <CalendarCheck aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />{start.herkunft}
                        </p>
                    )}
                    {!start.entwurf.aktiv && (
                        <Achtung className="mb-4">
                            <p>{entwurf.aktiv ? 'Wird beim Speichern eingeschaltet.' : 'Diese Abwesenheit ist ausgeschaltet. So geht keine Antwort raus.'}</p>
                            <Schalter beschriftung="Automatisch antworten" an={entwurf.aktiv} onChange={(aktiv) => aendere({ aktiv })} />
                        </Achtung>
                    )}
                    <Abschnitt titel={frage(wer)}>
                        <div className="grid gap-4 sm:grid-cols-2">
                            <div>
                                <Label htmlFor={vonId}>Von <Pflicht /></Label>
                                <DatePicker id={vonId} aria-label="Von" placeholder="Erster Tag" value={entwurf.von} onChange={(von) => aendere({ von })} />
                            </div>
                            <div>
                                <Label htmlFor={bisId}>Bis <Pflicht /></Label>
                                <DatePicker id={bisId} aria-label="Bis" placeholder="Letzter Tag" value={entwurf.bis} min={entwurf.von || undefined} onChange={(bis) => aendere({ bis })} error={fehler.bis} />
                            </div>
                        </div>
                        <p aria-live="polite" className="mt-2 min-h-5 text-sm text-slate-700">{fehler.bis ? '' : dauerText(entwurf.von, entwurf.bis, wer) ?? 'Der letzte Tag zählt mit.'}</p>
                    </Abschnitt>
                    {postfachWahl && (
                        <Abschnitt titel="Welche Postfächer antworten?">{postfachWahl(entwurf, aendere)}{fehler.postfaecher && <FeldFehler text={fehler.postfaecher} />}</Abschnitt>
                    )}
                    <Abschnitt titel="Was sollen die Leute lesen?">
                        <p className="mb-2 flex items-start gap-1.5 text-sm text-slate-600">
                            <Info aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />Schreib keinen Grund wie Krankheit hinein. Die Nachricht geht an alle, die {wer.art === 'person' ? `${wer.name} schreiben` : wer.art === 'betrieb' ? 'euch schreiben' : 'dir schreiben'}.
                        </p>
                        <MailNachrichtFeld editorRef={feld.editorRef} ariaLabel="Nachricht" className="min-h-[160px] max-h-[420px] text-sm [&_p]:my-2" onInput={feld.onInput} onAuswahl={feld.onAuswahl} />
                        {fehler.nachricht && <FeldFehler text={fehler.nachricht} />}
                    </Abschnitt>
                    <MehrEinstellungen entwurf={entwurf} wer={wer} signaturVorhanden={!!signaturHtml} onChange={aendere} onDatumEinfuegen={feld.fuegeEin} />
                    {serverFehler && <div className="mt-4"><FeldFehler text={serverFehler} /></div>}
                </fieldset>
                <KartenFuss
                    geaendert={JSON.stringify(entwurf) !== JSON.stringify(start.entwurf)}
                    speichert={speichert}
                    onSpeichern={() => void speichern()}
                    speicherbar={neu}
                    gesperrt={fehler.offen}
                    status={neu ? fehler.offen ?? 'Noch nicht gespeichert' : undefined}
                    was="der Abwesenheit"
                    weitere={<Button type="button" variant="ghost" disabled={speichert} onClick={() => verlassen(onSchliessen)}>Abbrechen</Button>}
                />
            </Card>
        </FormularMitVorschau>
    );
}

const Pflicht = () => <span aria-hidden="true" className="text-rose-600">*</span>;

function FeldFehler({ text }: { text: string }) {
    return <p role="alert" className="mt-1.5 flex items-start gap-1.5 text-sm text-red-700"><CircleAlert aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0" />{text}</p>;
}
