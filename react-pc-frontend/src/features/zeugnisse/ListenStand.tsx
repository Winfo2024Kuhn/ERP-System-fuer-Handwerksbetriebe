import type { ReactNode } from 'react';
import { VerbindungsHinweis } from '../../components/ui/lade-anzeige';
import { MehrLadenLeiste } from '../../components/ui/mehr-laden-leiste';
import type { NachladeListe } from '../../hooks/useNachladeListe';

/** Seitenweise Liste mit allen Zuständen: Platzhalter, Fehler, leer, Inhalt mit „Mehr laden“. */
export function ListenStand<T>({ liste, leer, children }: { liste: NachladeListe<T>; leer: ReactNode; children: ReactNode }) {
    const { eintraege, gesamt, laedt, laedtMehr, fehler, mehrLaden, neuLaden } = liste;
    if (eintraege.length === 0 && laedt) {
        return (
            <div role="status" aria-label="Wird geladen" className="space-y-2">
                {[0, 1, 2].map(i => <div key={i} className="h-10 rounded-lg bg-slate-100 motion-safe:animate-pulse" />)}
            </div>
        );
    }
    if (eintraege.length === 0 && fehler) return <div className="flex justify-center py-6"><VerbindungsHinweis text={fehler} onErneut={neuLaden} /></div>;
    if (eintraege.length === 0) return <>{leer}</>;
    return (
        <div className="space-y-3">
            {children}
            <MehrLadenLeiste angezeigt={eintraege.length} gesamt={gesamt} laedtMehr={laedtMehr} onMehrLaden={mehrLaden} />
        </div>
    );
}
