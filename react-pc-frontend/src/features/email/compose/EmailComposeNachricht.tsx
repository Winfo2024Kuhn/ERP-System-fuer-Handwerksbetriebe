import type { RefObject } from 'react';
import { Label } from '../../../components/ui/label';
import { cn } from '../../../lib/utils';
import { KiStilMenue } from '../KiStilMenue';
import { MailFormatLeiste } from '../editor/MailFormatLeiste';
import { MailTextFeld } from '../editor/MailTextFeld';
import { useMailEditor } from '../editor/useMailEditor';
import type { MailDateienAnnehmen } from '../editor/useMailEinfuegen';
import { RueckgaengigKnopf } from '../ki/RueckgaengigKnopf';
import { AntwortSchreiben } from '../ki/AntwortSchreiben';
import { hatZitiertenVerlauf } from '../mailEditorHtml';
import type { Nachricht } from './useNachricht';

interface EmailComposeNachrichtProps {
    inline: boolean;
    editorRef: RefObject<HTMLDivElement | null>;
    nachricht: Nachricht;
    /** Weiterleitung: Die Mail steht zwar im Feld, beantwortet wird sie aber nicht. */
    weiterleitung: boolean;
    /** Eingefügte oder ins Feld gezogene Bilder und Dateien kommen in die Anhänge. */
    onDateien: MailDateienAnnehmen;
}

/**
 * Karte „Nachricht“ des E-Mail-Formulars mit Formatierungsleiste und KI-Knöpfen im Kopf.
 */
export function EmailComposeNachricht({
    inline, editorRef, nachricht, weiterleitung, onDateien,
}: EmailComposeNachrichtProps) {
    const editor = useMailEditor({ editorRef, onDateien });
    // Solange die KI schreibt, ist das Feld gesperrt: Sonst überschriebe sie frisch Getipptes.
    const { kiLaeuft } = nachricht;
    const antworten = nachricht.mitZitat && !weiterleitung;
    const kiKnoepfe = (
        <>
            {antworten && (
                <AntwortSchreiben anfrage={nachricht.antwortAnfrage} onUebernehmen={nachricht.antwortEinsetzen} disabled={kiLaeuft} />
            )}
            <KiStilMenue
                isLoading={kiLaeuft}
                hatVerlauf={() => hatZitiertenVerlauf(nachricht.aktuellesHtml())}
                onWaehlen={(stil) => void nachricht.formuliere(stil)}
            />
        </>
    );
    return (
        <div className={inline ? "rounded-xl border border-slate-200 bg-white shadow-sm overflow-hidden flex flex-col" : "rounded-2xl border border-slate-200 bg-white shadow-sm overflow-hidden flex flex-col min-h-[320px]"}>
            <div className={cn('flex flex-wrap items-center justify-between gap-2 border-b border-slate-200 bg-slate-50', inline ? 'px-3 py-1.5' : 'px-5 py-3 sm:flex-nowrap', antworten && 'sm:flex-wrap')}>
                {/* Der Hinweis darf umbrechen, damit die Leiste auch im schmalen Antwort-Dialog in der Zeile bleibt. */}
                <div className="min-w-0">
                    <div className="flex items-center gap-1">
                        <Label className="text-slate-900">Nachricht</Label>
                        <RueckgaengigKnopf onKlick={nachricht.kiRueckgaengig} disabled={kiLaeuft} schmal={inline && !antworten} />
                    </div>
                    <p className={inline || antworten ? 'hidden' : 'mt-1 text-xs text-slate-500'}>Formulieren, überarbeiten und anschließend direkt versenden.</p>
                </div>
                {/* Beim Antworten stehen zwei KI-Knöpfe da: Sie teilen sich die Zeile mit „Nachricht“, die Leiste kommt darunter. */}
                {antworten && <div className="flex shrink-0 items-center gap-1">{kiKnoepfe}</div>}
                <div className={cn('flex shrink-0 flex-nowrap items-center gap-1', antworten && 'w-full')}>
                    <div inert={kiLaeuft}><MailFormatLeiste editor={editor} /></div>
                    {!antworten && (
                        <>
                            <span aria-hidden="true" className="mx-0.5 h-5 w-px shrink-0 bg-slate-200" />
                            {kiKnoepfe}
                        </>
                    )}
                </div>
            </div>
            <div inert={kiLaeuft} aria-busy={kiLaeuft} className={cn('flex-1 bg-white', inline ? 'p-2' : 'p-4', kiLaeuft && 'opacity-60')}>
                <MailTextFeld
                    editor={editor}
                    ariaLabel="Nachricht"
                    className={`h-full ${inline ? 'min-h-[200px] p-3' : 'min-h-[240px] p-4'} rounded-xl border border-slate-200 overflow-auto focus-within:border-rose-300 [&_p]:min-h-[1.25em] [&_p]:my-0 [&>p+p]:mt-2 [&>div+p]:mt-2 [&>p+div]:mt-2`}
                    onInput={nachricht.beimTippen}
                />
            </div>
        </div>
    );
}
