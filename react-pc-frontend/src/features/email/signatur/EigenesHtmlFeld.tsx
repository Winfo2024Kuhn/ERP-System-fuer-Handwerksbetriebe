import { useId, useLayoutEffect, useRef, useState } from 'react';
import { FileUp, Loader2, Wand } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { useConfirm } from '../../../components/ui/confirm-dialog';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { Label } from '../../../components/ui/label';
import { Select } from '../../../components/ui/select-custom';
import { useToast } from '../../../components/ui/toast';
import { useDateiAblage } from '../../../hooks/useDateiAblage';
import { fehlerText } from '../../../lib/apiFehler';
import { cn } from '../../../lib/utils';
import { fuegePlatzhalterEin, leseHtmlDatei, PLATZHALTER_GRUPPEN } from './eigenesHtml';
import { htmlAusAufbau, pruefeHtml } from './signaturApi';
import { AUFBAUTEN, type AufbauId, type SignaturDaten } from './signaturDaten';
import { Achtung } from '../gemeinsam/FormularTeile';
import type { useHtmlHinweise } from './useHtmlHinweise';

export type HtmlLaden = 'datei' | 'aufbau' | null;

interface EigenesHtmlFeldProps {
    daten: SignaturDaten;
    /** Zuletzt gewählter fertiger Aufbau, als Vorschlag für den Ausgangspunkt. */
    letzterAufbau: AufbauId;
    /** Etwas anderes ändert gerade den Entwurf (KI, Laden, Speichern). */
    gesperrt: boolean;
    /** Was gerade geladen wird; liegt im `AufbauBereich`, damit auch Kacheln und KI solange warten. */
    laden: HtmlLaden;
    onLaden: (laden: HtmlLaden) => void;
    pruefung: ReturnType<typeof useHtmlHinweise>;
    onChange: (html: string) => void;
}

/** Eigenes HTML: hochladen, aus einem fertigen Aufbau laden oder selbst schreiben. */
export function EigenesHtmlFeld({ daten, letzterAufbau, gesperrt, laden, onLaden, pruefung, onChange }: EigenesHtmlFeldProps) {
    const id = useId();
    const toast = useToast();
    const confirm = useConfirm();
    const textRef = useRef<HTMLTextAreaElement>(null);
    const dateiRef = useRef<HTMLInputElement>(null);
    /** Schreibmarke nach dem Einsetzen; React setzt sie beim neuen Wert sonst ans Ende. */
    const marke = useRef<number | null>(null);
    const [ausgangspunkt, setAusgangspunkt] = useState(letzterAufbau);
    const html = daten.eigenesHtml;

    useLayoutEffect(() => {
        if (marke.current === null) return;
        textRef.current?.focus();
        textRef.current?.setSelectionRange(marke.current, marke.current);
        marke.current = null;
    }, [html]);

    const darfErsetzen = async () => !html.trim() || confirm({
        title: 'Eigenes HTML ersetzen?', message: 'Dein bisheriges HTML in diesem Entwurf geht dabei verloren.',
        confirmLabel: 'Ersetzen', cancelLabel: 'Abbrechen', variant: 'warning', standardFokus: 'abbrechen',
    });

    const ladeDatei = async (datei: File) => {
        onLaden('datei');
        try {
            const text = await leseHtmlDatei(datei);
            if (!await darfErsetzen()) return;
            const ergebnis = await pruefeHtml(text);
            pruefung.merke(ergebnis);
            onChange(ergebnis.html);
            toast.success(`${datei.name} ist im Entwurf. Prüfe die Vorschau und speichere dann.`);
        } catch (err) {
            toast.error(fehlerText(err, 'Die Datei konnte nicht gelesen werden.'));
        } finally {
            onLaden(null);
        }
    };

    const ladeAufbau = async () => {
        onLaden('aufbau');
        try {
            if (!await darfErsetzen()) return;
            onChange(await htmlAusAufbau({ ...daten, vorlage: ausgangspunkt }));
        } catch (err) {
            toast.error(fehlerText(err, 'Der Aufbau konnte nicht als HTML geladen werden.'));
        } finally {
            onLaden(null);
        }
    };

    const setzeEin = (name: string) => {
        const feld = textRef.current;
        const neu = fuegePlatzhalterEin(html, feld?.selectionStart ?? html.length, feld?.selectionEnd ?? html.length, name);
        marke.current = neu.marke;
        onChange(neu.html);
    };

    const { drueber } = useDateiAblage({ aktiv: true, gesperrt, nimmt: (typ) => !typ.startsWith('image/'), onDatei: (datei) => void ladeDatei(datei) });

    return (
        <div className="mt-4 space-y-4 rounded-lg border border-slate-200 bg-slate-50 p-4">
            <div className="flex items-center gap-1.5">
                <h5 className="text-sm font-semibold text-slate-900">Eigenes HTML</h5>
                <HintergrundInfo titel="Eigenes HTML"
                    hintergrund="Das Programm setzt an den Platzhaltern die Angaben jedes Mitarbeiters ein. Skripte und andere unsichere Teile entfernt es vorher."
                    wirkung="Fehlt eine Angabe, bleibt die Stelle leer oder die Zeile fällt weg. Prüfe die Vorschau, denn nicht jedes Mailprogramm zeigt jedes HTML gleich an." />
            </div>

            <div className="grid gap-3 xl:grid-cols-2">
                <div className={cn('flex flex-col items-start gap-2 rounded-lg border-2 border-dashed bg-white p-3 transition-colors', drueber ? 'border-rose-400 bg-rose-50' : 'border-slate-300')}>
                    <p className="text-sm text-slate-700">{drueber ? 'Datei jetzt loslassen' : 'HTML-Datei hierher ziehen oder auswählen'}</p>
                    <input ref={dateiRef} type="file" accept=".html,.htm,text/html" className="sr-only" tabIndex={-1} aria-label="HTML-Datei auswählen"
                        onChange={(e) => {
                            const datei = e.target.files?.[0];
                            e.target.value = '';
                            if (datei) void ladeDatei(datei);
                        }} />
                    <Button type="button" variant="outline" size="sm" disabled={gesperrt} onClick={() => dateiRef.current?.click()}>
                        {laden === 'datei' ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" /> : <FileUp aria-hidden="true" className="h-4 w-4" />}
                        Datei auswählen
                    </Button>
                </div>
                <div className="flex flex-col items-start gap-2 rounded-lg border border-slate-200 bg-white p-3">
                    <Label htmlFor={`${id}-start`}>Oder mit einem fertigen Aufbau anfangen</Label>
                    <div className="flex w-full flex-wrap gap-2">
                        <Select id={`${id}-start`} aria-label="Fertiger Aufbau" className="min-w-[11rem] flex-1" value={ausgangspunkt} disabled={gesperrt}
                            options={AUFBAUTEN.map((a) => ({ value: a.id, label: a.titel }))} onChange={(v) => setAusgangspunkt(v as AufbauId)} />
                        <Button type="button" variant="outline" size="sm" disabled={gesperrt} onClick={() => void ladeAufbau()} aria-label="Aufbau als HTML laden">
                            {laden === 'aufbau' ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" /> : <Wand aria-hidden="true" className="h-4 w-4" />}
                            Als HTML laden
                        </Button>
                    </div>
                </div>
            </div>

            <div className="space-y-1">
                <Label htmlFor={`${id}-html`}>HTML der Signatur</Label>
                <textarea ref={textRef} id={`${id}-html`} value={html} disabled={gesperrt} spellCheck={false} rows={10}
                    aria-invalid={pruefung.fehler ? true : undefined} aria-describedby={`${id}-hinweise`}
                    placeholder={'z. B. <p><b>{{NAME}}</b><br>{{FIRMA}}</p>'} onChange={(e) => onChange(e.target.value)}
                    className="w-full resize-y rounded border border-slate-200 bg-white px-3 py-2 font-mono text-xs leading-relaxed text-slate-900 focus:outline-none focus:ring-2 focus:ring-rose-500 disabled:opacity-60" />
            </div>
            <div id={`${id}-hinweise`} role="status" aria-label="Hinweise zum HTML">
                {pruefung.fehler && <p className="text-sm font-medium text-red-700">{pruefung.fehler}</p>}
                {pruefung.hinweise.length > 0 && (
                    <Achtung><ul className="space-y-1">{pruefung.hinweise.map((h) => <li key={h}>{h}</li>)}</ul></Achtung>
                )}
            </div>

            <div className="space-y-2">
                <p className="text-sm text-slate-700">
                    Platzhalter anklicken, dann steht er im HTML. <code className="text-xs">{'{{NAME}}'}</code> wird durch den Namen des Mitarbeiters ersetzt.
                </p>
                {PLATZHALTER_GRUPPEN.map((gruppe) => (
                    <div key={gruppe.titel} role="group" aria-label={`Platzhalter ${gruppe.titel}`} className="grid items-start gap-1.5 xl:grid-cols-[7rem_minmax(0,1fr)]">
                        <span className="text-xs leading-7 text-slate-600">{gruppe.titel}</span>
                        <div className="flex flex-wrap gap-1.5">
                        {gruppe.platzhalter.map((p) => (
                            <button key={p.name} type="button" disabled={gesperrt} title={`{{${p.name}}}`} aria-label={`${p.text}: {{${p.name}}} einfügen`}
                                onMouseDown={(e) => e.preventDefault()} onClick={() => setzeEin(p.name)}
                                className="rounded-md border border-rose-200 bg-white px-2 py-1 text-xs font-medium text-rose-700 transition-colors hover:bg-rose-50 focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 disabled:opacity-50">
                                {p.text}
                            </button>
                        ))}
                        </div>
                    </div>
                ))}
                <p className="text-xs text-slate-600">
                    Soll eine Zeile wegfallen, wenn die Angabe fehlt? Schreib <code>data-wenn="MOBIL"</code> in ihr Element.
                </p>
            </div>
        </div>
    );
}
