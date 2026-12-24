import { useId, useRef } from 'react';
import { Loader2, Trash2, Upload } from 'lucide-react';
import { Button } from '../../../components/ui/button';
import { HintergrundInfo } from '../../../components/ui/info-button';

interface Props {
    logoSrc: string | null;
    hatLogo: boolean;
    laedtHoch: boolean;
    onHochladen: (file: File) => void;
    onLoeschen: () => void;
}

/** Firmenlogo mit Vorschau; Hochladen, Ersetzen und Löschen wirken sofort. */
export function FirmenLogo({ logoSrc, hatLogo, laedtHoch, onHochladen, onLoeschen }: Props) {
    const id = useId();
    const datei = useRef<HTMLInputElement>(null);
    return (
        <section aria-labelledby={id}>
            <div className="mb-3 flex items-center gap-1">
                <h4 id={id} className="text-sm font-semibold text-slate-900">Firmenlogo</h4>
                <HintergrundInfo
                    titel="Firmenlogo"
                    hintergrund="Das Logo wird sofort gespeichert, sobald du es hochlädst oder löschst. Dafür brauchst du „Speichern“ nicht."
                    wirkung="Es erscheint auf allen PDFs, die das Programm erzeugt: Angebote, Rechnungen, Bestellungen und Preisanfragen."
                />
            </div>
            <div className="flex flex-wrap items-start gap-5">
                <div className="flex h-32 w-52 shrink-0 items-center justify-center overflow-hidden rounded-lg border border-slate-200 bg-slate-50 p-3">
                    {logoSrc
                        ? <img src={logoSrc} alt="Firmenlogo" className="max-h-full max-w-full object-contain" />
                        : <span className="text-center text-sm text-slate-500">Kein Logo hinterlegt</span>}
                </div>
                <div className="space-y-3">
                    <div className="flex flex-wrap items-center gap-2">
                        <input
                            ref={datei}
                            type="file"
                            aria-label="Logo-Datei auswählen"
                            accept="image/png,image/jpeg,image/webp"
                            className="hidden"
                            disabled={laedtHoch}
                            onChange={e => {
                                const file = e.target.files?.[0];
                                if (file) onHochladen(file);
                                e.target.value = '';
                            }}
                        />
                        <Button type="button" variant="outline" disabled={laedtHoch} onClick={() => datei.current?.click()}>
                            {laedtHoch
                                ? <Loader2 aria-hidden="true" className="h-4 w-4 motion-safe:animate-spin" />
                                : <Upload aria-hidden="true" className="h-4 w-4" />}
                            {hatLogo ? 'Logo ersetzen' : 'Logo hochladen'}
                        </Button>
                        {hatLogo && (
                            <Button type="button" variant="ghost" onClick={onLoeschen} disabled={laedtHoch} className="text-red-600 hover:text-red-700">
                                <Trash2 aria-hidden="true" className="h-4 w-4" />
                                Löschen
                            </Button>
                        )}
                    </div>
                    <p className="text-xs text-slate-600">PNG, JPEG oder WebP, höchstens 2&nbsp;MB. Wirkt sofort.</p>
                </div>
            </div>
        </section>
    );
}
