import { useState } from 'react';
import { useAuth } from '../../../auth/AuthContext';
import { UngespeichertBereich } from '../../../components/themen/UngespeichertBereich';
import { useUngespeichertWache } from '../../../components/themen/useUngespeichert';
import { LadenOderFehler } from '../../../components/ui/laden-oder-fehler';
import { SegmentAuswahl } from '../../../components/ui/segment-auswahl';
import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { useVorbelegung } from './useVorbelegung';
import { ladeBetriebVorgaben, type Zeitraum } from './abwesenheitApi';
import { AlleBenutzerAnsicht } from './AlleBenutzerAnsicht';
import { FirmenurlaubAnsicht } from './FirmenurlaubAnsicht';
import { PersonAbwesenheitAnsicht } from './PersonAbwesenheitAnsicht';

type Ansicht = 'meine' | 'benutzer' | 'betrieb';

interface AbwesenheitBereichProps {
    /** Zeitraum aus der Glocke. Jeder neue Vorschlag öffnet das Formular von vorn. */
    vorbelegung: Zeitraum | null;
    /** Der Vorschlag ist übernommen (oder der Nutzer bleibt beim offenen Formular). */
    onVorbelegungFertig?: () => void;
}

/** Reiter „Abwesenheit“: Mitarbeiter sehen ihre eigene, Admins zusätzlich alle Benutzer und den Firmenurlaub. */
export function AbwesenheitBereich({ vorbelegung, onVorbelegungFertig }: AbwesenheitBereichProps) {
    const { user, isAdmin } = useAuth();
    const toast = useToast();
    const wache = useUngespeichertWache();
    const [ansicht, setAnsicht] = useState<Ansicht>('meine');
    const { daten: vorgaben, fehler, neuLaden } = useGeladeneDaten(user ? 'vorgaben' : null, ladeBetriebVorgaben, toast.error);
    const uebernahme = useVorbelegung(vorbelegung, wache.darfVerlassen, () => setAnsicht('meine'), onVorbelegungFertig);

    if (!user) return null;
    const mitBetrieb = isAdmin || !!vorgaben?.allePostfaecherErlaubt || !!vorgaben?.postfaecher.length;
    const optionen = [
        { wert: 'meine', text: 'Meine Abwesenheit' },
        ...(isAdmin ? [{ wert: 'benutzer', text: 'Alle Benutzer' }] : []),
        ...(mitBetrieb ? [{ wert: 'betrieb', text: isAdmin ? 'Firmenurlaub' : 'Allgemeine Postfächer' }] : []),
    ];
    const wechsle = (ziel: string) => {
        if (ziel === ansicht) return;
        void Promise.resolve(wache.darfVerlassen('thema')).then((weiter) => { if (weiter) setAnsicht(ziel as Ansicht); });
    };
    return (
        <UngespeichertBereich wache={wache}>
            <div className="space-y-5">
                {optionen.length > 1 && <SegmentAuswahl beschriftung="Ansicht" optionen={optionen} wert={ansicht} onChange={wechsle} />}
                {ansicht === 'meine' && <PersonAbwesenheitAnsicht key={uebernahme.nr} ziel="meine" vorbelegung={uebernahme.zeitraum} />}
                {ansicht === 'benutzer' && <AlleBenutzerAnsicht />}
                {ansicht === 'betrieb' && (vorgaben
                    ? <FirmenurlaubAnsicht vorgaben={vorgaben} />
                    : <LadenOderFehler text="Firmenurlaub wird geladen …" fehler={fehler} onErneut={neuLaden} />)}
            </div>
        </UngespeichertBereich>
    );
}
