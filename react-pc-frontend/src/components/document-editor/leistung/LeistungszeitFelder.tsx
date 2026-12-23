import { DatePicker } from '../../ui/datepicker';
import { SegmentAuswahl, type SegmentOption } from '../../ui/segment-auswahl';
import { pruefeEntwurf, type LeistungArt, type LeistungEntwurf } from './leistungszeit';

const ARTEN: SegmentOption[] = [
    { wert: 'tag', text: 'Ein Tag' },
    { wert: 'zeitraum', text: 'Von – bis' },
];

interface LeistungszeitFelderProps {
    entwurf: LeistungEntwurf;
    onChange: (entwurf: LeistungEntwurf) => void;
    /** Auch bei ganz leeren Feldern sagen, was fehlt (Rückfrage vor dem Buchen). */
    pflicht?: boolean;
    /** id des ersten Datumsfelds, um es von außen zu fokussieren. */
    feldId?: string;
}

/** Tag oder Zeitraum der Arbeit eintragen; Fehler stehen direkt am Feld. */
export function LeistungszeitFelder({ entwurf, onChange, pflicht = false, feldId }: LeistungszeitFelderProps) {
    const { problem } = pruefeEntwurf(entwurf);
    const angefangen = !!entwurf.von || (entwurf.art === 'zeitraum' && !!entwurf.bis);
    const fehler = (feld: 'von' | 'bis') =>
        (problem && !problem.unvollstaendig && problem.feld === feld ? problem.text : undefined);

    return (
        <div className="space-y-2">
            <SegmentAuswahl
                beschriftung="Tag oder Zeitraum"
                optionen={ARTEN}
                wert={entwurf.art}
                onChange={art => onChange({ ...entwurf, art: art as LeistungArt })}
            />
            {entwurf.art === 'tag' ? (
                <DatePicker id={feldId} aria-label="Tag der Arbeit" value={entwurf.von} onChange={von => onChange({ ...entwurf, von })} />
            ) : (
                <div className="grid grid-cols-2 gap-2">
                    <div>
                        <p className="mb-1 text-xs font-medium text-slate-600" aria-hidden="true">Von</p>
                        <DatePicker id={feldId} aria-label="Beginn der Arbeiten" value={entwurf.von} onChange={von => onChange({ ...entwurf, von })} error={fehler('von')} />
                    </div>
                    <div>
                        <p className="mb-1 text-xs font-medium text-slate-600" aria-hidden="true">Bis</p>
                        <DatePicker aria-label="Ende der Arbeiten" value={entwurf.bis} onChange={bis => onChange({ ...entwurf, bis })} error={fehler('bis')} />
                    </div>
                </div>
            )}
            {problem?.unvollstaendig && (pflicht || angefangen) && (
                <p role="status" className="text-sm text-slate-600">{problem.text}</p>
            )}
        </div>
    );
}
