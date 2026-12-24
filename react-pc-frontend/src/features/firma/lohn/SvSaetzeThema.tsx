import { Plus } from 'lucide-react';
import { ThemenKarte } from '../../../components/themen/ThemenKarte';
import { Button } from '../../../components/ui/button';
import { DatePicker } from '../../../components/ui/datepicker';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { Select } from '../../../components/ui/select-custom';
import { useToast } from '../../../components/ui/toast';
import { formatDatum, heuteIso } from '../../../lib/datum';
import { formatDecimalInput, validateDecimalInput } from '../../../lib/numberInput';
import { DialogFeld, DialogText, StammdatenDialog } from './StammdatenDialog';
import { StammdatenTabelle } from './StammdatenTabelle';
import { beitragssatzText, satzTypText, SV_SATZ_TYPEN, type AlsEntwurf, type SvSatz } from './lohnStammdatenTypen';
import type { StammdatenListe } from './useLohnStammdaten';
import { useStammdatenEintrag } from './useStammdatenEintrag';

type Entwurf = AlsEntwurf<SvSatz, 'prozent'>;

/** Thema „SV-Sätze“: Beitragssätze zur Sozialversicherung, je ab einem Datum. */
export function SvSaetzeThema({ liste }: { liste: StammdatenListe<SvSatz> }) {
    const toast = useToast();
    const eintrag = useStammdatenEintrag<Entwurf>({ pfad: 'sv-saetze', name: 'SV-Satz', neuLaden: liste.neuLaden });
    const { entwurf, aendern } = eintrag;

    const speichern = () => {
        if (!entwurf) return;
        const satz = validateDecimalInput(entwurf.prozent, { label: 'Prozent', required: true, min: 0, max: 100 });
        if (!satz.valid) { toast.error(satz.message); return; }
        if (!entwurf.satzTyp || !entwurf.gueltigAb) { toast.error('Bitte Typ und Gültig-ab-Datum auswählen.'); return; }
        void eintrag.speichern({ ...entwurf, prozent: satz.value });
    };

    return (
        <ThemenKarte
            titel="SV-Sätze"
            satz="Beitragssätze zur Sozialversicherung, bundesweit gleich. Ändert sich das Gesetz, passt du sie hier an."
            aktion={(
                <Button onClick={() => eintrag.setEntwurf({ satzTyp: 'KV_GESAMT', prozent: '', gueltigAb: heuteIso() })}>
                    <Plus aria-hidden="true" className="h-4 w-4" />Neuer Satz
                </Button>
            )}
        >
            <StammdatenTabelle
                liste={liste}
                name={s => `${satzTypText(s.satzTyp)} ab ${formatDatum(s.gueltigAb)}`}
                leer="Noch keine SV-Sätze eingetragen."
                spalten={[
                    { titel: 'Typ', inhalt: s => satzTypText(s.satzTyp) },
                    { titel: 'Prozent', rechts: true, inhalt: s => beitragssatzText(s.prozent) },
                    { titel: 'Gültig ab', inhalt: s => formatDatum(s.gueltigAb) || '–' },
                    { titel: 'Beschreibung', klasse: 'max-w-md [overflow-wrap:anywhere]', inhalt: s => s.beschreibung },
                ]}
                onBearbeiten={s => eintrag.setEntwurf({ ...s, prozent: formatDecimalInput(Number(s.prozent)) })}
                onLoeschen={s => void eintrag.loeschen(s.id, {
                    titel: 'SV-Satz löschen?',
                    text: `„${satzTypText(s.satzTyp)}“, gültig ab ${formatDatum(s.gueltigAb)}, wird gelöscht.`,
                })}
            />
            {entwurf && (
                <StammdatenDialog titel={entwurf.id ? 'SV-Satz bearbeiten' : 'Neuer SV-Satz'} speichert={eintrag.speichert} onSpeichern={speichern} onSchliessen={() => eintrag.setEntwurf(null)}>
                    <DialogFeld label="Satz-Typ *" breit>
                        {id => <Select id={id} aria-label="Satz-Typ" value={entwurf.satzTyp} onChange={satzTyp => aendern({ satzTyp })} options={SV_SATZ_TYPEN} />}
                    </DialogFeld>
                    <DialogFeld label="Prozent *">
                        {id => <DecimalInput id={id} aria-label="Prozent *" required min={0} max={100} value={entwurf.prozent} onChange={prozent => aendern({ prozent })} />}
                    </DialogFeld>
                    <DialogFeld label="Gültig ab *">
                        {id => <DatePicker id={id} value={entwurf.gueltigAb} onChange={gueltigAb => aendern({ gueltigAb })} />}
                    </DialogFeld>
                    <DialogText label="Beschreibung" breit wert={entwurf.beschreibung} onAendern={beschreibung => aendern({ beschreibung })} />
                </StammdatenDialog>
            )}
        </ThemenKarte>
    );
}
