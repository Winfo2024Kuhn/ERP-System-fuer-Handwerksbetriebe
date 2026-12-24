import { Plus } from 'lucide-react';
import { ThemenKarte } from '../../../components/themen/ThemenKarte';
import { Button } from '../../../components/ui/button';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { Schalter } from '../../../components/ui/schalter';
import { useToast } from '../../../components/ui/toast';
import { formatDecimalInput, validateDecimalInput } from '../../../lib/numberInput';
import { DialogFeld, DialogText, StammdatenDialog } from './StammdatenDialog';
import { AktivMarke, StammdatenTabelle } from './StammdatenTabelle';
import { beitragssatzText, type AlsEntwurf, type Gewerk } from './lohnStammdatenTypen';
import type { StammdatenListe } from './useLohnStammdaten';
import { useStammdatenEintrag } from './useStammdatenEintrag';

type Entwurf = AlsEntwurf<Gewerk, 'bgSatzProzent'>;

/** Thema „Gewerke“: Gewerk mit Berufsgenossenschaft und Standard-Satz. */
export function GewerkeThema({ liste }: { liste: StammdatenListe<Gewerk> }) {
    const toast = useToast();
    const eintrag = useStammdatenEintrag<Entwurf>({ pfad: 'gewerke', name: 'Gewerk', neuLaden: liste.neuLaden });
    const { entwurf, aendern } = eintrag;

    const speichern = () => {
        if (!entwurf) return;
        const satz = validateDecimalInput(entwurf.bgSatzProzent, { label: 'BG-Beitragssatz in %', required: true, min: 0, max: 100 });
        if (!satz.valid) { toast.error(satz.message); return; }
        if (!entwurf.name.trim() || !entwurf.bgName.trim()) { toast.error('Name und Berufsgenossenschaft sind Pflicht.'); return; }
        void eintrag.speichern({ ...entwurf, bgSatzProzent: satz.value });
    };

    return (
        <ThemenKarte
            titel="Gewerke"
            satz="Jedes Gewerk gehört zu einer Berufsgenossenschaft (BG). Der BG-Satz ist der Standardwert für die gesetzliche Unfallversicherung."
            aktion={(
                <Button onClick={() => eintrag.setEntwurf({ name: '', bgName: '', bgSatzProzent: '', aktiv: true })}>
                    <Plus aria-hidden="true" className="h-4 w-4" />Neues Gewerk
                </Button>
            )}
        >
            <StammdatenTabelle
                liste={liste}
                name={g => `Gewerk ${g.name}`}
                leer="Noch keine Gewerke eingetragen."
                spalten={[
                    { titel: 'Gewerk', inhalt: g => g.name },
                    { titel: 'Berufsgenossenschaft', inhalt: g => g.bgName },
                    { titel: 'BG-Satz', rechts: true, inhalt: g => beitragssatzText(g.bgSatzProzent) },
                    { titel: 'Status', inhalt: g => <AktivMarke aktiv={g.aktiv} /> },
                ]}
                onBearbeiten={g => eintrag.setEntwurf({ ...g, bgSatzProzent: formatDecimalInput(Number(g.bgSatzProzent)) })}
                onLoeschen={g => void eintrag.loeschen(g.id, { titel: 'Gewerk löschen?', text: `„${g.name}“ wird gelöscht.` })}
            />
            {entwurf && (
                <StammdatenDialog titel={entwurf.id ? 'Gewerk bearbeiten' : 'Neues Gewerk'} speichert={eintrag.speichert} onSpeichern={speichern} onSchliessen={() => eintrag.setEntwurf(null)}>
                    <DialogText label="Gewerk *" wert={entwurf.name} onAendern={name => aendern({ name })} />
                    <DialogText label="Berufsgenossenschaft *" wert={entwurf.bgName} onAendern={bgName => aendern({ bgName })} />
                    <DialogFeld label="BG-Beitragssatz in %">
                        {id => <DecimalInput id={id} aria-label="BG-Beitragssatz in %" required min={0} max={100} value={entwurf.bgSatzProzent} onChange={bgSatzProzent => aendern({ bgSatzProzent })} />}
                    </DialogFeld>
                    <DialogText label="Bemerkung" wert={entwurf.bemerkung} onAendern={bemerkung => aendern({ bemerkung })} />
                    <Schalter className="justify-self-start sm:col-span-2" an={entwurf.aktiv ?? true} onChange={aktiv => aendern({ aktiv })} beschriftung="Aktiv" />
                </StammdatenDialog>
            )}
        </ThemenKarte>
    );
}
