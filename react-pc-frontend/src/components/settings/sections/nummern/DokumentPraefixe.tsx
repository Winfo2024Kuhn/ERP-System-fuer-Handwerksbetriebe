import { Input } from '../../../ui/input';
import type { DokumentPraefix } from './nummernTypen';

interface DokumentPraefixeProps {
    praefixe: DokumentPraefix[];
    onChange: (praefixe: DokumentPraefix[]) => void;
}

/** „Text davor“ je Dokumentart. Leer ist erlaubt. */
export function DokumentPraefixe({ praefixe, onChange }: DokumentPraefixeProps) {
    return (
        <fieldset>
            <legend className="mb-1.5 text-sm text-slate-800">Text davor je Dokumentart <span className="text-slate-500">(optional)</span></legend>
            <div className="grid grid-cols-2 gap-x-4 gap-y-2 sm:grid-cols-3 lg:grid-cols-5">
                {praefixe.map((p) => (
                    <label key={p.typ} className="flex min-w-0 flex-col justify-end gap-1 text-xs text-slate-600">
                        <span>{p.bezeichnung}</span>
                        <Input
                            value={p.praefix}
                            maxLength={10}
                            autoComplete="off"
                            placeholder="ohne"
                            aria-label={`Text davor für ${p.bezeichnung}`}
                            onChange={(e) => onChange(praefixe.map((alt) => (alt.typ === p.typ ? { ...alt, praefix: e.target.value } : alt)))}
                        />
                    </label>
                ))}
            </div>
        </fieldset>
    );
}
