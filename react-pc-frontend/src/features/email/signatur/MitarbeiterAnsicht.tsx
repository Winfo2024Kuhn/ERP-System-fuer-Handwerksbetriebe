import { useState } from 'react';
import { ChevronRight, Users } from 'lucide-react';
import { Link } from 'react-router-dom';
import { ThemenKarte } from '../../../components/themen/ThemenKarte';
import type { UngespeichertWache } from '../../../components/themen/useUngespeichert';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { VerbindungsHinweis } from '../../../components/ui/lade-anzeige';
import { MehrLadenLeiste } from '../../../components/ui/mehr-laden-leiste';
import { useToast } from '../../../components/ui/toast';
import { useNachladeListe } from '../../../hooks/useNachladeListe';
import { cn } from '../../../lib/utils';
import { PersonSignaturAnsicht } from './PersonSignaturAnsicht';
import { ladeSignaturBenutzer, type SignaturBenutzer } from './signaturApi';

interface MitarbeiterAnsichtProps {
    /** Zeigt der Firmenstandard ein Foto? Nur dann ist ein fehlendes Foto eine Lücke. */
    mitFoto: boolean;
    darfVerlassen: UngespeichertWache['darfVerlassen'];
    onFirmenstandard: () => void;
}

/** Alle Benutzer mit dem, was ihrer Signatur noch fehlt. Ein Klick öffnet dieselbe Bearbeitung wie „Meine Signatur“. */
export function MitarbeiterAnsicht({ mitFoto, darfVerlassen, onFirmenstandard }: MitarbeiterAnsichtProps) {
    const toast = useToast();
    const liste = useNachladeListe('benutzer', ladeSignaturBenutzer, toast.error, (b: SignaturBenutzer) => b.profilId);
    const [offen, setOffen] = useState<SignaturBenutzer | null>(null);

    if (offen) {
        return (
            <PersonSignaturAnsicht ziel={offen.profilId} fuer={offen.name} onGespeichert={liste.neuLaden} onFirmenstandard={onFirmenstandard}
                onZurueck={() => void Promise.resolve(darfVerlassen('thema')).then((weiter) => { if (weiter) setOffen(null); })} />
        );
    }
    const leer = liste.eintraege.length === 0;
    return (
        <ThemenKarte
            titel="Mitarbeiter"
            icon={<Users aria-hidden="true" className="h-5 w-5 text-rose-600" />}
            info={<HintergrundInfo titel="Signaturen der Mitarbeiter"
                hintergrund="Sobald ein Mitarbeiter zugewiesen und der Firmenstandard gespeichert ist, erstellt das Programm die E-Mail-Signatur für diesen Benutzer."
                wirkung="Sie steht unter jeder neuen E-Mail, die er schreibt. Ohne Mitarbeiter steht dort nur der Anzeigename." />}
            satz="Klick einen Benutzer an, um seine Signatur zu sehen oder Angaben zu ergänzen."
        >
            {liste.fehler && leer ? <div className="flex justify-center py-10"><VerbindungsHinweis text={liste.fehler} onErneut={liste.neuLaden} /></div>
                : liste.laedt && leer ? <ListenGeruest />
                    : leer ? (
                        <div className="py-10 text-center text-sm text-slate-600">
                            <p className="font-medium text-slate-900">Noch keine aktiven Benutzer</p>
                            <p className="mt-1">Neue Benutzer legst du in der <Link to="/benutzer" className="font-medium text-rose-700 underline underline-offset-2">Benutzerverwaltung</Link> an.</p>
                        </div>
                    ) : (
                        <>
                            <ul className="divide-y divide-slate-200 rounded-lg border border-slate-200">
                                {liste.eintraege.map((b) => <Zeile key={b.profilId} benutzer={b} mitFoto={mitFoto} onOeffnen={() => setOffen(b)} />)}
                            </ul>
                            <MehrLadenLeiste className="mt-3" angezeigt={liste.eintraege.length} gesamt={liste.gesamt} laedtMehr={liste.laedtMehr} onMehrLaden={liste.mehrLaden} />
                        </>
                    )}
        </ThemenKarte>
    );
}

function Zeile({ benutzer: b, mitFoto, onOeffnen }: { benutzer: SignaturBenutzer; mitFoto: boolean; onOeffnen: () => void }) {
    const luecken = [!b.hatPosition && 'Position fehlt', mitFoto && !b.hatFoto && 'Foto fehlt'].filter((t): t is string => !!t);
    return (
        // Der Name-Knopf deckt per ::after die ganze Zeile ab; der Link liegt darüber.
        <li className="relative flex flex-wrap items-center gap-x-4 gap-y-1 px-4 py-3 transition-colors hover:bg-slate-50">
            <div className="min-w-0 flex-1 basis-48">
                <button type="button" onClick={onOeffnen} className="text-left text-sm font-medium text-slate-900 [overflow-wrap:anywhere] after:absolute after:inset-0 focus:outline-none focus-visible:after:rounded-lg focus-visible:after:ring-2 focus-visible:after:ring-rose-500">
                    {b.name}<span className="sr-only">: Signatur öffnen</span>
                </button>
                {b.email && <p className="text-sm text-slate-600 [overflow-wrap:anywhere]">{b.email}</p>}
            </div>
            <div className="flex flex-wrap items-center gap-2">
                {!b.mitarbeiterZugewiesen && (
                    <>
                        <Link to="/benutzer" aria-label={`Mitarbeiter zuweisen für ${b.name}`} className="relative z-10 text-sm font-medium text-rose-700 underline underline-offset-2 hover:text-rose-800">Zuweisen</Link>
                        <Chip art="fehlt">Kein Mitarbeiter zugewiesen</Chip>
                    </>
                )}
                {luecken.map((text) => <Chip key={text} art="fehlt">{text}</Chip>)}
                {b.angepasst && <Chip art="neutral">Eigene Angaben</Chip>}
                {b.mitarbeiterZugewiesen && luecken.length === 0 && <Chip art="gut">Vollständig</Chip>}
            </div>
            <ChevronRight aria-hidden="true" className="h-4 w-4 shrink-0 text-slate-400" />
        </li>
    );
}

const CHIP = { fehlt: 'bg-amber-50 text-amber-800 ring-amber-200', neutral: 'bg-slate-100 text-slate-700 ring-slate-200', gut: 'bg-emerald-50 text-emerald-800 ring-emerald-200' };

function Chip({ art, children }: { art: keyof typeof CHIP; children: string }) {
    return <span className={cn('rounded-full px-2.5 py-0.5 text-xs font-medium ring-1', CHIP[art])}>{children}</span>;
}

function ListenGeruest() {
    return (
        <div role="status" aria-label="Benutzer werden geladen" className="space-y-3">
            {[0, 1, 2, 3].map((i) => <div key={i} className="h-14 rounded-lg bg-slate-100 motion-safe:animate-pulse" />)}
        </div>
    );
}
