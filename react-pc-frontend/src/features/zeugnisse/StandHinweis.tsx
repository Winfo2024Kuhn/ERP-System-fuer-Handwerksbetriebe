import type { ReactNode } from 'react';
import { AlertCircle, Info, Loader2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { offeneSeitenText, vonAmText } from './zeugnisTexte';
import type { Zeugnis } from './zeugnisTypen';

function Achtung({ titel, children }: { titel: string; children?: ReactNode }) {
    return (
        <div role="note" className="flex gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-900">
            <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
            <div className="min-w-0 flex-1">
                <p className="font-medium">{titel}</p>
                {children}
            </div>
        </div>
    );
}

function naechsterSchritt(aufteilbar: boolean, material: boolean): string {
    if (aufteilbar && material) return 'Du kannst es von Hand aufteilen und das Material eintragen.';
    if (material) return 'Du kannst das Material von Hand eintragen.';
    return 'Es bleibt als ganze Datei erhalten.';
}

interface Props {
    zeugnis: Zeugnis;
    wartetNichtMehr: boolean;
    /** Der Nutzer darf dieses Zeugnis gerade ändern. */
    darf: boolean;
    /** Knöpfe für den nächsten Schritt, wenn das Zeugnis nicht gelesen wurde. */
    aktionen: ReactNode;
    onNeuLaden: () => void;
}

/** Wie weit das Programm mit dem Zeugnis ist und was jetzt zu tun ist. */
export function StandHinweis({ zeugnis, wartetNichtMehr, darf, aktionen, onNeuLaden }: Props) {
    const offen = offeneSeitenText(zeugnis.offeneSeiten);
    if (zeugnis.stand === 'WIRD_GELESEN') {
        return (
            <div role="status" className="flex items-center gap-3 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-sm text-slate-700">
                {!wartetNichtMehr && <Loader2 className="h-4 w-4 shrink-0 motion-safe:animate-spin" aria-hidden="true" />}
                <span className="flex-1">{wartetNichtMehr ? 'Das Lesen dauert länger als sonst.' : 'Das Zeugnis wird gerade gelesen …'}</span>
                {wartetNichtMehr && <Button type="button" variant="outline" size="sm" onClick={onNeuLaden}>Neu laden</Button>}
            </div>
        );
    }
    const kiUnsicher = !zeugnis.vonHand && zeugnis.teile.some(t => t.unsicher);
    return (
        <>
            {/* Sind nur Seiten offen, sagt das der Hinweis darunter schon. */}
            {zeugnis.stand === 'PRUEFEN' && (kiUnsicher || !offen) && (
                <Achtung titel={kiUnsicher ? 'Bitte sieh kurz nach, ob die Seiten stimmen.' : 'Bitte prüf die Aufteilung.'}>
                    {kiUnsicher && <p>Die KI-Hilfe war sich bei der Aufteilung nicht sicher.</p>}
                </Achtung>
            )}
            {zeugnis.stand === 'NICHT_GELESEN' && (
                <Achtung titel="Das Zeugnis konnte nicht gelesen werden.">
                    <p>{naechsterSchritt(darf && zeugnis.aufteilbar, darf && zeugnis.teile.length > 0)}</p>
                    {aktionen && <div className="mt-2 flex flex-wrap gap-2">{aktionen}</div>}
                </Achtung>
            )}
            {offen && (
                <p className="flex gap-2 text-sm text-slate-700">
                    <Info className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" aria-hidden="true" />
                    {offen}
                </p>
            )}
            {zeugnis.vonHand && <p className="text-xs text-slate-500">{['Von Hand aufgeteilt', vonAmText(zeugnis.bearbeitetVon, zeugnis.bearbeitetAm)].filter(Boolean).join(', ')}</p>}
        </>
    );
}
