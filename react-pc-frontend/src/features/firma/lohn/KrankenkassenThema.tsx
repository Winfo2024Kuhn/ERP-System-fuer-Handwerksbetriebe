import { Plus } from 'lucide-react';
import { ThemenKarte } from '../../../components/themen/ThemenKarte';
import { Button } from '../../../components/ui/button';
import { DatePicker } from '../../../components/ui/datepicker';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { Schalter } from '../../../components/ui/schalter';
import { useToast } from '../../../components/ui/toast';
import { formatDatum } from '../../../lib/datum';
import { formatDecimalInput, validateDecimalInput } from '../../../lib/numberInput';
import { DialogFeld, DialogText, StammdatenDialog } from './StammdatenDialog';
import { AktivMarke, StammdatenTabelle } from './StammdatenTabelle';
import { beitragssatzText, type AlsEntwurf, type Krankenkasse } from './lohnStammdatenTypen';
import type { StammdatenListe } from './useLohnStammdaten';
import { useStammdatenEintrag } from './useStammdatenEintrag';

type Entwurf = AlsEntwurf<Krankenkasse, 'zusatzbeitragProzent'>;

/** Thema „Krankenkassen“: Kassen mit ihrem Zusatzbeitrag. */
export function KrankenkassenThema({ liste }: { liste: StammdatenListe<Krankenkasse> }) {
    const toast = useToast();
    const eintrag = useStammdatenEintrag<Entwurf>({ pfad: 'krankenkassen', name: 'Krankenkasse', neuLaden: liste.neuLaden });
    const { entwurf, aendern } = eintrag;

    const speichern = () => {
        if (!entwurf) return;
        const satz = validateDecimalInput(entwurf.zusatzbeitragProzent, { label: 'Zusatzbeitrag in %', required: true, min: 0, max: 100 });
        if (!satz.valid) { toast.error(satz.message); return; }
        if (!entwurf.name.trim()) { toast.error('Bitte den Namen der Krankenkasse eintragen.'); return; }
        void eintrag.speichern({ ...entwurf, zusatzbeitragProzent: satz.value });
    };

    return (
        <ThemenKarte
            titel="Krankenkassen"
            satz="Kassen deiner Mitarbeiter mit ihrem aktuellen Zusatzbeitrag. Du kannst die Werte jederzeit anpassen."
            aktion={(
                <Button onClick={() => eintrag.setEntwurf({ name: '', zusatzbeitragProzent: '', aktiv: true })}>
                    <Plus aria-hidden="true" className="h-4 w-4" />Neue Krankenkasse
                </Button>
            )}
        >
            <StammdatenTabelle
                liste={liste}
                name={k => k.name}
                leer="Noch keine Krankenkassen eingetragen."
                spalten={[
                    { titel: 'Name', inhalt: k => k.name },
                    { titel: 'Kürzel', inhalt: k => k.kuerzel || '–' },
                    { titel: 'Zusatzbeitrag', rechts: true, inhalt: k => beitragssatzText(k.zusatzbeitragProzent) },
                    { titel: 'Gültig ab', inhalt: k => formatDatum(k.gueltigAb) || '–' },
                    { titel: 'Status', inhalt: k => <AktivMarke aktiv={k.aktiv} /> },
                ]}
                onBearbeiten={k => eintrag.setEntwurf({ ...k, zusatzbeitragProzent: formatDecimalInput(Number(k.zusatzbeitragProzent)) })}
                onLoeschen={k => void eintrag.loeschen(k.id, {
                    titel: 'Krankenkasse löschen?',
                    text: `„${k.name}“ wird gelöscht. Bei Mitarbeitern mit dieser Kasse steht danach keine Krankenkasse mehr.`,
                })}
            />
            {entwurf && (
                <StammdatenDialog titel={entwurf.id ? 'Krankenkasse bearbeiten' : 'Neue Krankenkasse'} speichert={eintrag.speichert} onSpeichern={speichern} onSchliessen={() => eintrag.setEntwurf(null)}>
                    <DialogText label="Name *" wert={entwurf.name} onAendern={name => aendern({ name })} />
                    <DialogText label="Kürzel" wert={entwurf.kuerzel} onAendern={kuerzel => aendern({ kuerzel })} />
                    <DialogFeld label="Zusatzbeitrag in %">
                        {id => <DecimalInput id={id} aria-label="Zusatzbeitrag in %" required min={0} max={100} value={entwurf.zusatzbeitragProzent} onChange={zusatzbeitragProzent => aendern({ zusatzbeitragProzent })} />}
                    </DialogFeld>
                    <DialogFeld label="Gültig ab">
                        {id => <DatePicker id={id} value={entwurf.gueltigAb ?? ''} onChange={gueltigAb => aendern({ gueltigAb })} />}
                    </DialogFeld>
                    <DialogText label="Bemerkung" breit wert={entwurf.bemerkung} onAendern={bemerkung => aendern({ bemerkung })} />
                    <Schalter className="justify-self-start sm:col-span-2" an={entwurf.aktiv ?? true} onChange={aktiv => aendern({ aktiv })} beschriftung="Aktiv: kann Mitarbeitern zugewiesen werden" />
                </StammdatenDialog>
            )}
        </ThemenKarte>
    );
}
