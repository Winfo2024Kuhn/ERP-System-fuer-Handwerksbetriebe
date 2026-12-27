import { useState } from 'react';
import { AiButton } from '../../../components/ui/ai-button';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { AntwortVorschlaegeDialog } from './AntwortVorschlaegeDialog';
import type { AntwortAnfrage } from './kiAntworten';
import { ANTWORT_SCHREIBEN_INFO } from './kiInfoTexte';
import { useAntwortVorschlaege } from './useAntwortVorschlaege';

interface AntwortSchreibenProps {
    /** Liest beim Klick zitierte Mail, eigenen Text und Betreff aus dem Formular. */
    anfrage: () => AntwortAnfrage;
    onUebernehmen: (html: string) => void;
    disabled?: boolean;
}

/** Knopf „Antwort schreiben“: Ein Klick startet die KI sofort und zeigt fertige Antworten zur Auswahl. */
export function AntwortSchreiben({ anfrage, onUebernehmen, disabled }: AntwortSchreibenProps) {
    const [offen, setOffen] = useState<AntwortAnfrage | null>(null);
    const { laedt, fehler, vorschlaege, lade, abbrechen } = useAntwortVorschlaege();

    const oeffnen = () => {
        const start = anfrage();
        setOffen(start);
        void lade(start);
    };
    const schliessen = () => {
        abbrechen();
        setOffen(null);
    };

    return (
        <div className="flex items-center gap-0.5">
            <AiButton label="Antwort schreiben" funktion="EMAIL_ANTWORT" onClick={oeffnen} disabled={disabled} />
            <HintergrundInfo titel="Antwort schreiben" {...ANTWORT_SCHREIBEN_INFO} />
            {offen && (
                <AntwortVorschlaegeDialog
                    startStichworte={offen.stichworte}
                    laedt={laedt}
                    fehler={fehler}
                    vorschlaege={vorschlaege}
                    onNeu={stichworte => void lade({ ...offen, stichworte })}
                    onUebernehmen={vorschlag => { schliessen(); onUebernehmen(vorschlag.body); }}
                    onSchliessen={schliessen}
                />
            )}
        </div>
    );
}
