import { cn } from '../../lib/utils';

/**
 * Abschnitt „Umwandeln in:“ im Aktionsmenü der Anfrage-Dokumente (Angebot, Nachtrag, AB).
 * Hängt schon eine Auftragsbestätigung darunter, wird dort abgerechnet: Der Eintrag bleibt
 * sichtbar, ist gesperrt und erklärt den Weg, statt kommentarlos zu verschwinden.
 */
export function UmwandelnInRechnungEintrag({ gesperrt, onClick }: { gesperrt: boolean; onClick: () => void }) {
    return (
        <>
            <hr className="my-1 border-slate-100" />
            <p className="px-4 py-1 text-xs text-slate-400 font-medium">Umwandeln in:</p>
            <button
                type="button"
                className={cn(
                    'w-full text-left px-4 py-2 text-sm flex flex-col items-start gap-0.5',
                    gesperrt
                        ? 'text-slate-400 cursor-not-allowed'
                        : 'text-slate-700 hover:bg-rose-50 hover:text-rose-700'
                )}
                disabled={gesperrt}
                onClick={onClick}
            >
                <span>→ Rechnung erstellen</span>
                {gesperrt && (
                    <span className="text-xs text-slate-400">
                        Rechnung bitte an der Auftragsbestätigung anlegen
                    </span>
                )}
            </button>
        </>
    );
}
