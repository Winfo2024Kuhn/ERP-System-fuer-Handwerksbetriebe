import { Copy } from 'lucide-react';
import { Aufklappbar } from '../../../components/ui/aufklappbar';
import { Button } from '../../../components/ui/button';
import { VerbindungsHinweis } from '../../../components/ui/lade-anzeige';
import { ListenGeruest } from '../../../components/ui/listen-zeile';
import { MehrLadenLeiste } from '../../../components/ui/mehr-laden-leiste';
import { useToast } from '../../../components/ui/toast';
import { useNachladeListe } from '../../../hooks/useNachladeListe';
import { ladeVergangene, type Abwesenheit, type AbwesenheitZiel } from './abwesenheitApi';
import { zeitraumText } from './abwesenheitTexte';

interface FruehereProps {
    ziel: AbwesenheitZiel;
    anzahl: number;
    /** Fehlt, wenn gerade keine neue Abwesenheit möglich ist. */
    onText?: (eintrag: Abwesenheit) => void;
}

/** Vorbei, aber als Vorlage nützlich. Geladen wird erst beim Aufklappen. */
export function FruehereAbwesenheiten({ ziel, anzahl, onText }: FruehereProps) {
    if (anzahl === 0) return null;
    return <Aufklappbar titel={`Frühere Abwesenheiten (${anzahl})`}><Liste ziel={ziel} onText={onText} /></Aufklappbar>;
}

function Liste({ ziel, onText }: Omit<FruehereProps, 'anzahl'>) {
    const toast = useToast();
    const liste = useNachladeListe<Abwesenheit>(`vergangene-${ziel}`, (seite, signal) => ladeVergangene(ziel, seite, signal), toast.error);
    if (liste.eintraege.length === 0) {
        if (liste.fehler) return <VerbindungsHinweis text={liste.fehler} onErneut={liste.neuLaden} />;
        return liste.laedt ? <ListenGeruest text="Frühere Abwesenheiten werden geladen" /> : <p className="text-sm text-slate-600">Keine früheren Abwesenheiten.</p>;
    }
    return (
        <>
            <VorbeiListe eintraege={liste.eintraege} onText={onText} />
            <MehrLadenLeiste className="mt-3" angezeigt={liste.eintraege.length} gesamt={liste.gesamt} laedtMehr={liste.laedtMehr} onMehrLaden={liste.mehrLaden} />
        </>
    );
}

/** Zeilen vergangener Einträge mit „Text übernehmen“, auch beim Firmenurlaub. */
export function VorbeiListe<T extends Abwesenheit>({ eintraege, onText, zusatz }: { eintraege: T[]; onText?: (eintrag: T) => void; zusatz?: (eintrag: T) => string }) {
    return (
        <ul className="divide-y divide-slate-200 rounded-lg border border-slate-200 bg-white">
            {eintraege.map((e) => {
                const zeitraum = zeitraumText(e.von, e.bis);
                return (
                    <li key={e.id} className="flex flex-wrap items-center justify-between gap-3 px-4 py-2.5">
                        <span className="min-w-0 text-sm text-slate-900"><span className="tabular-nums">{zeitraum}</span>{zusatz && <span className="ml-3 text-slate-600 [overflow-wrap:anywhere]">{zusatz(e)}</span>}</span>
                        {onText && <Button type="button" variant="ghost" size="sm" aria-label={`Text übernehmen: ${zeitraum}`} onClick={() => onText(e)}><Copy aria-hidden="true" className="h-4 w-4" /> Text übernehmen</Button>}
                    </li>
                );
            })}
        </ul>
    );
}
