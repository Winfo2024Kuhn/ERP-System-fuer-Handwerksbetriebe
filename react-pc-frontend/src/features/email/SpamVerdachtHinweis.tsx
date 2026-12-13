import { useId, useState } from 'react';
import { ShieldQuestion } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { HintergrundInfo } from '../../components/ui/info-button';
import type { EmailItem } from './emailCenterModel';
import { EINORDNUNG } from './spamAktionen';
import { VIELLEICHT_SPAM, verdachtGrund } from './spamVerdacht';

/** Die zwei Entscheidungen am Hinweis: in den Spam oder nur den Hinweis weg. */
export type VerdachtEntscheidung = 'spam' | 'verdachtVerwerfen';

interface Props {
    email: Pick<EmailItem, 'spamVerdacht' | 'spamVerdachtGrund'>;
    onEinordnen: (art: VerdachtEntscheidung) => void | Promise<void>;
}

const KNOEPFE: { art: VerdachtEntscheidung; label: string }[] = [
    { art: 'spam', label: 'Ist Spam' },
    { art: 'verdachtVerwerfen', label: 'Kein Spam' },
];

/**
 * Zeile „Vielleicht Spam“ unter dem Kopf einer Mail: Die Spam-Prüfung war unsicher. Der Grund kommt als fertiger
 * Satz vom Server und wird nur als Text gezeigt. „Ist Spam“ läuft wie „Als Spam markieren“, „Kein Spam“ nimmt nur den
 * Hinweis weg (beides über `useSpamAktionen`).
 */
export function SpamVerdachtHinweis({ email, onEinordnen }: Props) {
    const titelId = useId();
    const [laeuft, setLaeuft] = useState(false);
    if (!email.spamVerdacht) return null;
    const grund = verdachtGrund(email);

    const entscheiden = (art: VerdachtEntscheidung) => {
        if (laeuft) return;
        setLaeuft(true);
        // Fehler meldet useSpamAktionen selbst als Toast; hier nur die Sperre wieder lösen.
        void Promise.resolve(onEinordnen(art)).finally(() => setLaeuft(false));
    };

    return (
        <div role="note" aria-labelledby={titelId} aria-busy={laeuft} data-testid="spam-verdacht-hinweis"
            className="flex shrink-0 flex-wrap items-center gap-x-3 gap-y-2 border-b border-amber-200 bg-amber-50 px-4 py-2 text-sm">
            <div className="flex min-w-0 flex-1 items-start gap-2">
                <ShieldQuestion aria-hidden="true" className="mt-0.5 h-4 w-4 shrink-0 text-amber-700" />
                <p className="min-w-0 break-words text-amber-900">
                    <span id={titelId} className="font-semibold">{VIELLEICHT_SPAM}</span>
                    {grund && <>: <span>{grund}</span></>}
                </p>
                <HintergrundInfo titel={VIELLEICHT_SPAM} className="-my-1 shrink-0"
                    hintergrund="Das Programm war sich bei dieser E-Mail nicht sicher. Sie bleibt deshalb im Posteingang, damit nichts Wichtiges verloren geht."
                    wirkung="„Ist Spam“ verschiebt die E-Mail in den Spam-Ordner. „Kein Spam“ entfernt nur den Hinweis. Gelöscht wird in beiden Fällen nichts." />
            </div>
            <div className="flex shrink-0 items-center gap-2">
                {KNOEPFE.map(({ art, label }) => {
                    const Icon = EINORDNUNG[art].icon;
                    return (
                        <Button key={art} type="button" variant="outline" size="sm" disabled={laeuft} onClick={() => entscheiden(art)}
                            className="h-8 gap-1.5 rounded-lg border-amber-300 bg-white text-slate-800 hover:bg-amber-100">
                            <Icon aria-hidden="true" className="h-4 w-4" />{label}
                        </Button>
                    );
                })}
            </div>
        </div>
    );
}
