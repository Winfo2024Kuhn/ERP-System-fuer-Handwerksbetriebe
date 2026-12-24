import { useState, type ComponentType, type ReactNode } from 'react';
import { UngespeichertBereich } from '../themen/UngespeichertBereich';
import { useUngespeichertWache } from '../themen/useUngespeichert';
import type { BereichProps } from './BereichThemen';
import { useEinstellung, type Einstellung } from './useEinstellung';

/** Nur für Tests: lädt eine Einstellung wie der Reiter und reicht sie an die Karte. */
export function MitEinstellung<T>({ lade, children }: { lade: () => Promise<T>; children: (einstellung: Einstellung<T>) => ReactNode }) {
    return children(useEinstellung('test', lade, 'Konnte nicht geladen werden.'));
}

interface ProbeProps {
    Bereich: ComponentType<BereichProps>;
    thema?: string;
    onSaved?: () => void;
}

/** Nur für Tests: ein Reiter mit seinem Themen-Verzeichnis, ohne Adresse und Rückfrage. */
export function BereichProbe({ Bereich, thema: start, onSaved }: ProbeProps) {
    const [thema, setThema] = useState(start);
    return <Bereich thema={thema} onThema={setThema} onSaved={onSaved} />;
}

/** Nur für Tests: wie {@link BereichProbe}, dazu die Rückfrage bei Ungespeichertem. Braucht einen Data-Router. */
export function BereichProbeMitWache({ Bereich, thema: start, onSaved }: ProbeProps) {
    const [thema, setThema] = useState(start);
    const wache = useUngespeichertWache();
    const wechsle = async (ziel: string) => { if (await wache.darfVerlassen('thema')) setThema(ziel); };
    return <UngespeichertBereich wache={wache}><Bereich thema={thema} onThema={(ziel) => void wechsle(ziel)} onSaved={onSaved} /></UngespeichertBereich>;
}
