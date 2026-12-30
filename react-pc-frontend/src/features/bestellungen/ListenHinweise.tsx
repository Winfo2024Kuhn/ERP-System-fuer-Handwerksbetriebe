import type { ReactNode } from 'react';
import { AlertCircle, FileText, RefreshCw } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';

export function ListenFehler({ text, name = 'Bestellungen nicht geladen', onNeuLaden }: { text: string; name?: string; onNeuLaden: () => void }) {
    return (
        <Card role="alert" aria-label={name} className="flex flex-col items-center gap-3 p-8 text-center">
            <AlertCircle className="h-8 w-8 text-red-600" aria-hidden="true" />
            <p className="text-sm text-slate-700">{text}</p>
            <Button size="sm" variant="outline" onClick={onNeuLaden}>
                <RefreshCw className="h-4 w-4" aria-hidden="true" />
                Neu laden
            </Button>
        </Card>
    );
}

/** Leere Liste: was fehlt und, wenn es hilft, ein Knopf dazu. */
export function ListeLeer({ titel, text, children }: { titel: string; text?: string; children?: ReactNode }) {
    return (
        <Card className="flex flex-col items-center gap-2 border-dashed p-10 text-center">
            <FileText className="h-10 w-10 text-slate-300" aria-hidden="true" />
            <p className="font-medium text-slate-700">{titel}</p>
            {text && <p className="text-sm text-slate-500">{text}</p>}
            {children}
        </Card>
    );
}
