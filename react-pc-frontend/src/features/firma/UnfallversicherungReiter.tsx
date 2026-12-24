import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { formatProzent } from '../../lib/dezimalZahl';
import { BeitraegeJeJahr } from './bgBeitrag/BeitraegeJeJahr';
import { EigenerSatzFeld } from './bgBeitrag/EigenerSatzFeld';
import { KalkulationssatzKasten } from './bgBeitrag/KalkulationssatzKasten';
import { useBgBeitraege, type BgBeitraege } from './bgBeitrag/useBgBeitraege';
import { FirmaKarte } from './firmendaten/FirmaKarte';
import type { FirmaEntwurfSteuerung } from './firmendaten/firmaEntwurfSteuerung';
import type { FirmaThemen } from './firmaThemen';
import type { GewerkOption } from './firmaTypen';

interface Props {
    thema: FirmaThemen['unfallversicherung'];
    entwurf: Omit<FirmaEntwurfSteuerung, 'onSpeichern'>;
    gewerke: GewerkOption[];
    /** Speichert die Firmendaten; `true`, wenn es geklappt hat. */
    onSpeichern: () => Promise<boolean>;
}

/**
 * Reiter „Unfallversicherung“: „Gewerk und Satz“ (hochgerechnet) und „Beiträge je Jahr“ (laut Bescheid).
 * Beide Themen teilen sich die geladenen BG-Daten; Teile und Logik liegen in `bgBeitrag/`.
 */
export function UnfallversicherungReiter({ thema, entwurf, gewerke, onSpeichern }: Props) {
    const bg = useBgBeitraege();
    if (thema === 'beitraege') return <BeitraegeJeJahr bg={bg} />;
    // Gewerk oder eigener Satz ändern den Satz für die Kalkulation (und die Hochrechnung): danach beides neu laden.
    const speichern = () => void onSpeichern().then(ok => { if (ok) bg.neuLaden(); });
    return <GewerkThema entwurf={{ ...entwurf, onSpeichern: speichern }} gewerke={gewerke} satz={bg.satz} />;
}

function GewerkThema({ entwurf, gewerke, satz }: { entwurf: FirmaEntwurfSteuerung; gewerke: GewerkOption[]; satz: BgBeitraege['satz'] }) {
    const { firma, aendern } = entwurf;
    const standard = firma.bgSatzVorschlag != null ? formatProzent(Number(firma.bgSatzVorschlag)) : null;
    const gewerkWaehlen = (v: string) => {
        const id = v ? Number(v) : null;
        const g = gewerke.find(x => x.id === id);
        aendern({ gewerkId: id, gewerkName: g?.name ?? null, bgName: g?.bgName ?? null, bgSatzVorschlag: g?.bgSatzProzent ?? null });
    };
    return (
        <FirmaKarte
            titel="Gewerk und Satz"
            satz="Dein Gewerk bestimmt die Berufsgenossenschaft (BG) und einen Standard-Satz, bis du einen Bescheid einträgst."
            entwurf={entwurf}
        >
            <div className="grid items-start gap-x-6 gap-y-5 md:grid-cols-2">
                <div>
                    <Label htmlFor="bg-gewerk">Gewerk</Label>
                    <Select id="bg-gewerk" aria-label="Gewerk" value={firma.gewerkId ? String(firma.gewerkId) : ''} onChange={gewerkWaehlen}
                        options={[{ value: '', label: '— Bitte wählen —' }, ...gewerke.map(g => ({ value: String(g.id), label: `${g.name} (${g.bgName})` }))]} />
                    <p className="mt-1 text-xs text-slate-600">Standard-Satz des Gewerks: {standard ?? '–'}</p>
                </div>
                <div>
                    <Label htmlFor="bg-name">Berufsgenossenschaft</Label>
                    <Input id="bg-name" value={firma.bgName ?? ''} disabled placeholder="— wird durch Gewerk gesetzt —" />
                </div>
                {satz.daten?.quelle !== 'BESCHEID' && (
                    <EigenerSatzFeld wert={firma.bgSatzOverride ?? ''} onAendern={bgSatzOverride => aendern({ bgSatzOverride })} standard={standard} />
                )}
                <KalkulationssatzKasten satz={satz.daten} laedt={satz.laedt} fehler={satz.fehler} onErneut={satz.neuLaden} />
            </div>
        </FirmaKarte>
    );
}
