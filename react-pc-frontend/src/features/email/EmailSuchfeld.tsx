import { useRef, type MouseEvent } from 'react';
import { Globe, Search, X } from 'lucide-react';
import { InfoAbschnitt, InfoButton } from '../../components/ui/info-button';
import { Input } from '../../components/ui/input';
import { SegmentAuswahl } from '../../components/ui/segment-auswahl';
import { cn } from '../../lib/utils';
import type { FolderType } from './emailCenterModel';
import { ordnerName } from './emailOrdner';
import { SUCHE_MAX_ZEICHEN, suchOrdner, suchStatusText, type SuchModus } from './emailSuche';
import type { EmailSuche } from './useEmailSuche';

/** Was der Kopf von der Suche braucht. */
export type KopfSuche = Pick<EmailSuche, 'begriff' | 'setBegriff' | 'modus' | 'setModus' | 'aktiv' | 'laedt' | 'fehler' | 'hatMehr' | 'treffer'>;

/**
 * Lässt den Fokus beim Klick, wo er ist (meist im Suchfeld): Safari fokussiert Knöpfe nicht, die Ortswahl klappte sonst
 * weg, bevor der Klick ankommt. Nur für Elemente in der Zeile selbst, im Info-Fenster bleibt Text markierbar.
 */
const fokusBehalten = (e: MouseEvent<HTMLElement>) => { if (e.currentTarget.contains(e.target as Node)) e.preventDefault(); };

/**
 * Suchfeld über der Mail-Liste. X und Escape leeren die Suche und springen auf den geöffneten Ordner zurück;
 * Escape im schon leeren Feld beendet das Suchen ganz (Lesefilter und „Mehr“ sind wieder da).
 */
export function EmailSuchfeld({ ordner, suche, onBetreten, onVerlassen }: {
    ordner: FolderType; suche: KopfSuche; onBetreten: () => void; onVerlassen: () => void;
}) {
    const feld = useRef<HTMLInputElement>(null);
    const alle = suche.modus === 'alle';
    const leer = !suche.begriff && !alle;
    const Symbol = alle ? Globe : Search;
    const xName = suche.begriff ? 'Suche leeren' : 'Zurück zum Ordner';
    const zuruecksetzen = () => { suche.setBegriff(''); suche.setModus('ordner'); };
    return (
        <div className="relative min-w-0 flex-1">
            <Symbol aria-hidden="true" className={cn('absolute left-2.5 top-1/2 h-4 w-4 -translate-y-1/2', alle ? 'text-rose-500' : 'text-slate-400')} />
            <Input ref={feld} type="search" aria-label="E-Mails durchsuchen" maxLength={SUCHE_MAX_ZEICHEN}
                placeholder={`${alle ? 'Alle Ordner' : ordnerName(ordner)} durchsuchen …`}
                className={cn('h-9 rounded-lg pl-8 placeholder-shown:text-ellipsis transition-colors [&::-webkit-search-cancel-button]:appearance-none',
                    alle ? 'border-rose-200 bg-rose-50/50' : 'bg-slate-50 focus:bg-white',
                    // Platz für das X nur, wenn es da ist: Der Platzhalter braucht ihn in der schmalen Spalte.
                    leer ? 'pr-1.5' : 'pr-8')}
                value={suche.begriff} onChange={e => { onBetreten(); suche.setBegriff(e.target.value); }} onClick={onBetreten}
                onKeyDown={e => {
                    if (e.key !== 'Escape' || e.nativeEvent.isComposing) return;
                    e.preventDefault();
                    if (leer) onVerlassen();
                    else zuruecksetzen();
                }} />
            {!leer && (
                <button type="button" aria-label={xName} title={xName} onClick={() => { onBetreten(); zuruecksetzen(); feld.current?.focus(); }}
                    className="absolute right-1.5 top-1/2 -translate-y-1/2 cursor-pointer rounded p-1 text-slate-500 hover:text-slate-700 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500">
                    <X aria-hidden="true" className="h-4 w-4" />
                </button>
            )}
        </div>
    );
}

function SuchInfo() {
    return <InfoButton titel="So sucht das E-Mail-Center">
        <InfoAbschnitt titel="Was passiert im Hintergrund?">
            <p>Durchsucht werden Absender und Empfänger samt Namen, CC, Betreff, der ganze Text mit dem zitierten Verlauf
                und die Namen der Anhänge. Groß- und Kleinschreibung spielt keine Rolle, Umlaute auch nicht:
                „wurth“, „wuerth“ und „Würth“ finden dasselbe. Auch Wortteile zählen: „gel“ findet „Geländer“.</p>
        </InfoAbschnitt>
        <InfoAbschnitt titel="Was bewirkt das?">
            <p>Bei mehreren Wörtern erscheinen nur Mails, in denen alle Wörter vorkommen, egal an welcher Stelle.
                Die neuesten Treffer stehen oben. „Alle Ordner“ sucht auch im Papierkorb, im Spam und in Gesendet; ein Schild an jeder Mail zeigt, wo sie liegt.
                Entwürfe werden nicht durchsucht.</p>
        </InfoAbschnitt>
    </InfoButton>;
}

/** Zweite Zeile des Kopfs beim Suchen: wo gesucht wird, was die Suche gerade tut und das (i) dazu. */
export function EmailSuchOrt({ ordner, suche }: { ordner: FolderType; suche: KopfSuche }) {
    const { begriff, modus, setModus, aktiv, laedt, fehler, hatMehr, treffer } = suche;
    return (
        <div className="flex min-w-0 flex-1 items-center gap-1" onMouseDown={fokusBehalten}>
            <SegmentAuswahl kompakt beschriftung="Wo suchen" wert={modus} onChange={wert => setModus(wert as SuchModus)} className="min-w-0"
                optionen={[{ wert: 'ordner', text: ordnerName(ordner), kuerzbar: true }, { wert: 'alle', text: 'Alle Ordner' }]} />
            <span role="status" data-testid="such-status" className="ml-auto shrink-0 whitespace-nowrap text-xs tabular-nums text-slate-600">
                {suchStatusText({ begriff, serverSuche: suchOrdner(modus, ordner) !== null, aktiv, laedt, fehler, anzahl: treffer.length, hatMehr })}
            </span>
            <SuchInfo />
        </div>
    );
}
