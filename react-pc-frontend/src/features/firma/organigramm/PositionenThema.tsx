import { Plus } from 'lucide-react';
import { ThemenKarte } from '../../../components/themen/ThemenKarte';
import { Button } from '../../../components/ui/button';
import { HintergrundInfo } from '../../../components/ui/info-button';
import { Input } from '../../../components/ui/input';
import { useToast } from '../../../components/ui/toast';
import { POSITIONEN_API, usePositionen, type Position } from '../../organigramm/positionen';
import { DialogFeld, StammdatenDialog } from '../lohn/StammdatenDialog';
import { StammdatenTabelle } from '../lohn/StammdatenTabelle';
import { useStammdatenEintrag } from '../lohn/useStammdatenEintrag';

type Entwurf = { id?: number; name: string; beschreibung: string };

/** Thema „Positionen“: Aufgaben im Betrieb, die man beim Mitarbeiter auswählt. */
export function PositionenThema() {
    const toast = useToast();
    const liste = usePositionen();
    const eintrag = useStammdatenEintrag<Entwurf>({ pfad: POSITIONEN_API, name: 'Position', neuLaden: liste.neuLaden });
    const { entwurf, aendern } = eintrag;

    const speichern = () => {
        if (!entwurf) return;
        const name = entwurf.name.trim();
        if (!name) { toast.error('Trag einen Namen für die Position ein.'); return; }
        void eintrag.speichern({ name, beschreibung: entwurf.beschreibung.trim() || null });
    };

    return (
        <ThemenKarte
            titel="Positionen"
            info={(
                <HintergrundInfo
                    titel="Positionen"
                    hintergrund="Eine Position ist die Aufgabe im Betrieb, zum Beispiel Werkstattleiter. Du wählst sie beim Mitarbeiter aus."
                    wirkung="Sie erscheint im Organigramm. Die Qualifikation wie Meister oder Facharbeiter bleibt davon unberührt."
                />
            )}
            satz="Wer im Betrieb welche Aufgabe hat."
            aktion={<Button onClick={() => eintrag.setEntwurf({ name: '', beschreibung: '' })}><Plus aria-hidden="true" className="h-4 w-4" />Neue Position</Button>}
        >
            <StammdatenTabelle<Position>
                liste={liste}
                name={p => `Position ${p.name}`}
                leer="Noch keine Positionen eingetragen."
                spalten={[
                    { titel: 'Position', inhalt: p => p.name, klasse: 'break-words' },
                    { titel: 'Beschreibung', inhalt: p => p.beschreibung || '-', klasse: 'max-w-[60ch] whitespace-pre-line break-words' },
                    { titel: 'Mitarbeiter', rechts: true, inhalt: p => p.anzahlMitarbeiter },
                ]}
                onBearbeiten={p => eintrag.setEntwurf({ id: p.id, name: p.name, beschreibung: p.beschreibung ?? '' })}
                onLoeschen={p => void eintrag.loeschen(p.id, { titel: 'Position löschen', text: `„${p.name}“ wird gelöscht. Das lässt sich nicht rückgängig machen.` })}
            />
            {entwurf && (
                <StammdatenDialog titel={entwurf.id ? 'Position bearbeiten' : 'Neue Position'} speichert={eintrag.speichert} onSpeichern={speichern} onSchliessen={() => eintrag.setEntwurf(null)}>
                    <DialogFeld label="Name *" breit>
                        {id => <Input id={id} autoFocus maxLength={100} value={entwurf.name} placeholder="zum Beispiel Werkstattleiter" onChange={e => aendern({ name: e.target.value })} />}
                    </DialogFeld>
                    <DialogFeld label="Beschreibung" breit>
                        {id => (
                            <textarea
                                id={id} rows={4} maxLength={2000} value={entwurf.beschreibung} placeholder="Was gehört zu dieser Aufgabe?"
                                onChange={e => aendern({ beschreibung: e.target.value })}
                                className="w-full rounded-md border border-slate-300 px-3 py-2 text-sm focus:border-rose-500 focus:outline-none focus:ring-2 focus:ring-rose-500"
                            />
                        )}
                    </DialogFeld>
                </StammdatenDialog>
            )}
        </ThemenKarte>
    );
}
