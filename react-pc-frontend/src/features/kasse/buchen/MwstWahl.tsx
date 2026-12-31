import { SegmentAuswahl } from '../../../components/ui/segment-auswahl';
import { FormFeld } from './FormFeld';

export function MwstWahl({ titel, wert, onChange }: { titel: string; wert: number; onChange: (satz: number) => void }) {
    return (
        <FormFeld titel={titel}>
            <SegmentAuswahl beschriftung={titel} wert={String(wert)} onChange={(satz) => onChange(Number(satz))}
                optionen={[{ wert: '19', text: '19 %' }, { wert: '7', text: '7 %' }, { wert: '0', text: 'keine' }]} />
        </FormFeld>
    );
}
