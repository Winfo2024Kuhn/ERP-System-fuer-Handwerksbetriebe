import { useState } from 'react';
import { Users } from 'lucide-react';
import { Link } from 'react-router-dom';
import { ThemenKarte } from '../../../components/themen/ThemenKarte';
import type { UngespeichertWache } from '../../../components/themen/useUngespeichert';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { VerbindungsHinweis } from '../../../components/ui/lade-anzeige';
import { ListenGeruest, OeffnenZeile } from '../../../components/ui/listen-zeile';
import { MehrLadenLeiste } from '../../../components/ui/mehr-laden-leiste';
import { StatusChip } from '../../../components/ui/status-chip';
import { useToast } from '../../../components/ui/toast';
import { useNachladeListe } from '../../../hooks/useNachladeListe';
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
                : liste.laedt && leer ? <ListenGeruest text="Benutzer werden geladen" />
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
        <OeffnenZeile titel={b.name} zweck="Signatur öffnen" unterzeile={b.email} onOeffnen={onOeffnen}>
            {!b.mitarbeiterZugewiesen && (
                <>
                    <Link to="/benutzer" aria-label={`Mitarbeiter zuweisen für ${b.name}`} className="relative z-10 text-sm font-medium text-rose-700 underline underline-offset-2 hover:text-rose-800">Zuweisen</Link>
                    <StatusChip art="achtung">Kein Mitarbeiter zugewiesen</StatusChip>
                </>
            )}
            {luecken.map((text) => <StatusChip key={text} art="achtung">{text}</StatusChip>)}
            {b.angepasst && <StatusChip art="neutral">Eigene Angaben</StatusChip>}
            {b.mitarbeiterZugewiesen && luecken.length === 0 && <StatusChip art="gut">Vollständig</StatusChip>}
        </OeffnenZeile>
    );
}
