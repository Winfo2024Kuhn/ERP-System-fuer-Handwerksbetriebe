import { useState, useEffect, useCallback, useMemo } from 'react';
import { useNavigate } from 'react-router-dom';
import { Card } from '../components/ui/card';
import { Button } from '../components/ui/button';
import { RefreshCw, CheckCircle, AlertTriangle } from 'lucide-react';
import { useToast } from './ui/toast';
import LieferantDokumentModal from './LieferantDokumentModal';
import type { LieferantDokument } from '../types';
import { useHakenSpeichern } from '../hooks/useHakenSpeichern';
import { type Eingangsrechnung, istGutschrift, zuPruefenAnzahl, zurueckstellungVon } from '../features/offenePosten/eingangsrechnung';
import { EingangsrechnungZeile } from '../features/offenePosten/EingangsrechnungZeile';
import { EingangsrechnungenTabelle } from '../features/offenePosten/EingangsrechnungenTabelle';
import { EingangsKennzahlen } from '../features/offenePosten/EingangsKennzahlen';
import { ZuPruefenHinweis } from '../features/offenePosten/BittePruefen';
import { BezahltDialog } from '../features/offenePosten/bezahlt/BezahltDialog';
import { useBezahltDialog } from '../features/offenePosten/bezahlt/useBezahltDialog';
import { KopfAuswahlHaken } from '../features/offenePosten/sammelueberweisung/AuswahlHaken';
import { SammelLeiste } from '../features/offenePosten/sammelueberweisung/SammelLeiste';
import { SammelueberweisungDialog } from '../features/offenePosten/sammelueberweisung/SammelueberweisungDialog';
import { TrotzdemBezahlenDialog } from '../features/offenePosten/zurueckgestellt/TrotzdemBezahlenDialog';
import { ZurueckgestelltHinweis } from '../features/offenePosten/zurueckgestellt/Zurueckgestellt';
import { useUeberweisungsAuswahl } from '../features/offenePosten/sammelueberweisung/useUeberweisungsAuswahl';

/** Die PC-Anmeldung (Sitzung) reicht; der Anmelde-Code der Handy-App geht hier nie mit. */
const JSON_HEADER = { 'Content-Type': 'application/json' };

const KEIN_GENEHMIGUNGSRECHT =
    'Keine Berechtigung zum Genehmigen. Das Recht „Rechnungen genehmigen“ wird je Abteilung unter Einstellungen → Abteilungen & Rechte vergeben.';

interface EingangsrechnungenTabProps {
    onOpenPdf?: (url: string, title: string) => void;
}

export default function EingangsrechnungenTab({ onOpenPdf }: EingangsrechnungenTabProps) {
    const toast = useToast();
    const navigate = useNavigate();
    const [items, setItems] = useState<Eingangsrechnung[]>([]);
    const [loading, setLoading] = useState(true);
    const [ladeFehler, setLadeFehler] = useState(false);
    const [showBezahlt, setShowBezahlt] = useState(false);
    const [editDokument, setEditDokument] = useState<LieferantDokument | null>(null);
    const [editLieferantId, setEditLieferantId] = useState<number | null>(null);
    const [openingEditor, setOpeningEditor] = useState<number | null>(null);

    // canApprove wird vom Backend bestimmt (über darfGenehmigen in den Items)
    const canApprove = useMemo(() => {
        // Wenn mindestens ein Item darfGenehmigen = true hat, darf der User genehmigen
        return items.some(item => item.darfGenehmigen);
    }, [items]);

    // Lädt die Liste; den Ladezustand zu Beginn setzt der Aufrufer.
    const ladeListe = useCallback(() => {
        const endpoint = showBezahlt ? '/api/offene-posten/eingang/alle' : '/api/offene-posten/eingang';
        return fetch(endpoint)
            .then(async res => {
                if (!res.ok) throw new Error(`Status ${res.status}`);
                setItems(await res.json());
                setLadeFehler(false);
            })
            .catch(() => {
                // Bereits geladene Zeilen bleiben stehen; ohne Daten zeigt die Seite eine Fehlerkarte.
                setLadeFehler(true);
                toast.error('Die Eingangsrechnungen konnten nicht geladen werden. Bitte auf „Neu laden“ klicken.');
            })
            .finally(() => {
                setLoading(false);
            });
    }, [showBezahlt, toast]);

    // Neu laden mit Ladeanzeige (Knöpfe, nach dem Speichern).
    const loadData = useCallback(() => {
        setLoading(true);
        return ladeListe();
    }, [ladeListe]);

    useEffect(() => {
        void ladeListe();
    }, [ladeListe]);

    // Haken „Bezahlt“ und „Genehmigt“: Zeile während des Speicherns gesperrt, Fehler als Toast.
    // Neu geladen wird ohne Ladekarte, damit die Tabelle nicht springt.
    const { inArbeit, speichern } = useHakenSpeichern(ladeListe);
    const bezahltDialog = useBezahltDialog(ladeListe);
    /** Zurückgestellte Rechnung, bei der jemand „Bezahlt“ angeklickt hat. */
    const [rueckfrage, setRueckfrage] = useState<Eingangsrechnung | null>(null);
    const auswahl = useUeberweisungsAuswahl(items);
    const [sammelIds, setSammelIds] = useState<readonly number[] | null>(null);

    // Haken setzen fragt bei Rechnungen nach dem gezahlten Betrag. Gutschriften und das
    // Herausnehmen des Hakens gehen direkt, ohne Betrag.
    const toggleBezahlt = (id: number, currentValue: boolean) => {
        const rechnung = items.find(item => item.id === id);
        const gutschrift = rechnung !== undefined && istGutschrift(rechnung);
        if (!currentValue && !gutschrift) {
            if (rechnung && zurueckstellungVon(rechnung)) setRueckfrage(rechnung);
            else if (rechnung) bezahltDialog.oeffnen(rechnung, 'bezahlt');
            return;
        }
        return speichern({
            id,
            senden: () => fetch(`/api/offene-posten/eingang/${id}/bezahlt`, {
                method: 'PUT',
                headers: JSON_HEADER,
                body: JSON.stringify({ bezahlt: !currentValue }),
            }),
            fehlertext: currentValue
                ? 'Die Rechnung konnte nicht wieder auf offen gesetzt werden.'
                : 'Die Gutschrift konnte nicht als erledigt markiert werden.',
        });
    };

    const toggleGenehmigt = (id: number, currentValue: boolean) => {
        if (!canApprove) return;
        return speichern({
            id,
            senden: () => fetch(`/api/offene-posten/eingang/${id}/genehmigen`, {
                method: 'PATCH',
                headers: JSON_HEADER,
                body: JSON.stringify({ genehmigt: !currentValue }),
            }),
            fehlertext: currentValue
                ? 'Die Genehmigung konnte nicht zurückgenommen werden.'
                : 'Die Rechnung konnte nicht genehmigt werden.',
            meldungJeStatus: { 403: KEIN_GENEHMIGUNGSRECHT },
        });
    };

    // Öffnet je nach Status den passenden Viewer:
    // - Noch nicht genehmigt: vollwertiger Bearbeitungs-Editor (LieferantDokumentModal),
    //   damit KI-Fehler vor der Freigabe korrigiert werden können.
    // - Bereits genehmigt: nur die einfache PDF-Vorschau.
    const handleOpenDokument = async (item: Eingangsrechnung) => {
        if (item.genehmigt || !item.dokumentId || !item.lieferantId) {
            if (item.pdfUrl) {
                onOpenPdf?.(item.pdfUrl, item.dokumentNummer || 'Rechnung');
            }
            return;
        }

        setOpeningEditor(item.id);
        try {
            const res = await fetch(`/api/lieferant-dokumente/${item.dokumentId}`);
            if (!res.ok) {
                throw new Error('Dokument konnte nicht geladen werden');
            }
            const dok: LieferantDokument = await res.json();
            setEditLieferantId(item.lieferantId);
            setEditDokument(dok);
        } catch (err) {
            console.error('Fehler beim Öffnen des Dokument-Editors:', err);
            toast.error('Dokument konnte nicht geöffnet werden.');
            // Fallback: einfache PDF-Vorschau
            if (item.pdfUrl) {
                onOpenPdf?.(item.pdfUrl, item.dokumentNummer || 'Rechnung');
            }
        } finally {
            setOpeningEditor(null);
        }
    };

    // Backend filtert bereits nach den Abteilungsrechten:
    // - „Rechnungen genehmigen“ sieht alle
    // - „Genehmigte Rechnungen sehen“ sieht nur genehmigte (Buchhaltung)
    // Beide dürfen die Überweisungsdatei laden; canApprove regelt das Genehmigen und Beträge über dem Rechnungsbetrag.
    const zuPruefenCount = zuPruefenAnzahl(items);

    const renderRow = (item: Eingangsrechnung, isChild: boolean) => (
        <EingangsrechnungZeile
            key={item.id}
            item={item}
            isChild={isChild}
            inArbeit={inArbeit.has(item.id)}
            canApprove={canApprove}
            oeffnet={openingEditor === item.id}
            onLieferant={lieferantId => navigate(`/lieferanten?lieferantId=${lieferantId}`)}
            onOeffnen={handleOpenDokument}
            onBezahlt={toggleBezahlt}
            onGenehmigt={toggleGenehmigt}
            onGezahltAendern={rechnung => bezahltDialog.oeffnen(rechnung, 'aendern')}
            auswahl={{ gewaehlt: auswahl.istGewaehlt(item.id), onUmschalten: () => auswahl.umschalten(item.id) }}
        />
    );

    if (loading) {
        return (
            <Card className="p-8 text-center text-slate-500 border-0 shadow-sm rounded-xl">
                <RefreshCw className="w-6 h-6 mx-auto mb-2 animate-spin text-rose-400" />
                <p className="text-sm">Lade Eingangsrechnungen...</p>
            </Card>
        );
    }

    // Nie geladen: Fehlerkarte statt leerer Liste – sonst sähe es aus, als wäre alles bezahlt.
    if (ladeFehler && items.length === 0) {
        return (
            <Card className="p-8 text-center border-0 shadow-sm rounded-xl">
                <AlertTriangle className="w-8 h-8 mx-auto mb-2 text-red-300" />
                <p className="text-sm font-medium text-slate-700">Die Eingangsrechnungen konnten nicht geladen werden.</p>
                <p className="text-xs mt-1 text-slate-500">Die Liste ist deshalb leer – das heißt nicht, dass alles bezahlt ist.</p>
                <Button variant="outline" size="sm" className="mt-4" onClick={loadData}>
                    <RefreshCw className="w-4 h-4 mr-1" />
                    Neu laden
                </Button>
            </Card>
        );
    }

    return (
        <div className="space-y-4">
            <EingangsKennzahlen items={items} />

            {/* Controls */}
            <div className="flex items-center justify-end gap-4">
                <div className="mr-auto flex flex-wrap items-center gap-x-6 gap-y-1">
                    <ZurueckgestelltHinweis anzahl={items.filter(zurueckstellungVon).length} />
                    <ZuPruefenHinweis anzahl={zuPruefenCount} />
                </div>
                <label className="flex items-center gap-2 text-sm text-slate-600 cursor-pointer">
                    <input
                        type="checkbox"
                        checked={showBezahlt}
                        onChange={(e) => {
                            setShowBezahlt(e.target.checked);
                            setLoading(true);
                        }}
                        className="h-4 w-4 rounded border-slate-300 text-rose-600 focus:ring-rose-500"
                    />
                    Bezahlte anzeigen
                </label>
                <Button variant="outline" size="sm" onClick={loadData}>
                    <RefreshCw className="w-4 h-4 mr-1" />
                    Neu laden
                </Button>
            </div>

            {items.length === 0 ? (
                <Card className="p-8 text-center border-0 shadow-sm rounded-xl">
                    <CheckCircle className="w-10 h-10 mx-auto mb-2 text-emerald-300" />
                    <p className="text-sm font-medium text-slate-600">{showBezahlt ? 'Noch keine Eingangsrechnungen' : 'Keine offenen Eingangsrechnungen'}</p>
                    {/* Nicht „alles bezahlt“: Wer nur genehmigte Rechnungen sehen darf, bekommt auch bei offenen eine leere Liste */}
                    {!showBezahlt && <p className="text-xs mt-1 text-slate-500">Für dich ist gerade keine offene Rechnung sichtbar.</p>}
                </Card>
            ) : (
                <EingangsrechnungenTabelle
                    items={items}
                    kopfAuswahl={<KopfAuswahlHaken zustand={auswahl.kopf} ueberweisbar={auswahl.ueberweisbar} onUmschalten={auswahl.alleUmschalten} />}
                    renderZeile={renderRow}
                />
            )}

            <SammelLeiste anzahl={auswahl.anzahl} summe={auswahl.summe} onHerunterladen={() => setSammelIds(auswahl.ids)} onAufheben={auswahl.aufheben} />

            {sammelIds && (
                <SammelueberweisungDialog
                    ids={sammelIds}
                    canApprove={canApprove}
                    onSchliessen={() => setSammelIds(null)}
                    onBezahltMarkiert={() => { auswahl.aufheben(); void ladeListe(); }}
                />
            )}

            {rueckfrage && (
                <TrotzdemBezahlenDialog
                    rechnung={rueckfrage}
                    onSchliessen={() => setRueckfrage(null)}
                    onTrotzdem={() => {
                        setRueckfrage(null);
                        // Erst danach: Der Fokus geht zuerst zum Haken zurück, damit ihn der nächste Dialog wiederfindet
                        setTimeout(() => bezahltDialog.oeffnen(rueckfrage, 'bezahlt'));
                    }}
                />
            )}

            {bezahltDialog.offen && (
                <BezahltDialog
                    key={bezahltDialog.offen.rechnung.id}
                    rechnung={bezahltDialog.offen.rechnung}
                    modus={bezahltDialog.offen.modus}
                    speichert={bezahltDialog.speichert}
                    onSpeichern={bezahltDialog.speichern}
                    onSchliessen={bezahltDialog.schliessen}
                />
            )}

            {/* Bearbeitungs-Editor (nur für noch nicht genehmigte Rechnungen) */}
            <LieferantDokumentModal
                isOpen={editDokument !== null && editLieferantId !== null}
                onClose={() => {
                    setEditDokument(null);
                    setEditLieferantId(null);
                }}
                dokument={editDokument}
                lieferantId={editLieferantId ?? ''}
                onSave={() => {
                    setEditDokument(null);
                    setEditLieferantId(null);
                    void loadData();
                }}
            />
        </div>
    );
}
