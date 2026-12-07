import { useState } from 'react';
import { Calendar, Download, FileStack, FileText } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { UnterlagenFilter } from './UnterlagenFilter';
import { formatiereBetrag, trefferText } from './firmaHilfen';
import { SammelZuordnenDialog } from '../lohnSammel/SammelZuordnenDialog';
import { VonHandMarke } from '../mitarbeiter/VonHandMarke';
import type { LohnabrechnungDto, SteuerberaterKontakt } from './firmaTypen';
import type { useSteuerberaterUnterlagen } from './useSteuerberaterUnterlagen';

interface Props {
    unterlagen: ReturnType<typeof useSteuerberaterUnterlagen>;
    steuerberater: SteuerberaterKontakt[];
}

/** Unterreiter „Lohnabrechnungen im System“. */
export function LohnabrechnungenListe({ unterlagen, steuerberater }: Props) {
    const { lohnabrechnungen } = unterlagen;
    const [sammelOffen, setSammelOffen] = useState(false);
    return (
        <div className="space-y-4">
            <UnterlagenFilter
                jahr={unterlagen.jahr}
                verfuegbareJahre={unterlagen.verfuegbareJahre}
                onJahr={unterlagen.setJahr}
                anzahlText={trefferText(lohnabrechnungen.length, 'Dokument', 'Dokumente')}
            >
                <div className="w-64">
                    <Label htmlFor="lohnabrechnungen-steuerberater">Steuerberater</Label>
                    <Select
                        id="lohnabrechnungen-steuerberater"
                        value={unterlagen.steuerberaterFilter}
                        onChange={unterlagen.setSteuerberaterFilter}
                        options={[
                            { value: 'ALL', label: 'Alle anzeigen' },
                            ...steuerberater.map(sb => ({ value: sb.id.toString(), label: sb.name }))
                        ]}
                    />
                </div>
                <Button variant="outline" onClick={() => setSammelOffen(true)}>
                    <FileStack aria-hidden className="h-4 w-4" />
                    Sammel-PDF zuordnen
                </Button>
            </UnterlagenFilter>
            {sammelOffen && (
                <SammelZuordnenDialog
                    onGespeichert={() => {
                        unterlagen.ladeLohnabrechnungenNeu();
                        void unterlagen.ladeJahre();
                    }}
                    onSchliessen={() => setSammelOffen(false)}
                />
            )}

            <div className="grid grid-cols-1 gap-2">
                {lohnabrechnungen.map(la => <LohnabrechnungZeile key={la.id} la={la} />)}
                {lohnabrechnungen.length === 0 && (
                    <div className="text-center py-12 text-slate-400 bg-slate-50 rounded-lg border border-dashed border-slate-200">
                        Keine Lohnabrechnungen für diesen Zeitraum gefunden
                    </div>
                )}
            </div>
        </div>
    );
}

function LohnabrechnungZeile({ la }: { la: LohnabrechnungDto }) {
    return (
        <div className="flex items-center justify-between p-3 bg-white border border-slate-100 rounded-lg hover:border-rose-200 transition shadow-sm">
            <div className="flex items-center gap-4">
                <div className="h-10 w-10 bg-rose-50 rounded-full flex items-center justify-center text-rose-600">
                    <FileText className="w-5 h-5" />
                </div>
                <div>
                    <p className="flex flex-wrap items-center gap-x-2 gap-y-1 font-medium text-slate-900">
                        {la.mitarbeiterName}
                        <VonHandMarke status={la.status} />
                    </p>
                    <div className="flex gap-2 text-xs text-slate-500">
                        <span className="flex items-center">
                            <Calendar className="w-3 h-3 mr-1" />
                            {la.monat}/{la.jahr}
                        </span>
                        {la.bruttolohn != null && (
                            <span>• Brutto: {formatiereBetrag(la.bruttolohn)} €</span>
                        )}
                        {la.nettolohn != null && (
                            <span>• Netto: {formatiereBetrag(la.nettolohn)} €</span>
                        )}
                    </div>
                </div>
            </div>
            <div className="flex items-center gap-4">
                {la.status === 'NEU' && (
                    <span className="text-xs bg-rose-50 text-rose-700 px-2 py-0.5 rounded">Neu</span>
                )}
                {la.hatPdf && la.downloadUrl && <a
                    href={la.downloadUrl}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="text-rose-600 hover:text-rose-700 hover:bg-rose-50 p-2 rounded-full transition"
                    title="PDF öffnen"
                    aria-label="PDF öffnen"
                >
                    <Download aria-hidden className="w-4 h-4" />
                </a>}
            </div>
        </div>
    );
}
