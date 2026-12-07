import { AlertTriangle } from 'lucide-react';

/**
 * Amber Hinweis mit Warnzeichen in Dialogen mit PDF-Spalte (KI-Hinweis, „Jahr hat schon einen Bescheid“).
 * Mit `ansage` liest ein Screenreader den Hinweis vor, sobald er erscheint.
 */
export function WarnHinweis({ text, ansage = false }: { text: string; ansage?: boolean }) {
    return (
        <p role={ansage ? 'status' : undefined} className="flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-900">
            <AlertTriangle aria-hidden className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
            {text}
        </p>
    );
}
