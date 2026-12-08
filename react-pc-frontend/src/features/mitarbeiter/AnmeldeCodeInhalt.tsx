import { AlertCircle, Check, Copy, Loader2, QrCode, RotateCw } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { ThumbnailImage } from '../../components/ui/ThumbnailImage';
import { WarnHinweis } from '../../components/pdfDialog/WarnHinweis';
import { anmeldeCodeZustand, qrBildAdresse } from './anmeldeCode';
import type { AnmeldeCode } from './useAnmeldeCode';

interface Props {
    mitarbeiterId: number;
    name: string;
    code: AnmeldeCode;
}

/** Inhalt des QR-Dialogs je nach Stand: Laden, Fehler, kein Code, anzeigbar, verborgen, einmalig sichtbar. */
export function AnmeldeCodeInhalt({ mitarbeiterId, name, code }: Props) {
    if (code.laedt) return <AnmeldeCodePlatzhalter />;
    if (code.fehler || !code.stand) {
        return (
            <div className="flex flex-col items-center gap-3 py-8 text-center">
                <AlertCircle className="h-10 w-10 text-red-600" aria-hidden />
                <p className="text-sm text-slate-700">{code.fehler ?? 'Code konnte nicht geladen werden.'}</p>
                <Button variant="outline" size="sm" onClick={code.neuLaden}>
                    <RotateCw className="mr-2 h-4 w-4" /> Erneut versuchen
                </Button>
            </div>
        );
    }

    const zustand = anmeldeCodeZustand(code.stand);
    if (zustand === 'keiner') {
        return (
            <div className="flex flex-col items-center gap-3 py-8 text-center">
                <QrCode className="h-14 w-14 text-slate-300" aria-hidden />
                <p className="font-medium text-slate-900">Noch kein Code vorhanden</p>
                <p className="max-w-sm text-sm text-slate-500">Mit dem Code meldet sich {name} in der Handy-App an.</p>
                <Button onClick={code.erstellen} disabled={code.erstellt}>
                    {code.erstellt ? <Loader2 className="mr-2 h-4 w-4 motion-safe:animate-spin" /> : <QrCode className="mr-2 h-4 w-4" />}
                    Code erstellen
                </Button>
            </div>
        );
    }
    if (zustand === 'verborgen') {
        return (
            <div className="py-4">
                <WarnHinweis text="Der Code ist sicher gespeichert und lässt sich hier nicht mehr anzeigen. Das Handy bleibt angemeldet. Für ein weiteres oder neues Handy einen neuen Code erstellen." />
            </div>
        );
    }

    const text = code.stand.code ?? '';
    return (
        <div className="flex flex-col items-center py-4">
            {zustand === 'anzeigbar' && (
                <>
                    <div className="h-[282px] w-[282px] rounded-lg border border-slate-200 bg-white p-4 shadow-sm">
                        <ThumbnailImage key={code.bildFassung} src={qrBildAdresse(mitarbeiterId, 250, code.bildFassung)} alt={`QR-Code für die Handy-App von ${name}`} />
                    </div>
                    <p className="mt-4 max-w-sm text-center text-sm text-slate-700">
                        Mit diesem QR-Code meldet sich {name} in der Handy-App an. Der Code läuft nicht ab.
                    </p>
                </>
            )}
            {zustand === 'einmalig' && (
                <WarnHinweis ansage text="Bitte jetzt notieren oder gleich am Handy eingeben. Später lässt sich dieser Code nicht mehr anzeigen." />
            )}
            <div className="mt-5 w-full max-w-sm">
                <p className="mb-1.5 text-xs font-semibold uppercase tracking-wide text-slate-500">Code zum Abtippen</p>
                <div className="flex items-center gap-2 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2">
                    <code className="flex-1 select-all break-all font-mono text-sm text-slate-900">{text}</code>
                    <Button
                        variant="ghost"
                        size="sm"
                        onClick={() => void code.kopieren(text)}
                        aria-label="Code kopieren"
                        title="Code kopieren"
                        className="shrink-0"
                    >
                        {code.kopiert ? <Check className="h-4 w-4" /> : <Copy className="h-4 w-4" />}
                    </Button>
                </div>
                <p className="mt-1.5 text-xs text-slate-500">
                    Klappt das Scannen nicht? In der App auf „Code von Hand eingeben“ tippen und diesen Code eingeben.
                </p>
            </div>
        </div>
    );
}

function AnmeldeCodePlatzhalter() {
    return (
        <div className="flex flex-col items-center py-4" aria-busy="true" aria-label="Code wird geladen">
            <div className="h-[282px] w-[282px] rounded-lg bg-slate-200 motion-safe:animate-pulse" />
            <div className="mt-4 h-4 w-64 rounded bg-slate-200 motion-safe:animate-pulse" />
            <div className="mt-5 h-10 w-full max-w-sm rounded-lg bg-slate-200 motion-safe:animate-pulse" />
        </div>
    );
}
