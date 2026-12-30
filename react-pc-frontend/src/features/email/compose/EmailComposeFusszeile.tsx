import { useId } from 'react';
import { Loader2, Send } from 'lucide-react';
import { Button } from '../../../components/ui/button';

interface EmailComposeFusszeileProps {
    /** Text links, z. B. „Entwurf gespeichert“. */
    entwurfHinweis: string;
    /** Speichern ist gescheitert: „Erneut speichern“ anbieten. */
    entwurfFehler: boolean;
    onErneutSpeichern: () => void;
    /** Beschriftung des Sekundärknopfs, z. B. „Schließen“ oder „Zurück zum Verlauf“. */
    zurueckText: string;
    /** Entwurf wird vor dem Verlassen gesichert. */
    speichert: boolean;
    zurueckGesperrt: boolean;
    onZurueck: () => void;
    sendet: boolean;
    sendenGesperrt: boolean;
    /** Warum der Sendeknopf gesperrt ist; steht sichtbar unter dem Entwurfsstatus. */
    sendenHinweis?: string;
    onSenden: () => void;
}

/** Fußleiste des E-Mail-Formulars – immer sichtbar, damit „E-Mail senden“ nie verdeckt wird. */
export function EmailComposeFusszeile(props: EmailComposeFusszeileProps) {
    const { entwurfHinweis, entwurfFehler, onErneutSpeichern, zurueckText, speichert, zurueckGesperrt, onZurueck } = props;
    const { sendet, sendenGesperrt, sendenHinweis, onSenden } = props;
    const grundId = useId();
    // „Wird gesendet…“ und „Wird gespeichert…“ stehen schon auf den Knöpfen.
    const grund = sendenGesperrt && !sendet && !speichert ? sendenHinweis : undefined;
    return (
        <div className="px-4 py-3 border-t border-slate-200 bg-slate-50 flex flex-wrap items-center justify-between gap-2 flex-shrink-0 relative z-10">
            {/* Zwei Zeilen text-xs sind niedriger als die Knöpfe: Die Leiste springt nicht, wenn der Grund kommt oder geht. */}
            <div className="min-w-0 flex-1 basis-48 text-xs">
                <p role="status" className={entwurfFehler ? 'text-rose-700' : 'text-slate-500'}>
                    {entwurfHinweis}
                    {entwurfFehler && <button type="button" className="ml-2 underline" onClick={onErneutSpeichern}>Erneut speichern</button>}
                </p>
                {grund && <p id={grundId} className="font-medium text-slate-700">{grund}</p>}
            </div>
            <div className="flex gap-3">
                <Button variant="outline" onClick={onZurueck} disabled={zurueckGesperrt}>
                    {speichert ? 'Wird gespeichert…' : zurueckText}
                </Button>
                <Button
                    onClick={onSenden}
                    disabled={sendenGesperrt}
                    aria-describedby={grund ? grundId : undefined}
                    className="bg-rose-600 hover:bg-rose-700 text-white"
                >
                    {sendet
                        ? <Loader2 aria-hidden="true" className="w-4 h-4 motion-safe:animate-spin mr-2" />
                        : <Send aria-hidden="true" className="w-4 h-4 mr-2" />}
                    {sendet ? 'Wird gesendet…' : 'E-Mail senden'}
                </Button>
            </div>
        </div>
    );
}
