import { forwardRef, useId } from 'react';
import { Mail, X } from 'lucide-react';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { HintergrundInfo } from '../../components/ui/info-button';
import { cn } from '../../lib/utils';

interface Props {
    haupt: string;
    /** Ältere Adressen aus der Zeit vor den Ansprechpartnern; nur noch entfernbar. */
    weitere: string[];
    fehler: string | null;
    onHauptAendern: (haupt: string) => void;
    onHauptVerlassen: () => void;
    onEntfernen: (adresse: string) => void;
}

/**
 * E-Mail-Teil im Dialog „Lieferant bearbeiten“: ein Feld für die Haupt-E-Mail.
 * Personen mit eigener Adresse gehören in den Reiter „Ansprechpartner“.
 */
export const LieferantEmailFelder = forwardRef<HTMLInputElement, Props>(function LieferantEmailFelder(
    { haupt, weitere, fehler, onHauptAendern, onHauptVerlassen, onEntfernen },
    ref,
) {
    const id = useId();
    return (
        <div className="space-y-3 border-t border-slate-100 pt-4">
            <div className="space-y-1.5">
                <div className="flex items-center gap-1">
                    <Label htmlFor={`${id}-haupt`}>Haupt-E-Mail</Label>
                    <HintergrundInfo
                        titel="Haupt-E-Mail"
                        hintergrund="Mails von dieser Adresse, von den Adressen der Ansprechpartner und von anderen Adressen mit derselben Endung (alles nach dem @) ordnet das Programm diesem Lieferanten zu. Bei Endungen wie gmail.com oder gmx.de zählt nur die genaue Adresse."
                        wirkung="Beim Ansprechpartner tippst du nur noch den Teil vor dem @, z. B. „max.mustermann“. Hat der Lieferant mehrere Endungen, wählst du sie rechts daneben aus. Eine neue Endung trägst du einmal über „Andere Adresse eingeben“ ein, danach steht sie zur Auswahl. Änderst du die Haupt-E-Mail später, bleiben die Adressen schon gespeicherter Ansprechpartner, wie sie sind."
                    />
                </div>
                <Input
                    id={`${id}-haupt`}
                    ref={ref}
                    type="email"
                    value={haupt}
                    maxLength={255}
                    placeholder="info@firma.de"
                    onChange={e => onHauptAendern(e.target.value)}
                    onBlur={onHauptVerlassen}
                    aria-invalid={fehler ? true : undefined}
                    aria-describedby={fehler ? `${id}-fehler` : undefined}
                    className={cn(fehler && 'border-red-500 focus:ring-red-500')}
                />
                {fehler && <p id={`${id}-fehler`} className="text-sm text-red-600">{fehler}</p>}
            </div>
            {weitere.length > 0 && (
                <div className="space-y-1.5">
                    <p id={`${id}-weitere`} className="text-sm font-medium text-slate-700">Weitere Adressen</p>
                    <ul aria-labelledby={`${id}-weitere`} className="flex flex-wrap gap-2">
                        {weitere.map(adresse => (
                            <li key={adresse} className="inline-flex min-w-0 max-w-full items-center gap-1 rounded-full border border-slate-200 bg-slate-100 px-2.5 py-0.5 text-sm text-slate-700">
                                <Mail aria-hidden="true" className="h-3 w-3 shrink-0 text-slate-400" />
                                <span className="truncate">{adresse}</span>
                                <button
                                    type="button"
                                    onClick={() => onEntfernen(adresse)}
                                    aria-label={`${adresse} entfernen`}
                                    title="Adresse entfernen"
                                    className="ml-1 shrink-0 rounded text-slate-400 hover:text-red-600 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500"
                                >
                                    <X aria-hidden="true" className="h-3 w-3" />
                                </button>
                            </li>
                        ))}
                    </ul>
                    <p className="text-xs text-slate-500">
                        Ältere Adressen dieses Lieferanten. Personen mit eigener Adresse trägst du unter „Ansprechpartner“ ein.
                    </p>
                </div>
            )}
        </div>
    );
});
