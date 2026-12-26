import { useState } from 'react';
import { useAuth } from '../../../auth/AuthContext';
import { UngespeichertBereich } from '../../../components/themen/UngespeichertBereich';
import { useUngespeichertWache, type UngespeichertWache } from '../../../components/themen/useUngespeichert';
import { SegmentAuswahl } from '../../../components/ui/segment-auswahl';
import { useToast } from '../../../components/ui/toast';
import { useGeladeneDaten } from '../../../hooks/useGeladeneDaten';
import { AutomatischeMailsAnsicht } from './AutomatischeMailsAnsicht';
import { FirmenstandardAnsicht } from './FirmenstandardAnsicht';
import { LadenOderFehler } from '../../../components/ui/laden-oder-fehler';
import { MitarbeiterAnsicht } from './MitarbeiterAnsicht';
import { PersonSignaturAnsicht } from './PersonSignaturAnsicht';
import { ladeAufbauten, ladeFirmenstandard, type Firmenstandard } from './signaturApi';
import { bildGenutzt } from './signaturDaten';
import { SignaturUebersicht } from './SignaturUebersicht';

const BEREICHE = [
    { wert: 'standard', text: 'Firmenstandard' },
    { wert: 'mitarbeiter', text: 'Mitarbeiter' },
    { wert: 'automatisch', text: 'Automatische E-Mails' },
    { wert: 'meine', text: 'Meine Signatur' },
];

/**
 * E-Mail-Signaturen: Mitarbeiter sehen nur ihre eigene, Admins vier Bereiche in
 * der Reihenfolge, in der man sie einrichtet.
 */
export function SignaturBereich() {
    const { user, isAdmin } = useAuth();
    const wache = useUngespeichertWache();
    if (!user) return null;
    return (
        <UngespeichertBereich wache={wache}>
            {isAdmin ? <AdminBereiche wache={wache} /> : <PersonSignaturAnsicht ziel="meine" />}
        </UngespeichertBereich>
    );
}

function AdminBereiche({ wache }: { wache: UngespeichertWache }) {
    const toast = useToast();
    const [bereich, setBereich] = useState('standard');
    const [gespeichert, setGespeichert] = useState<Firmenstandard | null>(null);
    const { daten: geladen, fehler, neuLaden } = useGeladeneDaten('firmenstandard', ladeFirmenstandard, toast.error);
    const { daten: beispiele } = useGeladeneDaten('aufbauten', ladeAufbauten, toast.error);
    const standard = gespeichert ?? geladen;

    const wechsle = (ziel: string) => {
        if (ziel === bereich) return;
        void Promise.resolve(wache.darfVerlassen('thema')).then((weiter) => { if (weiter) setBereich(ziel); });
    };
    const zumStandard = () => wechsle('standard');

    return (
        <div className="space-y-5">
            <SignaturUebersicht standard={standard} fehler={!!fehler} />
            <SegmentAuswahl beschriftung="Bereich" optionen={BEREICHE} wert={bereich} onChange={wechsle} />
            {bereich === 'standard' && (standard
                ? <FirmenstandardAnsicht standard={standard} beispiele={beispiele} onNeuerStand={setGespeichert} />
                : <LadenOderFehler text="Firmenstandard wird geladen …" fehler={fehler} onErneut={neuLaden} />)}
            {bereich === 'mitarbeiter' && <MitarbeiterAnsicht mitFoto={!!standard && bildGenutzt(standard.daten, 'foto')} darfVerlassen={wache.darfVerlassen} onFirmenstandard={zumStandard} />}
            {bereich === 'automatisch' && <AutomatischeMailsAnsicht standard={standard} beispiele={beispiele} />}
            {bereich === 'meine' && <PersonSignaturAnsicht ziel="meine" onFirmenstandard={zumStandard} />}
        </div>
    );
}
