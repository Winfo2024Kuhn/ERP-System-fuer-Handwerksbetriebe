import { Card } from '../../components/ui/card';
import { Input } from '../../components/ui/input';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { formatProzent } from '../../lib/dezimalZahl';
import { BeitraegeJeJahr } from './bgBeitrag/BeitraegeJeJahr';
import { EigenerSatzFeld } from './bgBeitrag/EigenerSatzFeld';
import { KalkulationssatzKasten } from './bgBeitrag/KalkulationssatzKasten';
import { useBgBeitraege } from './bgBeitrag/useBgBeitraege';
import { FirmaSpeichernKnopf } from './FirmaSpeichernKnopf';
import type { FirmaAendern, FirmenEntwurf, GewerkOption } from './firmaTypen';

interface Props {
    firma: FirmenEntwurf;
    gewerke: GewerkOption[];
    aendern: FirmaAendern;
    speichert: boolean;
    /** Speichert die Firmendaten; `true`, wenn es geklappt hat. */
    onSpeichern: () => Promise<boolean>;
}

/**
 * Reiter „Unfallversicherung“: Gewerk und BG, „Satz für die Kalkulation“ (hochgerechnet) und
 * „Beiträge je Jahr“ (laut Bescheid). Setzt nur zusammen; Teile und Logik liegen in `bgBeitrag/`.
 */
export function UnfallversicherungReiter({ firma, gewerke, aendern, speichert, onSpeichern }: Props) {
    const bg = useBgBeitraege();
    const standard = firma.bgSatzVorschlag != null ? formatProzent(Number(firma.bgSatzVorschlag)) : null;
    const gewerkWaehlen = (v: string) => {
        const id = v ? Number(v) : null;
        const g = gewerke.find(x => x.id === id);
        aendern({ gewerkId: id, gewerkName: g?.name ?? null, bgName: g?.bgName ?? null, bgSatzVorschlag: g?.bgSatzProzent ?? null });
    };
    // Gewerk oder eigener Satz ändern den Satz für die Kalkulation (und die Hochrechnung): danach beides neu laden.
    const speichern = () => void onSpeichern().then(ok => { if (ok) bg.neuLaden(); });

    return (
        <div className="space-y-6">
            <Card className="space-y-4 p-6">
                <div className="flex flex-wrap items-start justify-between gap-3">
                    <div>
                        <h3 className="text-lg font-semibold text-slate-900">Gewerk &amp; Unfallversicherung</h3>
                        <p className="mt-1 text-sm text-slate-600">Ihr Gewerk bestimmt die Berufsgenossenschaft (BG) und einen Standard-Satz, bis Sie einen Bescheid eintragen.</p>
                    </div>
                    <FirmaSpeichernKnopf speichert={speichert} onSpeichern={speichern} ladeAnzeige="text" variante="outline" />
                </div>
                <div className="grid gap-4 lg:grid-cols-2">
                    <div className="grid content-start gap-4 sm:grid-cols-2">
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
                        {bg.satz.daten?.quelle !== 'BESCHEID' && (
                            <EigenerSatzFeld wert={firma.bgSatzOverride ?? ''} onAendern={bgSatzOverride => aendern({ bgSatzOverride })} standard={standard} />
                        )}
                    </div>
                    <KalkulationssatzKasten satz={bg.satz.daten} laedt={bg.satz.laedt} fehler={bg.satz.fehler} onErneut={bg.satz.neuLaden} />
                </div>
            </Card>
            <BeitraegeJeJahr bg={bg} />
        </div>
    );
}
