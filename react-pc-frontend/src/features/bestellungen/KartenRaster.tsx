import type { ReactNode } from 'react';
import { AlertCircle, FileText, RefreshCw } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { TAB_NAME } from './bestellungenTabs';
import { BestellungsKarte, type KartenAktionen } from './karte/BestellungsKarte';
import type { DokumentenKette, KartenOrt } from './ketteTypen';

/** Was jede Karte braucht, egal in welcher Liste sie steht. */
export interface KartenUmfeld {
    heute: Date;
    aktionen: KartenAktionen;
    beschaeftigt: ReadonlySet<string>;
}

/** `items-start`: Klappt eine Karte auf, bleiben die Nachbarn, wie sie sind. */
const RASTER = 'grid grid-cols-1 items-start gap-4 md:grid-cols-2 xl:grid-cols-3';

interface KartenRasterProps extends KartenUmfeld {
    karten: { kette: DokumentenKette; ort: KartenOrt }[];
    /** In der Suche: auf jeder Karte steht, in welchem Tab sie liegt. */
    mitFundort?: boolean;
}

export function KartenRaster({ karten, heute, aktionen, beschaeftigt, mitFundort = false }: KartenRasterProps) {
    return (
        <div className={RASTER}>
            {karten.map(({ kette, ort }) => (
                <BestellungsKarte key={kette.id} kette={kette} ort={ort} heute={heute} aktionen={aktionen}
                    beschaeftigt={beschaeftigt.has(kette.id)} fundort={mitFundort ? TAB_NAME[ort] : undefined} />
            ))}
        </div>
    );
}

/** Platzhalter in Kartenform, solange die erste Antwort fehlt. */
export function KartenLaden() {
    return (
        <div className={RASTER} role="status" aria-label="Bestellungen werden geladen">
            {[0, 1, 2].map(i => (
                <Card key={i} className="h-96 space-y-4 p-4 motion-safe:animate-pulse">
                    <div className="h-5 w-1/2 rounded bg-slate-200" />
                    <div className="h-1.5 w-full rounded bg-slate-100" />
                    <div className="h-24 w-full rounded bg-slate-100" />
                    <div className="h-24 w-full rounded bg-slate-100" />
                </Card>
            ))}
        </div>
    );
}

export function KartenFehler({ text, onNeuLaden }: { text: string; onNeuLaden: () => void }) {
    return (
        <Card role="alert" aria-label="Bestellungen nicht geladen" className="flex flex-col items-center gap-3 p-8 text-center">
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
export function KartenLeer({ titel, text, children }: { titel: string; text?: string; children?: ReactNode }) {
    return (
        <Card className="flex flex-col items-center gap-2 border-dashed p-10 text-center">
            <FileText className="h-10 w-10 text-slate-300" aria-hidden="true" />
            <p className="font-medium text-slate-700">{titel}</p>
            {text && <p className="text-sm text-slate-500">{text}</p>}
            {children}
        </Card>
    );
}
