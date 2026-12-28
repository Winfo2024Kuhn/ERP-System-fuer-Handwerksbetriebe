import { useState } from 'react';
import { Loader2, Plus, Receipt } from 'lucide-react';
import DocumentPreviewModal from '../../components/DocumentPreviewModal';
import { Button } from '../../components/ui/button';
import { Select } from '../../components/ui/select-custom';
import { filtereLohnabrechnungen, jahrOptionen, lohnabrechnungTitel, MONAT_OPTIONEN, nachJahrGruppiert } from './lohnabrechnungListe';
import type { Lohnabrechnung } from './mitarbeiterTypen';
import type { LohnabrechnungenDaten } from './useLohnabrechnungen';
import { LohnabrechnungBearbeitenDialog } from './LohnabrechnungBearbeitenDialog';
import { LohnabrechnungNachtragenDialog } from './LohnabrechnungNachtragenDialog';
import { LohnabrechnungZeile } from './LohnabrechnungZeile';
import { vormonat } from './lohnNachtragen';

interface Props {
    daten: LohnabrechnungenDaten;
    mitarbeiter: { id: number; name: string };
    /** Nachtragen und bearbeiten nur Admins; ansehen darf jeder mit Lohn-Recht. */
    darfAendern: boolean;
}

/**
 * Reiter „Lohnabrechnungen“ am Mitarbeiter (nur mit Lohn-Recht): Filter,
 * Liste nach Jahren, PDF-Vorschau, für Admins „Lohnabrechnung nachtragen“ und „bearbeiten“ (Stift je Zeile).
 */
export function LohnabrechnungenReiter({ daten, mitarbeiter, darfAendern }: Props) {
    const { lohnabrechnungen, laedt, filterJahr, setFilterJahr, filterMonat, setFilterMonat, neuLaden } = daten;
    const [vorschau, setVorschau] = useState<Lohnabrechnung | null>(null);
    const [nachtragenOffen, setNachtragenOffen] = useState(false);
    const [bearbeiten, setBearbeiten] = useState<Lohnabrechnung | null>(null);
    const gefiltert = filtereLohnabrechnungen(lohnabrechnungen, filterJahr, filterMonat);

    return (
        <div className="space-y-4">
            <div className="flex flex-col sm:flex-row justify-between sm:items-center gap-3 border-b pb-4">
                <h3 className="text-lg font-semibold flex items-center gap-2">
                    <Receipt className="w-5 h-5 text-rose-600" />
                    Lohnabrechnungen
                </h3>
                <div className="flex flex-wrap gap-2">
                    {darfAendern && (
                        <Button variant="outline" size="sm" className="h-10" onClick={() => setNachtragenOffen(true)}>
                            <Plus aria-hidden className="w-4 h-4" />
                            Lohnabrechnung nachtragen
                        </Button>
                    )}
                    <Select
                        aria-label="Monat filtern"
                        options={MONAT_OPTIONEN}
                        value={filterMonat}
                        onChange={setFilterMonat}
                        className="w-40"
                    />
                    <Select
                        aria-label="Jahr filtern"
                        options={jahrOptionen(lohnabrechnungen)}
                        value={filterJahr}
                        onChange={setFilterJahr}
                        className="w-32"
                    />
                </div>
            </div>

            {laedt ? (
                <div className="text-center py-12 text-slate-500">
                    <Loader2 className="w-8 h-8 mx-auto mb-3 animate-spin text-rose-600" />
                    <p>Lade Lohnabrechnungen...</p>
                </div>
            ) : gefiltert.length === 0 ? (
                <div className="text-center py-12 text-slate-500 bg-slate-50 rounded-lg border border-dashed border-slate-200">
                    <Receipt className="w-12 h-12 mx-auto mb-3 text-slate-300" />
                    <p>{lohnabrechnungen.length === 0 ? 'Keine Lohnabrechnungen vorhanden' : 'Keine Lohnabrechnungen für diesen Filter'}</p>
                    {lohnabrechnungen.length === 0 && (
                        <p className="text-sm mt-1">Lohnabrechnungen kommen automatisch aus den E-Mails des Steuerberaters. {darfAendern ? 'Fehlt eine, kannst du sie hier nachtragen.' : 'Fehlt eine, kann ein Admin sie nachtragen.'}</p>
                    )}
                </div>
            ) : (
                <div className="space-y-6">
                    {nachJahrGruppiert(gefiltert).map(({ jahr, eintraege }) => (
                        <div key={jahr}>
                            <h4 className="text-sm font-semibold text-slate-500 uppercase tracking-wide mb-3">
                                {jahr}
                            </h4>
                            <div className="grid gap-2">
                                {eintraege.map(la => (
                                    <LohnabrechnungZeile key={la.id} la={la} onVorschau={() => setVorschau(la)}
                                        onBearbeiten={darfAendern ? () => setBearbeiten(la) : undefined} />
                                ))}
                            </div>
                        </div>
                    ))}
                </div>
            )}

            {nachtragenOffen && (
                <LohnabrechnungNachtragenDialog
                    mitarbeiter={mitarbeiter}
                    vorgabe={vormonat(new Date())}
                    onGespeichert={neuLaden}
                    onSchliessen={() => setNachtragenOffen(false)}
                />
            )}

            {bearbeiten && (
                <LohnabrechnungBearbeitenDialog
                    lohnabrechnung={bearbeiten}
                    onGespeichert={neuLaden}
                    onSchliessen={() => setBearbeiten(null)}
                />
            )}

            {vorschau?.hatPdf && vorschau.downloadUrl && (
                <DocumentPreviewModal
                    doc={{ url: vorschau.downloadUrl, title: `Lohnabrechnung ${lohnabrechnungTitel(vorschau)}` }}
                    isPdf={true}
                    onClose={() => setVorschau(null)}
                />
            )}
        </div>
    );
}
