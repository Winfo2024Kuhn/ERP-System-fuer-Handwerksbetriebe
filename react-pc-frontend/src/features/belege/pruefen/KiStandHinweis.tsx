import { Loader2 } from 'lucide-react';
import type { Beleg } from '../../../types';
import { useKiFunktionAktiv } from '../../ki/useKiAktiv';
import { kiLiest } from '../belegName';

/** Über den Angaben: Die KI liest noch, konnte nicht lesen oder ist aus. Fertig gelesen steht hier nichts. */
export function KiStandHinweis({ beleg }: { beleg: Beleg }) {
    const kiAktiv = useKiFunktionAktiv('DOKUMENT_ANALYSE');
    const liest = kiLiest(beleg);
    if (!liest && beleg.kiAnalyseStatus !== 'FAILED') return null;
    if (!kiAktiv) return <p className="rounded-lg bg-slate-100 p-3 text-sm text-slate-700">Die KI ist aus. Trag die Angaben selbst ein.</p>;
    if (liest) {
        return (
            <p role="status" className="flex items-center gap-2 rounded-lg bg-slate-100 p-3 text-sm text-slate-700">
                <Loader2 className="h-4 w-4 motion-safe:animate-spin" aria-hidden="true" />Die KI liest den Beleg noch. Die Angaben erscheinen gleich von selbst.
            </p>
        );
    }
    return <p className="rounded-lg border border-amber-200 bg-amber-50 p-3 text-sm text-amber-900">Die KI konnte den Beleg nicht lesen. Trag die Angaben selbst ein.</p>;
}
