import { useState } from 'react';
import { Calendar, Eye, FileStack, FileText, Pencil } from 'lucide-react';
import DocumentPreviewModal from '../../components/DocumentPreviewModal';
import { ThemenKarte } from '../../components/themen/ThemenKarte';
import { Button } from '../../components/ui/button';
import { Label } from '../../components/ui/label';
import { Select } from '../../components/ui/select-custom';
import { SeitenLeiste } from '../../components/ui/seiten-leiste';
import { UnterlagenFilter } from './UnterlagenFilter';
import { formatiereBetrag, LOHNABRECHNUNGEN_JE_SEITE, trefferText } from './firmaHilfen';
import { SammelZuordnenDialog } from '../lohnSammel/SammelZuordnenDialog';
import { FassungenMarke } from '../mitarbeiter/FassungenMarke';
import { LohnabrechnungBearbeitenDialog } from '../mitarbeiter/LohnabrechnungBearbeitenDialog';
import { VonHandMarke } from '../mitarbeiter/VonHandMarke';
import { lohnabrechnungTitel, MONAT_OPTIONEN } from '../mitarbeiter/lohnabrechnungListe';
import type { Lohnabrechnung } from '../mitarbeiter/mitarbeiterTypen';
import type { SteuerberaterKontakt } from './firmaTypen';
import type { useSteuerberaterUnterlagen } from './useSteuerberaterUnterlagen';

interface Props {
    unterlagen: ReturnType<typeof useSteuerberaterUnterlagen>;
    steuerberater: SteuerberaterKontakt[];
}

/** Thema „Lohnabrechnungen im System“: Filter, Seiten, PDF ansehen und jede Abrechnung direkt bearbeiten. */
export function LohnabrechnungenListe({ unterlagen, steuerberater }: Props) {
    const { lohnabrechnungen, lohnGesamt, lohnLaedt, lohnFehler } = unterlagen;
    const [sammelOffen, setSammelOffen] = useState(false);
    const [vorschau, setVorschau] = useState<Lohnabrechnung | null>(null);
    const [bearbeiten, setBearbeiten] = useState<Lohnabrechnung | null>(null);
    return (
        <ThemenKarte
            titel="Lohnabrechnungen im System"
            aktion={(
                <Button variant="outline" onClick={() => setSammelOffen(true)}>
                    <FileStack aria-hidden className="h-4 w-4" />
                    Sammel-PDF zuordnen
                </Button>
            )}
        >
            <div className="space-y-4">
                <UnterlagenFilter
                    jahr={unterlagen.jahr}
                    verfuegbareJahre={unterlagen.verfuegbareJahre}
                    onJahr={unterlagen.setJahr}
                    anzahlText={trefferText(lohnGesamt, 'Lohnabrechnung', 'Lohnabrechnungen')}
                >
                    <div className="w-48">
                        <Label htmlFor="lohnabrechnungen-monat">Monat</Label>
                        <Select
                            id="lohnabrechnungen-monat"
                            value={unterlagen.monat}
                            onChange={unterlagen.setMonat}
                            options={MONAT_OPTIONEN}
                        />
                    </div>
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

                <LohnabrechnungenInhalt
                    lohnabrechnungen={lohnabrechnungen}
                    laedt={lohnLaedt}
                    fehler={lohnFehler}
                    onNeuLaden={unterlagen.ladeLohnabrechnungenNeu}
                    onVorschau={setVorschau}
                    onBearbeiten={setBearbeiten}
                />
                {lohnGesamt > 0 && (
                    <SeitenLeiste
                        seite={unterlagen.lohnSeite}
                        seitenGroesse={LOHNABRECHNUNGEN_JE_SEITE}
                        gesamt={lohnGesamt}
                        einheit={lohnGesamt === 1 ? 'Lohnabrechnung' : 'Lohnabrechnungen'}
                        laedt={lohnLaedt}
                        onSeite={unterlagen.setLohnSeite}
                    />
                )}
                {bearbeiten && (
                    // Neu laden hält Jahr, Monat, Steuerberater und Seite: nur der Listenstand zählt hoch.
                    <LohnabrechnungBearbeitenDialog
                        lohnabrechnung={bearbeiten}
                        onGespeichert={unterlagen.ladeLohnabrechnungenNeu}
                        onSchliessen={() => setBearbeiten(null)}
                    />
                )}
                {vorschau?.hatPdf && vorschau.downloadUrl && (
                    <DocumentPreviewModal
                        doc={{ url: vorschau.downloadUrl, title: `Lohnabrechnung ${vorschau.mitarbeiterName} ${lohnabrechnungTitel(vorschau)}` }}
                        isPdf={true}
                        onClose={() => setVorschau(null)}
                    />
                )}
            </div>
        </ThemenKarte>
    );
}

interface InhaltProps {
    lohnabrechnungen: Lohnabrechnung[];
    laedt: boolean;
    fehler: boolean;
    onNeuLaden: () => void;
    onVorschau: (la: Lohnabrechnung) => void;
    onBearbeiten: (la: Lohnabrechnung) => void;
}

/** Laden, Fehler, leer und Liste getrennt; beim Blättern bleibt die alte Seite abgeblendet stehen. */
function LohnabrechnungenInhalt({ lohnabrechnungen, laedt, fehler, onNeuLaden, onVorschau, onBearbeiten }: InhaltProps) {
    if (laedt && lohnabrechnungen.length === 0) {
        return (
            <div className="grid grid-cols-1 gap-2" aria-busy="true" aria-label="Lohnabrechnungen werden geladen">
                {[0, 1, 2].map(i => <div key={i} className="h-16 rounded-lg bg-slate-100 motion-safe:animate-pulse" />)}
            </div>
        );
    }
    if (fehler && !laedt) {
        return (
            <div className="flex flex-col items-center gap-3 py-12 text-sm text-slate-600 bg-slate-50 rounded-lg border border-dashed border-slate-200">
                Lohnabrechnungen konnten nicht geladen werden.
                <Button variant="outline" size="sm" onClick={onNeuLaden}>Neu laden</Button>
            </div>
        );
    }
    if (lohnabrechnungen.length === 0) {
        return (
            <div className="text-center py-12 text-slate-500 bg-slate-50 rounded-lg border border-dashed border-slate-200">
                Keine Lohnabrechnungen für diesen Zeitraum gefunden
            </div>
        );
    }
    return (
        <div className={`grid grid-cols-1 gap-2${laedt ? ' opacity-60' : ''}`} aria-busy={laedt}>
            {lohnabrechnungen.map(la => (
                <ListenZeile key={la.id} la={la} onVorschau={() => onVorschau(la)} onBearbeiten={() => onBearbeiten(la)} />
            ))}
        </div>
    );
}

const RUNDER_KNOPF = 'text-rose-600 hover:text-rose-700 hover:bg-rose-50 p-2 rounded-full transition-colors focus:outline-none focus-visible:ring-2 focus-visible:ring-rose-500';

interface ZeileProps {
    la: Lohnabrechnung;
    onVorschau: () => void;
    onBearbeiten: () => void;
}

function ListenZeile({ la, onVorschau, onBearbeiten }: ZeileProps) {
    const name = `${la.mitarbeiterName} ${lohnabrechnungTitel(la)}`;
    return (
        <div className="flex items-center justify-between p-3 bg-white border border-slate-100 rounded-lg hover:border-rose-200 transition-colors shadow-sm">
            <div className="flex items-center gap-4">
                <div className="h-10 w-10 bg-rose-50 rounded-full flex items-center justify-center text-rose-600">
                    <FileText className="w-5 h-5" />
                </div>
                <div>
                    <p className="flex flex-wrap items-center gap-x-2 gap-y-1 font-medium text-slate-900">
                        {la.mitarbeiterName}
                        <VonHandMarke status={la.status} />
                        <FassungenMarke anzahl={la.anzahlFassungen} />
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
            <div className="flex items-center gap-2">
                {la.status === 'NEU' && (
                    <span className="mr-2 text-xs bg-rose-50 text-rose-700 px-2 py-0.5 rounded">Neu</span>
                )}
                <button
                    type="button"
                    onClick={onBearbeiten}
                    className={RUNDER_KNOPF}
                    title="Lohnabrechnung bearbeiten"
                    aria-label={`Lohnabrechnung ${name} bearbeiten`}
                >
                    <Pencil aria-hidden className="w-4 h-4" />
                </button>
                {la.hatPdf && la.downloadUrl && (
                    <button
                        type="button"
                        onClick={onVorschau}
                        className={RUNDER_KNOPF}
                        title="PDF ansehen"
                        aria-label={`PDF ansehen: ${name}`}
                    >
                        <Eye aria-hidden className="w-4 h-4" />
                    </button>
                )}
            </div>
        </div>
    );
}
