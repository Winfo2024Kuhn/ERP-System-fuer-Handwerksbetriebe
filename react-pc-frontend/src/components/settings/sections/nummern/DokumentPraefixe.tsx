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
            <div className="grid gap-x-8 gap-y-2 sm:grid-cols-2 xl:grid-cols-3">
                {praefixe.map((p) => (
                    <label key={p.typ} className="flex items-center justify-between gap-3 text-sm text-slate-700">
                        <span className="min-w-0">{p.bezeichnung}</span>
                        <Input
                            value={p.praefix}
                            maxLength={10}
                            autoComplete="off"
                            placeholder="ohne"
                            aria-label={`Text davor für ${p.bezeichnung}`}
                            onChange={(e) => onChange(praefixe.map((alt) => (alt.typ === p.typ ? { ...alt, praefix: e.target.value } : alt)))}
                            className="w-24 shrink-0"
                        />
                    </label>
                ))}
            </div>
        </fieldset>
    );
}
