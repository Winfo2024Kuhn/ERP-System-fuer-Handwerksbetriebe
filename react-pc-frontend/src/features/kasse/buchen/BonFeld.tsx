import { useRef } from 'react';
import { FileCheck, Upload } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { InfoButton } from '../../../components/ui/info-button';
import { Input } from '../../../components/ui/input';
import { useToast } from '../../../components/ui/toast';
import { useDateiAblage } from '../../../hooks/useDateiAblage';
import { cn } from '../../../lib/utils';
import { KEIN_BON, type Bon } from './bon';
import { FormFeld } from './FormFeld';

const istErlaubt = (typ: string) => typ.startsWith('image/') || typ === 'application/pdf';

/** Bon anhängen (auch ins Fenster ziehen) oder begründen, warum keiner da ist. */
export function BonFeld({ bon, onChange, gesperrt }: { bon: Bon; onChange: (bon: Bon) => void; gesperrt: boolean }) {
    const toast = useToast();
    const feld = useRef<HTMLInputElement>(null);
    const nimm = (datei: File | undefined) => {
        if (!datei) return;
        if (!istErlaubt(datei.type)) { toast.error('Das ist kein Foto und kein PDF. Häng den Bon als Bild oder PDF an.'); return; }
        onChange({ datei, kein: false, grund: '' });
    };
    const { drueber } = useDateiAblage({ aktiv: true, gesperrt, nimmt: istErlaubt, onDatei: nimm });

    return (
        <FormFeld titel="Bon">
            <input ref={feld} type="file" aria-label="Bon anhängen" accept="image/*,application/pdf" className="hidden" onChange={(e) => { nimm(e.target.files?.[0]); e.target.value = ''; }} />
            {bon.kein ? (
                <div className="space-y-2 rounded-lg border border-slate-200 p-3">
                    <label className="block text-sm font-medium text-slate-900" htmlFor="bon-grund">Warum gibt es keinen Bon?</label>
                    <Input id="bon-grund" value={bon.grund} maxLength={255} autoFocus placeholder="z. B. Parkautomat ohne Quittung" onChange={(e) => onChange({ ...bon, grund: e.target.value })} />
                    <Button type="button" variant="ghost" size="sm" className="-ml-3 text-rose-700 max-sm:min-h-11" onClick={() => onChange(KEIN_BON)}>Doch einen Bon anhängen</Button>
                </div>
            ) : bon.datei ? (
                <div className="flex items-center gap-2 rounded-lg border border-slate-200 bg-slate-50 py-1.5 pl-3 pr-1.5 text-sm">
                    <FileCheck className="h-4 w-4 shrink-0 text-emerald-700" aria-hidden="true" />
                    <span className="min-w-0 flex-1 break-all font-medium text-slate-900">{bon.datei.name}</span>
                    <Button type="button" variant="ghost" size="sm" className="max-sm:min-h-11" aria-label="Bon entfernen" onClick={() => onChange(KEIN_BON)}>Entfernen</Button>
                </div>
            ) : (
                <div className={cn('rounded-lg border border-dashed p-4 text-center', drueber ? 'border-rose-400 bg-rose-50' : 'border-slate-300')}>
                    <p className="text-sm text-slate-600">Foto oder PDF hierher ziehen</p>
                    <div className="mt-2 flex flex-wrap items-center justify-center gap-2">
                        <Button type="button" variant="outline" size="sm" className="max-sm:min-h-11" onClick={() => feld.current?.click()}><Upload className="h-4 w-4" aria-hidden="true" />Datei auswählen</Button>
                        <Button type="button" variant="outline" size="sm" className="max-sm:min-h-11" onClick={() => onChange({ datei: null, kein: true, grund: '' })}>Kein Bon da</Button>
                        <InfoButton titel="Kein Bon da"><p>Das Programm schreibt einen Ersatzbeleg mit deinem Grund. Die Mehrwertsteuer bekommst du ohne Bon nicht zurück.</p></InfoButton>
                    </div>
                </div>
            )}
        </FormFeld>
    );
}
