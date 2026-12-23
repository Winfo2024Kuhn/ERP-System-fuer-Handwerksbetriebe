import { useId } from 'react';
import { Pencil } from 'lucide-react';
import { Button } from '../../../ui/button';
import { Input } from '../../../ui/input';
import { Label } from '../../../ui/label';
import { Schalter } from '../../../ui/schalter';
import { Select } from '../../../ui/select-custom';
import { HintergrundInfo } from '../../../ui/info-button';
import { aktuellesJahr } from '../../../../lib/datum';
import { DokumentPraefixe } from './DokumentPraefixe';
import { formatOptionen, formatVon, mitFormat, type FormatId } from './formate';
import { MusterFeld } from './MusterFeld';
import { hatNaechsteNummer, type NummernEntwurf } from './nummernEntwurf';
import { NUMMERN_INFOS } from './nummernInfos';
import type { NummernRegel } from './nummernTypen';
import { ZaehlungFelder } from './ZaehlungFelder';

interface NummernFormularProps {
    entwurf: NummernEntwurf;
    onChange: (entwurf: NummernEntwurf) => void;
    /** Vorschlag des Servers für die gewählte Zählweise. null: keiner, dann trägt der Nutzer selbst eine Zahl ein. */
    vorschlagNaechste: number | null;
}

/** Formular eines Bereichs. Ob eine Eingabe erlaubt ist, entscheidet der Server über die Vorschau. */
export function NummernFormular({ entwurf, onChange, vorschlagNaechste }: NummernFormularProps) {
    const id = useId();
    const { regel } = entwurf;
    const format: FormatId = entwurf.eigenesMuster && regel.format === 'MUSTER' ? 'EIGEN' : formatVon(regel);
    const muster = regel.format === 'MUSTER';

    const aendere = (teil: Partial<NummernRegel>) => onChange({ ...entwurf, regel: { ...regel, ...teil } });
    // Andere Zählweise, anderer Zähler: Eine eingetippte nächste Nummer gilt dort nicht mehr.
    const aendereZaehlung = (teil: Partial<NummernRegel>) => onChange({ ...entwurf, regel: { ...regel, ...teil }, naechste: null });
    const waehleFormat = (ziel: FormatId) => {
        const neu = mitFormat(regel, ziel);
        const folgedokumenteUebernehmen = entwurf.folgeSelbstGewaehlt ? regel.folgedokumenteUebernehmen : neu.folgedokumenteUebernehmen;
        onChange({ ...entwurf, regel: { ...neu, folgedokumenteUebernehmen }, naechste: null, eigenesMuster: ziel === 'EIGEN' });
    };

    return (
        <div className="space-y-5">
            <div>
                <Label htmlFor={`${id}-format`}>Format</Label>
                <div className="flex flex-wrap items-center gap-3">
                    <Select
                        id={`${id}-format`}
                        aria-label="Format"
                        options={formatOptionen(regel.bereich, aktuellesJahr())}
                        value={format}
                        onChange={(wert) => waehleFormat(wert as FormatId)}
                        className="w-full max-w-md"
                    />
                    {format !== 'EIGEN' && (
                        <Button variant="outline" onClick={() => waehleFormat('EIGEN')}>
                            <Pencil className="h-4 w-4" aria-hidden="true" />
                            Als eigenes Muster anpassen
                        </Button>
                    )}
                </div>
                {!muster && (
                    <p className="mt-2 text-sm text-slate-600">
                        {regel.bereich === 'AUFTRAG'
                            ? 'So setzt sich die Nummer zusammen: Jahr / Monat / Kunde im Jahr, dann der wievielte Auftrag dieses Kunden. Der erste zählt als 00.'
                            : 'Anfragen bekommen keine eigene Nummer.'}
                    </p>
                )}
            </div>

            {muster && (
                <>
                    {format === 'EIGEN' && (
                        <>
                            <MusterFeld muster={regel.muster} onChange={(neu) => aendere({ muster: neu })} />
                            <ZaehlungFelder regel={regel} onChange={aendereZaehlung} />
                        </>
                    )}
                    {regel.bereich === 'DOKUMENT' && (
                        <DokumentPraefixe praefixe={regel.dokumentPraefixe} onChange={(dokumentPraefixe) => aendere({ dokumentPraefixe })} />
                    )}
                    <div className="grid gap-4 sm:grid-cols-3">
                        {regel.bereich !== 'DOKUMENT' && (
                            <TextFeld id={`${id}-davor`} name="Text davor" beispiel="z. B. A-" wert={regel.praefix} onChange={(praefix) => aendere({ praefix })} />
                        )}
                        <TextFeld id={`${id}-dahinter`} name="Text dahinter" beispiel="z. B. -BS" wert={regel.suffix} onChange={(suffix) => aendere({ suffix })} />
                        {hatNaechsteNummer(regel) && (
                            <div>
                                <div className="mb-1.5 flex h-5 items-center gap-1">
                                    <Label htmlFor={`${id}-naechste`} className="mb-0">Nächste Nummer</Label>
                                    <HintergrundInfo {...NUMMERN_INFOS.naechsteNummer} />
                                </div>
                                <Input
                                    id={`${id}-naechste`}
                                    inputMode="numeric"
                                    autoComplete="off"
                                    className="tabular-nums"
                                    placeholder="Zahl eintragen"
                                    value={entwurf.naechste ?? vorschlagNaechste ?? ''}
                                    onChange={(e) => onChange({ ...entwurf, naechste: e.target.value.replace(/\D/g, '').slice(0, 9) })}
                                    // Leer gelassen: wieder den Vorschlag zeigen, der dann auch gilt.
                                    onBlur={() => { if (entwurf.naechste === '') onChange({ ...entwurf, naechste: null }); }}
                                />
                            </div>
                        )}
                    </div>
                    {regel.bereich === 'DOKUMENT' && (
                        <div className="flex items-center gap-1">
                            <Schalter
                                an={regel.folgedokumenteUebernehmen}
                                onChange={(folgedokumenteUebernehmen) => onChange({ ...entwurf, regel: { ...regel, folgedokumenteUebernehmen }, folgeSelbstGewaehlt: true })}
                                beschriftung="Folgedokumente übernehmen die Nummer"
                            />
                            <HintergrundInfo {...NUMMERN_INFOS.folgedokumente} />
                        </div>
                    )}
                </>
            )}
        </div>
    );
}

function TextFeld({ id, name, beispiel, wert, onChange }: { id: string; name: string; beispiel: string; wert: string; onChange: (wert: string) => void }) {
    return (
        <div>
            <Label htmlFor={id} className="flex h-5 items-center gap-1">{name} <span className="text-slate-500">(optional)</span></Label>
            <Input id={id} value={wert} maxLength={10} autoComplete="off" placeholder={beispiel} onChange={(e) => onChange(e.target.value)} />
        </div>
    );
}
