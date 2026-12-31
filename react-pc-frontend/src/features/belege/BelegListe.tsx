import type { ReactNode } from 'react';
import { Card } from '../../components/ui/card';
import { VerbindungsHinweis } from '../../components/ui/lade-anzeige';
import { MehrLadenLeiste } from '../../components/ui/mehr-laden-leiste';
import type { Beleg } from '../../types';
import { BelegZeile } from './BelegZeile';

export interface BelegListeProps {
    /** Name der Liste, sichtbar als Überschrift, wenn `titelZeigen` gesetzt ist. */
    titel: string;
    titelZeigen?: boolean;
    eintraege: Beleg[];
    gesamt: number;
    laedt: boolean;
    laedtMehr: boolean;
    fehler: string | null;
    /** Was dasteht, wenn nichts da ist. `null` blendet die Gruppe dann ganz aus. */
    leer: ReactNode;
    onMehrLaden: () => void;
    onNeuLaden: () => void;
    onOeffne: (beleg: Beleg) => void;
}

/** Belege als Liste mit Platzhaltern, Ladefehler, Leer-Zustand und „Mehr laden“. Daten kommen von `useBelegListe`. */
export function BelegListe({ titel, titelZeigen, eintraege, gesamt, laedt, laedtMehr, fehler, leer, onMehrLaden, onNeuLaden, onOeffne }: BelegListeProps) {
    const nichts = eintraege.length === 0;
    if (nichts && !fehler && !laedt && leer === null) return null;
    return (
        <section aria-label={titel}>
            {titelZeigen && <h3 className="mb-2 text-sm font-semibold text-slate-700">{titel}</h3>}
            {nichts && fehler ? <Card className="p-8"><VerbindungsHinweis text={fehler} onErneut={onNeuLaden} /></Card>
            : nichts && laedt ? <Platzhalter />
            : nichts ? leer : (
                <Card className="overflow-hidden">
                    <ul className="divide-y divide-slate-100" aria-busy={laedt}>
                        {eintraege.map((beleg) => <li key={beleg.id}><BelegZeile beleg={beleg} onClick={() => onOeffne(beleg)} /></li>)}
                    </ul>
                    {gesamt > eintraege.length && <MehrLadenLeiste className="border-t border-slate-200 px-4 py-3" angezeigt={eintraege.length} gesamt={gesamt} laedtMehr={laedtMehr} onMehrLaden={onMehrLaden} />}
                </Card>
            )}
        </section>
    );
}

const Platzhalter = () => (
    <Card role="status" aria-label="Belege werden geladen" className="divide-y divide-slate-100">
        {Array.from({ length: 3 }, (_, i) => (
            <div key={i} className="flex items-center gap-4 px-4 py-3.5">
                <div className="h-10 w-10 rounded-lg bg-slate-100 motion-safe:animate-pulse" />
                <div className="flex-1 space-y-2">
                    <div className="h-4 w-1/3 rounded bg-slate-200 motion-safe:animate-pulse" />
                    <div className="h-3 w-1/2 rounded bg-slate-100 motion-safe:animate-pulse" />
                </div>
            </div>
        ))}
    </Card>
);
