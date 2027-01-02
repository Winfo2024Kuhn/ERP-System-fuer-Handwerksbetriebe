import type { ReactNode } from 'react';
import { AlertTriangle, Info, type LucideIcon } from 'lucide-react';
import { wenigerAlsZugesagt, type SkontoZusage } from '../../../lib/skontoZusage';
import { Button } from '../../ui/button';

interface Props {
    /** Nur gesetzt, solange das Dokument weniger Skonto gibt als zugesagt. */
    verletzteZusage: SkontoZusage | null;
    /** Fehlt, wenn sich das Dokument gerade nur lesen lässt. */
    onZusageUebernehmen?: () => void;
    /** Wo Text und Skonto nicht zusammenpassen. */
    textHinweise: readonly string[];
}

/** Hinweise zum Skonto unter der Kopfleiste des Editors. Sie sperren nichts. */
export function SkontoHinweise({ verletzteZusage, onZusageUebernehmen, textHinweise }: Props) {
    return (
        <>
            {verletzteZusage && (
                <Streifen icon={AlertTriangle} text={wenigerAlsZugesagt(verletzteZusage)}>
                    {onZusageUebernehmen && <Button variant="outline" size="sm" onClick={onZusageUebernehmen}>Zusage übernehmen</Button>}
                </Streifen>
            )}
            {textHinweise.map(text => <Streifen key={text} icon={Info} text={text} />)}
        </>
    );
}

function Streifen({ icon: Icon, text, children }: { icon: LucideIcon; text: string; children?: ReactNode }) {
    return (
        <div className="flex flex-shrink-0 items-center gap-3 border-b border-amber-200 bg-amber-50 px-4 py-2 text-sm text-amber-900">
            <Icon className="h-4 w-4 flex-shrink-0 text-amber-600" aria-hidden="true" />
            <p className="min-w-0 flex-1">{text}</p>
            {children}
        </div>
    );
}
