import { useId } from 'react';
import { Loader2 } from 'lucide-react';
import type { Bauleistung, Steuerart } from '../../../lib/umsatzsteuer';
import { HintergrundInfo } from '../../ui/info-button';
import { Schalter } from '../../ui/schalter';

const NAME = 'Bauleistung an Baubetrieb (§ 13b)';

interface BauleistungSchalterProps {
    /** Aus `bauleistungLage()`; null = kein Schalter. */
    lage: Bauleistung | null;
    /** Das Umstellen läuft gerade (Ladekreis). */
    stelltUm: boolean;
    /** Speichern oder Mailvorbereitung läuft: kurz sperren, ohne Ladekreis. */
    beschaeftigt: boolean;
    onUmstellen: (steuerart: Steuerart) => void;
}

/** Schalter unter der Gesamtsumme im Abschluss; speichert sofort beim Umschalten. */
export function BauleistungSchalter({ lage, stelltUm, beschaeftigt, onUmstellen }: BauleistungSchalterProps) {
    const grundId = useId();
    if (!lage) return null;
    const { aktiv, sperrgrund } = lage;
    return (
        <div className="px-4 pb-4">
            <div className="rounded-lg border border-slate-100 bg-white px-3 py-2">
                <div className="flex items-center gap-1">
                    <Schalter
                        an={aktiv}
                        onChange={an => onUmstellen(an ? 'BAULEISTUNG_13B' : 'REGEL')}
                        beschriftung={NAME}
                        disabled={stelltUm || beschaeftigt || !!sperrgrund}
                        beschreibungId={sperrgrund ? grundId : undefined}
                        className="-ml-1"
                    />
                    <HintergrundInfo
                        titel={NAME}
                        hintergrund="Das Dokument hat keine Umsatzsteuer mehr. Unter der Summe steht der Pflichtsatz zur Steuerschuldnerschaft, auch in der E-Rechnung. Was du daraus erstellst, übernimmt die Einstellung."
                        wirkung="Dein Kunde führt die Umsatzsteuer selbst ans Finanzamt ab. Das gilt nur, wenn er selbst Bauleistungen erbringt. Lass dir dafür seine Bescheinigung USt 1 TG vom Finanzamt geben. Bereits verschickte Rechnungen ändern sich nicht."
                    />
                    {stelltUm && <Loader2 className="h-4 w-4 text-slate-500 motion-safe:animate-spin" aria-hidden="true" />}
                </div>
                {sperrgrund && <p id={grundId} className="mt-0.5 text-xs text-slate-600">{sperrgrund}</p>}
            </div>
        </div>
    );
}
