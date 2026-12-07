import { DecimalInput } from '../../../components/ui/decimal-input';
import { Label } from '../../../components/ui/label';

export const EIGENER_SATZ_NAME = 'Eigener Satz, solange kein Bescheid vorliegt';

/** Eigener BG-Satz (`bgSatzOverride`) in Prozent; gespeichert mit „Speichern“ der Firma. Nur, solange kein Bescheid eingetragen ist. */
export function EigenerSatzFeld({ wert, onAendern, standard }: { wert: string; onAendern: (wert: string) => void; standard: string | null }) {
    return (
        <div>
            <Label htmlFor="bg-eigener-satz">{EIGENER_SATZ_NAME}</Label>
            <div className="flex items-center gap-2">
                <DecimalInput id="bg-eigener-satz" aria-label={EIGENER_SATZ_NAME} min={0} max={100} value={wert} onChange={onAendern}
                    placeholder={standard ? `Standard ${standard}` : 'optional'} aria-describedby="bg-eigener-satz-hinweis" />
                <span className="text-sm text-slate-600">%</span>
            </div>
            <p id="bg-eigener-satz-hinweis" className="mt-1 text-xs text-slate-600">Leer lassen, um den Standard des Gewerks zu nutzen.</p>
        </div>
    );
}
