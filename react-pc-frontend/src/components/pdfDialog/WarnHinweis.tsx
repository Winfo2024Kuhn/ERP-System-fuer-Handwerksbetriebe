import type { ReactNode } from 'react';
import { AlertTriangle } from 'lucide-react';

interface Props {
    text: string;
    /** Screenreader liest den Hinweis vor, sobald er erscheint. */
    ansage?: boolean;
    /** Info-Knopf rechts neben dem Text. */
    info?: ReactNode;
    /** Knopf unter dem Text, mit dem sich das Problem lösen lässt. */
    aktion?: ReactNode;
}

/** Amber Hinweis mit Warnzeichen (KI-Hinweis, „Jahr hat schon einen Bescheid“, „Neu aufteilen“). */
export function WarnHinweis({ text, ansage = false, info, aktion }: Props) {
    return (
        <div className="flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm text-amber-900">
            <AlertTriangle aria-hidden className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
            <div className="min-w-0 flex-1">
                <p role={ansage ? 'status' : undefined}>{text}</p>
                {aktion && <div className="mt-2">{aktion}</div>}
            </div>
            {info}
        </div>
    );
}
