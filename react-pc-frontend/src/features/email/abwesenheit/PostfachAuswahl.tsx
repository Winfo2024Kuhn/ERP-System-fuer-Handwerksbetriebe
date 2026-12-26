import { HintergrundInfo } from '../../../components/ui/info-button';
import { SegmentAuswahl } from '../../../components/ui/segment-auswahl';
import type { Postfach } from './abwesenheitApi';
import type { AbwesenheitEntwurf } from './abwesenheitEntwurf';

interface PostfachAuswahlProps {
    entwurf: AbwesenheitEntwurf;
    alleErlaubt: boolean;
    postfaecher: Postfach[];
    onChange: (teil: Partial<AbwesenheitEntwurf>) => void;
}

/** Wer beim Firmenurlaub antwortet: alle Postfächer (nur Admins) oder einzelne allgemeine. */
export function PostfachAuswahl({ entwurf, alleErlaubt, postfaecher, onChange }: PostfachAuswahlProps) {
    const waehle = (id: number, an: boolean) =>
        onChange({ postfachIds: an ? [...entwurf.postfachIds, id] : entwurf.postfachIds.filter((p) => p !== id) });
    return (
        <div className="space-y-3">
            {alleErlaubt && (
                <div className="flex items-center gap-1.5">
                    <SegmentAuswahl beschriftung="Postfächer" wert={entwurf.allePostfaecher ? 'alle' : 'bestimmte'} onChange={(wert) => onChange({ allePostfaecher: wert === 'alle' })}
                        optionen={[{ wert: 'alle', text: 'Alle Postfächer' }, { wert: 'bestimmte', text: 'Nur bestimmte' }]} />
                    <HintergrundInfo titel="Alle Postfächer"
                        hintergrund="Alle Postfächer im Betrieb antworten in diesem Zeitraum mit dieser Nachricht, auch die der Benutzer und später neu angelegte."
                        wirkung="Hat jemand für dieselben Tage eine eigene Abwesenheit eingestellt, geht die eigene Nachricht vor." />
                </div>
            )}
            {!entwurf.allePostfaecher && (
                <fieldset>
                    <legend className="sr-only">Postfächer auswählen</legend>
                    {postfaecher.length === 0 ? <p className="text-sm text-slate-700">Es gibt kein allgemeines Postfach, das automatisch antwortet.</p> : (
                        <ul className="max-h-60 divide-y divide-slate-200 overflow-auto rounded-lg border border-slate-200">
                            {postfaecher.map((p) => (
                                <li key={p.id}>
                                    <label className="flex min-h-11 cursor-pointer items-center gap-3 px-3 py-2 text-sm transition-colors hover:bg-slate-50">
                                        <input type="checkbox" checked={entwurf.postfachIds.includes(p.id)} onChange={(e) => waehle(p.id, e.target.checked)}
                                            className="h-4 w-4 rounded border-slate-300 accent-rose-600 focus-visible:ring-2 focus-visible:ring-rose-500" />
                                        <span className="min-w-0 [overflow-wrap:anywhere]"><span className="font-medium text-slate-900">{p.emailAdresse}</span> <span className="text-slate-600">{p.anzeigename}</span></span>
                                    </label>
                                </li>
                            ))}
                        </ul>
                    )}
                    {entwurf.altOhnePostfach && entwurf.postfachIds.length === 0 && <p className="mt-2 text-sm text-slate-600">Ohne Auswahl antwortet wie bisher das Standard-Konto.</p>}
                </fieldset>
            )}
        </div>
    );
}
