import { useState } from 'react';
import { SegmentAuswahl } from '../../../components/ui/segment-auswahl';
import { Select } from '../../../components/ui/select-custom';
import { ErkannteZeile } from './ErkannteZeile';
import { PruefAbschnitt } from './PruefAbschnitt';
import type { PruefFormular } from './pruefFormular';
import { BELEGART_TEXT, istRechnung } from './platz';

const TITEL = 'Was ist das?';
const ANDERE = ['GUTSCHRIFT', 'LIEFERSCHEIN', 'ANGEBOT', 'AUFTRAGSBESTAETIGUNG'];

interface Props {
    f: PruefFormular;
    setze: (teil: Partial<PruefFormular>) => void;
    gesperrt: boolean;
}

/** Rechnung, Kassenbon oder etwas Selteneres. Erkanntes steht als eine Zeile da. */
export function ArtAbschnitt({ f, setze, gesperrt }: Props) {
    const [offen, setOffen] = useState(false);
    const haupt = f.art === 'RECHNUNG' || f.art === 'BELEG';
    const andere = ANDERE.includes(f.art) || haupt ? ANDERE : [...ANDERE, f.art];
    /** Ein Kassenbon ist immer schon bezahlt; „noch nicht“ gibt es dort nicht. */
    const waehle = (art: string) => setze({ art, ...(!istRechnung(art) && f.weg === 'OFFEN' ? { weg: null } : {}), ...(istRechnung(art) && f.weg === null ? { weg: f.zahlstandGrund ? 'BANK' as const : 'OFFEN' as const } : {}) });

    return (
        <PruefAbschnitt titel={TITEL}>
            {!offen ? <ErkannteZeile text={BELEGART_TEXT[f.art] ?? f.art} wechselnText="Art des Belegs wechseln" onWechseln={gesperrt ? null : () => setOffen(true)} /> : (
                <div className="space-y-2">
                    <SegmentAuswahl beschriftung={TITEL} wert={haupt ? f.art : 'ANDERE'} onChange={(wert) => waehle(wert === 'ANDERE' ? 'GUTSCHRIFT' : wert)}
                        optionen={[{ wert: 'RECHNUNG', text: BELEGART_TEXT.RECHNUNG }, { wert: 'BELEG', text: BELEGART_TEXT.BELEG }, { wert: 'ANDERE', text: 'Etwas anderes' }]} />
                    {!haupt && <Select aria-label="Genaue Art des Belegs" value={f.art} onChange={waehle} options={andere.map((art) => ({ value: art, label: BELEGART_TEXT[art] ?? art }))} />}
                </div>
            )}
        </PruefAbschnitt>
    );
}
