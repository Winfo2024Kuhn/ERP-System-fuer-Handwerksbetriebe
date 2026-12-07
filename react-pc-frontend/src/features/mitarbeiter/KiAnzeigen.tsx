import { AlertTriangle, Gem, Loader2 } from 'lucide-react';

/** Kennzeichen an einem Feld, das die KI gefüllt hat; verschwindet, sobald der Nutzer es ändert. */
export function KiVorschlagMarke() {
    return (
        <p className="mt-1 flex items-center gap-1 text-xs font-medium text-rose-700">
            <Gem aria-hidden className="h-3.5 w-3.5" />
            Vorschlag der KI. Bitte prüfen.
        </p>
    );
}

/** „KI liest die PDF …“, solange die KI die abgelegte PDF ausliest. */
export function KiLiestAnzeige() {
    return (
        <p role="status" className="flex items-center gap-2 text-sm text-slate-700">
            <Loader2 aria-hidden className="h-4 w-4 text-rose-600 motion-safe:animate-spin" />
            KI liest die PDF …
        </p>
    );
}

/** Hinweis der KI oder Fehler beim Auslesen, amber mit Warnzeichen. */
export function KiHinweis({ text }: { text: string }) {
    return (
        <p className="flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-900">
            <AlertTriangle aria-hidden className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
            {text}
        </p>
    );
}
