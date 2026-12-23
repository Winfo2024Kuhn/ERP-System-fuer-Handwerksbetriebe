import { SegmentAuswahl } from '../../../ui/segment-auswahl';
import { HintergrundInfo } from '../../../ui/info-button';
import { NUMMERN_INFOS } from './nummernInfos';
import type { NummernRegel } from './nummernTypen';

type Zaehlung = Pick<NummernRegel, 'zaehltNeu' | 'zaehltJe' | 'ersteZahl'>;

const NEU = [{ wert: 'NIE', text: 'nie' }, { wert: 'JAHR', text: 'jedes Jahr' }, { wert: 'MONAT', text: 'jeden Monat' }];
const JE = [{ wert: 'BETRIEB', text: 'für den ganzen Betrieb' }, { wert: 'KUNDE', text: 'für jeden Kunden' }];
const ERSTE = [{ wert: '0', text: '0' }, { wert: '1', text: '1' }];

/** Wann die laufende Zahl neu beginnt, für wen sie zählt und womit sie anfängt. */
export function ZaehlungFelder({ regel, onChange }: { regel: Zaehlung; onChange: (teil: Partial<Zaehlung>) => void }) {
    return (
        <div className="flex flex-wrap gap-x-8 gap-y-4">
            <div>
                <p className="mb-1.5 flex items-center gap-1 text-sm text-slate-800">Zählt neu <HintergrundInfo {...NUMMERN_INFOS.zaehlung} /></p>
                <SegmentAuswahl beschriftung="Zählt neu" optionen={NEU} wert={regel.zaehltNeu} onChange={(w) => onChange({ zaehltNeu: w as Zaehlung['zaehltNeu'] })} />
            </div>
            <div>
                <p className="mb-1.5 flex h-6 items-center text-sm text-slate-800">Zählt getrennt</p>
                <SegmentAuswahl beschriftung="Zählt getrennt" optionen={JE} wert={regel.zaehltJe} onChange={(w) => onChange({ zaehltJe: w as Zaehlung['zaehltJe'] })} />
            </div>
            <div>
                <p className="mb-1.5 flex h-6 items-center text-sm text-slate-800">Zählung beginnt bei</p>
                <SegmentAuswahl beschriftung="Zählung beginnt bei" optionen={ERSTE} wert={String(regel.ersteZahl)} onChange={(w) => onChange({ ersteZahl: w === '0' ? 0 : 1 })} />
            </div>
        </div>
    );
}
