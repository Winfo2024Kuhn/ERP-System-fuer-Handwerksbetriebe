import type { ReactNode } from 'react';
import { Building2, Equal, Mail, Plus, Users } from 'lucide-react';
import { formatDatum } from '../../../lib/datum';
import { cn } from '../../../lib/utils';
import type { Firmenstandard } from './signaturApi';

function standText(standard: Firmenstandard | null, fehler: boolean): string {
    if (!standard) return fehler ? 'Stand unbekannt' : 'Wird geladen …';
    if (!standard.vorhanden) return 'Noch kein Firmenstandard';
    const am = formatDatum(standard.geaendertAm);
    return ['Gespeichert', am && `am ${am}`, standard.geaendertVon && `von ${standard.geaendertVon}`].filter(Boolean).join(' ');
}

/** Zeigt in einer Zeile, wie eine Signatur entsteht, mit dem echten Stand des Firmenstandards. */
export function SignaturUebersicht({ standard, fehler }: { standard: Firmenstandard | null; fehler: boolean }) {
    const fehlt = !!standard && !standard.vorhanden;
    return (
        <section aria-label="So entsteht eine Signatur" className="flex flex-wrap items-center gap-x-4 gap-y-3 rounded-lg border border-slate-200 bg-white px-5 py-3 shadow-sm">
            <Teil icon={<Building2 />} titel="Firmenstandard" text={standText(standard, fehler)} achtung={fehlt} />
            <Plus aria-label="und" className="h-4 w-4 shrink-0 text-slate-400" />
            <Teil icon={<Users />} titel="Mitarbeiterdaten" text="Name, Abteilung und Kontakt" />
            <Equal aria-label="ergibt" className="h-4 w-4 shrink-0 text-slate-400" />
            <Teil icon={<Mail />} titel="Fertige Signatur" text={fehlt ? 'Entsteht, sobald du den Firmenstandard speicherst' : 'Steht von selbst unter jeder neuen E-Mail'} />
        </section>
    );
}

function Teil({ icon, titel, text, achtung = false }: { icon: ReactNode; titel: string; text: string; achtung?: boolean }) {
    return (
        <div className="flex min-w-0 flex-1 basis-56 items-center gap-3">
            <span aria-hidden="true" className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-slate-100 text-slate-600 [&>svg]:h-5 [&>svg]:w-5">{icon}</span>
            <div className="min-w-0">
                <p className="text-sm font-semibold text-slate-900">{titel}</p>
                <p className={cn('text-sm', achtung ? 'font-medium text-amber-800' : 'text-slate-600')}>{text}</p>
            </div>
        </div>
    );
}
