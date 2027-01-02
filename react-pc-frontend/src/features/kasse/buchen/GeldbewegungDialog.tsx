import { useState } from 'react';
import { DatePicker } from '../../../components/ui/datepicker';
import { DecimalInput } from '../../../components/ui/decimal-input';
import { Input } from '../../../components/ui/input';
import { formatDecimalInput } from '../../../lib/numberInput';
import { heuteIso } from '../../../lib/datum';
import { bargeldLuecke } from '../bargeld';
import { useKassenstand } from '../useKassenstand';
import { BEWEGUNGEN, type BewegungsArt } from './bewegungen';
import { betragAus, betragFehlt } from './betrag';
import { BuchungsDialog } from './BuchungsDialog';
import { FormFeld } from './FormFeld';
import { useBuchung } from './useBuchung';

interface Props {
    art: BewegungsArt;
    /** Vorbelegter Betrag, z. B. genau das, was gerade fehlt. */
    betrag?: number;
    onClose: () => void;
    onGebucht: () => void;
}

/** Bargeld zwischen Kasse, Bank und privat bewegen: Betrag, Tag, fertig. */
export function GeldbewegungDialog({ art, betrag: vorgabe, onClose, onGebucht }: Props) {
    const { titel, untertitel, vorzeichen } = BEWEGUNGEN[art];
    const { stand } = useKassenstand();
    const [text, setText] = useState(vorgabe ? formatDecimalInput(vorgabe) : '');
    const [datum, setDatum] = useState(heuteIso());
    const [notiz, setNotiz] = useState('');
    const { speichert, buche } = useBuchung(onGebucht);

    const betrag = betragAus(text);
    const danach = stand && betrag !== null ? stand.saldo + vorzeichen * betrag : null;
    const luecke = stand && danach !== null ? bargeldLuecke({ jetzt: stand.saldo, danach, mindestbestand: stand.mindestbestand }) : null;
    const grund = betragFehlt(text) ?? (datum ? luecke?.text ?? null : 'Das Datum fehlt noch.');

    return (
        <BuchungsDialog titel={titel} untertitel={untertitel} danach={danach} grund={grund} speichert={speichert}
            ungespeichert={text !== (vorgabe ? formatDecimalInput(vorgabe) : '') || notiz !== ''} onClose={onClose}
            onSpeichern={() => buche({ art, belegDatum: datum, betragBrutto: betrag!, beschreibung: notiz.trim() || titel }, `${titel}: gespeichert.`)}>
            <FormFeld titel="Betrag">
                <DecimalInput aria-label="Betrag" value={text} onChange={setText} autoFocus className="h-12 text-lg font-semibold tabular-nums" />
            </FormFeld>
            <FormFeld titel="Wann?"><DatePicker aria-label="Wann?" value={datum} onChange={setDatum} max={heuteIso()} /></FormFeld>
            <FormFeld titel="Notiz" zusatz="freiwillig">
                <Input aria-label="Notiz" value={notiz} maxLength={200} onChange={(e) => setNotiz(e.target.value)} placeholder="z. B. Wechselgeld geholt" />
            </FormFeld>
        </BuchungsDialog>
    );
}
