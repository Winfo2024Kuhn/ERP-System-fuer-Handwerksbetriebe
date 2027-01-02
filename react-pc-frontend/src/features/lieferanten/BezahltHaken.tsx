import { HintergrundInfo } from '../../components/ui/info-button';
import { zahlungsartLabel } from '../../lib/zahlungsart';

interface BezahltHakenProps {
    bezahlt: boolean;
    onChange: (bezahlt: boolean) => void;
    disabled?: boolean;
    /** Gespeicherter Stand: Das Programm hat die Rechnung beim Eingang als bezahlt erkannt. */
    automatischErkannt?: boolean;
    /** Gespeicherte Zahlungsart, für den Hinweis „Beim Eingang als bezahlt markiert (Zahlungsart: …)“. */
    zahlungsart?: string | null;
    /** Eigene Erklärung, solange die Rechnung noch nicht gespeichert ist. */
    info?: { hintergrund: string; wirkung: string };
}

const HINTERGRUND =
    'Ist der Haken gesetzt, steht die Rechnung nicht in den Offenen Posten. Bei Lieferanten mit „Vorauskasse“ und bei Rechnungen, auf denen Lastschrift, Kreditkarte, PayPal o. Ä. steht, setzt das Programm den Haken beim Eingang automatisch.';
const WIRKUNG =
    'Nimmst du den Haken raus und speicherst, erscheint die Rechnung wieder in den Offenen Posten. Auch ein erneutes Auslesen setzt ihn nicht wieder. Schaltest du „Vorauskasse“ beim Lieferanten ab, ändert das nur neue Rechnungen, bereits eingegangene bleiben, wie sie sind.';

/** Haken „Bereits bezahlt“ einer Lieferantenrechnung samt Erklärung und Hinweis auf automatische Erkennung. */
export function BezahltHaken({ bezahlt, onChange, disabled, automatischErkannt, zahlungsart, info = { hintergrund: HINTERGRUND, wirkung: WIRKUNG } }: BezahltHakenProps) {
    const art = zahlungsartLabel(zahlungsart);
    return (
        <div className="space-y-1">
            <div className="flex items-center gap-2">
                <label className="flex cursor-pointer items-center gap-2 text-sm font-medium max-lg:min-h-11">
                    <input
                        type="checkbox"
                        checked={bezahlt}
                        onChange={(e) => onChange(e.target.checked)}
                        className="h-4 w-4 rounded border-slate-300 text-rose-600 focus:ring-rose-500"
                        disabled={disabled}
                    />
                    <span className={bezahlt ? 'text-rose-700' : 'text-slate-700'}>Bereits bezahlt</span>
                </label>
                <HintergrundInfo titel="Bereits bezahlt" {...info} />
            </div>
            {bezahlt && automatischErkannt && (
                <p className="pl-6 text-xs text-slate-500">
                    {art ? `Beim Eingang als bezahlt markiert (Zahlungsart: ${art})` : 'Beim Eingang als bezahlt markiert'}
                </p>
            )}
        </div>
    );
}
