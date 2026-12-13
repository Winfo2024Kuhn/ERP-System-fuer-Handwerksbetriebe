import React, { useState, useEffect, useCallback, useMemo } from 'react';
import { useNavigate } from 'react-router-dom';
import { Card } from '../components/ui/card';
import { Button } from '../components/ui/button';
import { RefreshCw, FileText, CheckCircle, AlertTriangle, ShieldCheck, Clock, Wallet } from 'lucide-react';
import { useToast } from './ui/toast';
import LieferantDokumentModal from './LieferantDokumentModal';
import type { LieferantDokument } from '../types';
import { useHakenSpeichern } from '../hooks/useHakenSpeichern';
import { type Eingangsrechnung, formatEuro, zuPruefenAnzahl } from '../features/offenePosten/eingangsrechnung';
import { EingangsrechnungZeile } from '../features/offenePosten/EingangsrechnungZeile';
import { ZuPruefenHinweis } from '../features/offenePosten/BittePruefen';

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
                toast.error('Die Eingangsrechnungen konnten nicht geladen werden. Bitte auf „Aktualisieren“ klicken.');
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
    const { inArbeit, speichern } = useHakenSpeichern(loadData);

    const toggleBezahlt = (id: number, currentValue: boolean) => speichern({
        id,
        senden: () => fetch(`/api/offene-posten/eingang/${id}/bezahlt`, {
            method: 'PUT',
            headers: JSON_HEADER,
            body: JSON.stringify({ bezahlt: !currentValue }),
        }),
        fehlertext: currentValue
            ? 'Die Rechnung konnte nicht wieder auf offen gesetzt werden.'
            : 'Die Rechnung konnte nicht als bezahlt markiert werden.',
    });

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
    // - „Genehmigte Rechnungen sehen“ sieht nur genehmigte
    const visibleItems = items;

    const totalSum = useMemo(() => {
        return visibleItems
            .filter(i => !i.bezahlt)
            .reduce((sum, i) => sum + (i.betragBrutto || 0), 0);
    }, [visibleItems]);

    // Group invoices with their credit notes (Gutschriften)
    const groupedItems = useMemo(() => {
        const itemMap = new Map<string, Eingangsrechnung>();
        const childrenByParent = new Map<string, Eingangsrechnung[]>();
        const rootItems: Eingangsrechnung[] = [];

        // First pass: Index all items
        visibleItems.forEach(item => {
            if (item.dokumentNummer) {
                itemMap.set(item.dokumentNummer, item);
            }
        });

        // Second pass: Group items
        visibleItems.forEach(item => {
            if (item.typ === 'GUTSCHRIFT' && item.referenzNummer) {
                const list = childrenByParent.get(item.referenzNummer) || [];
                list.push(item);
                childrenByParent.set(item.referenzNummer, list);
            } else {
                rootItems.push(item);
            }
        });

        // Add orphans (credit notes without found parent) to root
        childrenByParent.forEach((children, parentId) => {
            if (!itemMap.has(parentId)) {
                rootItems.push(...children);
            }
        });

        return rootItems.map(item => ({
            item,
            children: (childrenByParent.get(item.dokumentNummer) || []).sort((a, b) => {
                const dateA = a.dokumentDatum ? new Date(a.dokumentDatum).getTime() : 0;
                const dateB = b.dokumentDatum ? new Date(b.dokumentDatum).getTime() : 0;
                return dateA - dateB;
            })
        }));
    }, [visibleItems]);

    const offeneCount = visibleItems.filter(i => !i.bezahlt).length;
    const overdueCount = visibleItems.filter(i => !i.bezahlt && i.ueberfaellig).length;
    const genehmigtCount = visibleItems.filter(i => !i.bezahlt && i.genehmigt).length;
    const zuPruefenCount = zuPruefenAnzahl(visibleItems);

    const renderRow = (item: Eingangsrechnung, isChild = false) => (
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
                    Aktualisieren
                </Button>
            </Card>
        );
    }

    return (
        <div className="space-y-4">
            {/* KPI Stats */}
            <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 animate-fadeInUp delay-1">
                <Card className="px-4 py-3 border-0 shadow-sm bg-white rounded-xl">
                    <div className="flex items-center gap-2.5">
                        <div className="p-1.5 bg-amber-50 rounded-lg">
                            <Wallet className="w-4 h-4 text-amber-600" />
                        </div>
                        <div>
                            <p className="text-[11px] text-slate-400 uppercase tracking-wide leading-none mb-0.5">Offene Summe</p>
                            <p className="text-base font-bold text-slate-900">{formatEuro(totalSum)} €</p>
                        </div>
                    </div>
                </Card>
                <Card className="px-4 py-3 border-0 shadow-sm bg-white rounded-xl">
                    <div className="flex items-center gap-2.5">
                        <div className="p-1.5 bg-slate-50 rounded-lg">
                            <FileText className="w-4 h-4 text-slate-500" />
                        </div>
                        <div>
                            <p className="text-[11px] text-slate-400 uppercase tracking-wide leading-none mb-0.5">Offen</p>
                            <p className="text-base font-bold text-slate-900">{offeneCount}</p>
                        </div>
                    </div>
                </Card>
                <Card className="px-4 py-3 border-0 shadow-sm bg-white rounded-xl">
                    <div className="flex items-center gap-2.5">
                        <div className="p-1.5 bg-red-50 rounded-lg">
                            <Clock className="w-4 h-4 text-red-500" />
                        </div>
                        <div>
                            <p className="text-[11px] text-slate-400 uppercase tracking-wide leading-none mb-0.5">Überfällig</p>
                            <p className="text-base font-bold text-red-600">{overdueCount}</p>
                        </div>
                    </div>
                </Card>
                <Card className="px-4 py-3 border-0 shadow-sm bg-white rounded-xl">
                    <div className="flex items-center gap-2.5">
                        <div className="p-1.5 bg-emerald-50 rounded-lg">
                            <ShieldCheck className="w-4 h-4 text-emerald-600" />
                        </div>
                        <div>
                            <p className="text-[11px] text-slate-400 uppercase tracking-wide leading-none mb-0.5">Genehmigt</p>
                            <p className="text-base font-bold text-emerald-700">{genehmigtCount}</p>
                        </div>
                    </div>
                </Card>
            </div>

            {/* Controls */}
            <div className="flex items-center justify-end gap-4 animate-fadeInUp delay-1">
                <div className="mr-auto">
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
                    Aktualisieren
                </Button>
            </div>

            {/* Table */}
            <div className="animate-fadeInUp delay-2">
                {visibleItems.length === 0 ? (
                    <Card className="p-8 text-center border-0 shadow-sm rounded-xl">
                        <CheckCircle className="w-10 h-10 mx-auto mb-2 text-emerald-300" />
                        <p className="text-sm font-medium text-slate-600">Keine offenen Eingangsrechnungen</p>
                        <p className="text-xs mt-1 text-slate-400">Alle Lieferantenrechnungen wurden bezahlt oder sind ausgeblendet.</p>
                    </Card>
                ) : (
                    <Card className="overflow-hidden border-0 shadow-sm rounded-xl">
                        <div className="overflow-x-auto">
                            <table className="w-full">
                                <thead>
                                    <tr className="bg-slate-50 border-b border-slate-200">
                                        <th className="px-4 py-2.5 text-left text-xs font-semibold uppercase tracking-wide text-slate-500">Lieferant</th>
                                        <th className="px-4 py-2.5 text-left text-xs font-semibold uppercase tracking-wide text-slate-500">Rechnungsnr.</th>
                                        <th className="px-4 py-2.5 text-left text-xs font-semibold uppercase tracking-wide text-slate-500">Datum</th>
                                        <th className="px-4 py-2.5 text-left text-xs font-semibold uppercase tracking-wide text-slate-500">Fällig</th>
                                        <th className="px-4 py-2.5 text-center text-xs font-semibold uppercase tracking-wide text-slate-500">Skonto</th>
                                        <th className="px-4 py-2.5 text-right text-xs font-semibold uppercase tracking-wide text-slate-500">Netto</th>
                                        <th className="px-4 py-2.5 text-right text-xs font-semibold uppercase tracking-wide text-slate-500">Brutto</th>
                                        <th className="px-4 py-2.5 text-center text-xs font-semibold uppercase tracking-wide text-slate-500">Dokument</th>
                                        <th className="px-4 py-2.5 text-center text-xs font-semibold uppercase tracking-wide text-slate-500">Genehmigt</th>
                                        <th className="px-4 py-2.5 text-center text-xs font-semibold uppercase tracking-wide text-slate-500">Status</th>
                                    </tr>
                                </thead>

                                <tbody className="divide-y divide-slate-100">
                                    {groupedItems.map(({ item, children }) => (
                                        <React.Fragment key={item.id}>
                                            {renderRow(item)}
                                            {children.map(child => renderRow(child, true))}
                                        </React.Fragment>
                                    ))}
                                </tbody>
                            </table>
                        </div>
                    </Card>
                )}
            </div>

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
