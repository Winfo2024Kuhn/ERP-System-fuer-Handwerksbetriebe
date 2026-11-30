import { useState } from 'react';
import { FileText, RefreshCw, Trash2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Select } from '../../components/ui/select-custom';
import DocumentPreviewModal from '../../components/DocumentPreviewModal';
import { DOKUMENT_ART_OPTIONEN, MONAT_OPTIONEN, jahrOptionen, leseQuelleText } from './bwaFormat';
import { WeggelassenInfo } from './bwaInfos';
import type { Bwa, BwaDokumentArt, BwaKopfAnfrage } from './bwaTypen';

interface BwaKopfProps {
    bwa: Bwa;
    speichert: boolean;
    onAendern: (teil: Partial<BwaKopfAnfrage>) => void;
    onNeuLesen: () => void;
    onLoeschen: () => void;
}

/** Kopf des Zeilen-Dialogs: Art, Monat und Jahr, PDF, „Neu lesen“, „BWA löschen“. */
export function BwaKopf({ bwa, speichert, onAendern, onNeuLesen, onLoeschen }: BwaKopfProps) {
    const [vorschau, setVorschau] = useState(false);
    return (
        <div className="space-y-3 rounded-lg border border-slate-200 bg-slate-50 p-4">
            <div className="grid gap-3 md:grid-cols-[minmax(0,2fr)_minmax(0,1fr)_minmax(0,1fr)]">
                <div>
                    <p className="mb-1.5 text-sm text-slate-800">Art der Datei</p>
                    <Select aria-label="Art der Datei" options={DOKUMENT_ART_OPTIONEN} value={bwa.dokumentArt} disabled={speichert}
                        onChange={wert => onAendern({ dokumentArt: wert as BwaDokumentArt })} />
                </div>
                <div>
                    <p className="mb-1.5 text-sm text-slate-800">Monat</p>
                    <Select aria-label="Monat" options={MONAT_OPTIONEN} value={bwa.monat ? String(bwa.monat) : ''} disabled={speichert}
                        onChange={wert => onAendern({ monat: wert ? Number(wert) : null })} />
                </div>
                <div>
                    <p className="mb-1.5 text-sm text-slate-800">Jahr</p>
                    <Select aria-label="Jahr" options={jahrOptionen(bwa.jahr)} value={String(bwa.jahr)} disabled={speichert}
                        onChange={wert => onAendern({ jahr: Number(wert) })} />
                </div>
            </div>
            <div className="flex flex-wrap items-center justify-between gap-2">
                <p className="flex items-center gap-1 text-sm text-slate-600">
                    {leseQuelleText(bwa.leseQuelle)}
                    {bwa.kontenrahmen !== 'UNBEKANNT' && <> · {bwa.kontenrahmen}</>}
                    {bwa.steuerberaterName && <> · {bwa.steuerberaterName}</>}
                    <WeggelassenInfo />
                </p>
                <div className="flex flex-wrap gap-2">
                    {bwa.pdfUrl && (
                        <Button variant="outline" size="sm" onClick={() => setVorschau(true)}>
                            <FileText aria-hidden="true" className="h-4 w-4" />
                            PDF ansehen
                        </Button>
                    )}
                    {bwa.herkunft !== 'HAND' && (
                        <Button variant="outline" size="sm" onClick={onNeuLesen} disabled={speichert}>
                            <RefreshCw aria-hidden="true" className={speichert ? 'h-4 w-4 motion-safe:animate-spin' : 'h-4 w-4'} />
                            Neu lesen
                        </Button>
                    )}
                    <Button variant="outline" size="sm" onClick={onLoeschen} disabled={speichert}
                        className="border-red-200 text-red-700 hover:bg-red-50">
                        <Trash2 aria-hidden="true" className="h-4 w-4" />
                        BWA löschen
                    </Button>
                </div>
            </div>
            {vorschau && bwa.pdfUrl && (
                <DocumentPreviewModal doc={{ url: bwa.pdfUrl, title: bwa.originalDateiname ?? 'BWA' }} onClose={() => setVorschau(false)} isPdf />
            )}
        </div>
    );
}
