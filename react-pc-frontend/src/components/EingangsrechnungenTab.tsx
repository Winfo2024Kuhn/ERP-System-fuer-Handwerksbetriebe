import React, { useState, useEffect, useCallback, useMemo } from 'react';
import { useNavigate } from 'react-router-dom';
import { Card } from '../components/ui/card';
import { Button } from '../components/ui/button';
import { RefreshCw, FileText, CheckCircle, AlertTriangle, ShieldCheck, Clock, Wallet } from 'lucide-react';
import { useToast } from './ui/toast';
import LieferantDokumentModal from './LieferantDokumentModal';
import type { LieferantDokument } from '../types';
import { useHakenSpeichern } from '../hooks/useHakenSpeichern';
import { cn } from '../lib/utils';
import { zahlungsartLabel } from '../lib/zahlungsart';
import { ERechnungHinweis } from '../features/lieferanten/dokumente/ERechnungHinweis';
import type { ERechnungAngaben } from '../features/lieferanten/dokumente/erechnungRegeln';

// API Types
interface Eingangsrechnung extends ERechnungAngaben {
    id: number;
    dokumentId: number;
    lieferantId: number;
    lieferantName: string;
    dokumentNummer: string;
    dokumentDatum: string | null;
    zahlungsziel: string | null;
    betragNetto: number | null;
    betragBrutto: number | null;
    bezahlt: boolean;
    bezahltAm: string | null;
    bereitsGezahlt: boolean;
    zahlungsart: string | null;
    dateiname: string;
    pdfUrl: string;
    ueberfaellig: boolean;
    genehmigt: boolean;
    darfGenehmigen: boolean; // Vom Backend: true, wenn die Abteilung des Users das Recht „Rechnungen genehmigen“ hat
    // Skonto-Felder
    skontoTage: number | null;
    skontoProzent: number | null;
    nettoTage: number | null;
    skontoFrist: string | null;
    skontoVerbleibendeTage: number | null;
    skontoAbgelaufen: boolean;
    tatsaechlichGezahlt: number | null;
    mitSkonto: boolean;
    referenzNummer?: string;
    typ?: string;
}

// Auth Token aus localStorage holen
const getAuthToken = (): string | null => {
    const stored = localStorage.getItem('frontendUserSelection');
    if (stored) {
        try {
            const parsed = JSON.parse(stored);
            return parsed.loginToken || null;
        } catch {
            return null;
        }
    }
    return null;
};

/** JSON-Header samt Login-Token (Handy-Anmeldung), falls vorhanden. */
const authHeaders = (): Record<string, string> => {
    const headers: Record<string, string> = { 'Content-Type': 'application/json' };
    const token = getAuthToken();
    if (token) headers['X-Auth-Token'] = token;
    return headers;
};

const KEIN_GENEHMIGUNGSRECHT =
    'Keine Berechtigung zum Genehmigen. Das Recht „Rechnungen genehmigen“ wird je Abteilung unter Einstellungen → Abteilungen & Rechte vergeben.';


// Format date to German locale
const formatDate = (isoText: string | undefined | null): string => {
    if (!isoText) return '–';
    const date = new Date(isoText);
    return Number.isNaN(date.getTime()) ? '–' : date.toLocaleDateString('de-DE');
};

// Format euro amount
const formatEuro = (value: number | undefined | null): string => {
    if (value == null || !Number.isFinite(value)) return '–';
    return new Intl.NumberFormat('de-DE', { minimumFractionDigits: 2, maximumFractionDigits: 2 }).format(value);
};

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
        return fetch(endpoint, { headers: authHeaders() })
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
            headers: authHeaders(),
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
                headers: authHeaders(),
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

    const renderRow = (item: Eingangsrechnung, isChild = false) => (
        <tr
            key={item.id}
            aria-busy={inArbeit.has(item.id) || undefined}
            className={`align-top transition-colors ${item.bezahlt ? 'bg-green-50/60 opacity-60' : item.ueberfaellig ? 'bg-red-50/50 hover:bg-red-50' : 'bg-white hover:bg-slate-50/80'} ${isChild ? 'bg-slate-50/30' : ''}`}
        >
            {/* Lieferant */}
            <td className="px-4 py-3 text-sm">
                {!isChild ? (
                    item.lieferantId ? (
                        <button
                            onClick={() => navigate(`/lieferanten?lieferantId=${item.lieferantId}`)}
                            className="font-medium text-rose-600 hover:text-rose-800 hover:underline transition-colors"
                        >
                            {item.lieferantName || '–'}
                        </button>
                    ) : (
                        <span className="font-medium text-slate-900">{item.lieferantName || '–'}</span>
                    )
                ) : (
                    <div className="flex items-center gap-2 text-slate-500 pl-4">
                        <span className="text-xl leading-none">↳</span>
                        <span className="text-rose-600 font-medium">Gutschrift</span>
                    </div>
                )}
            </td>
            {/* Rechnungsnummer */}
            <td className="px-4 py-3 text-sm text-slate-900">
                <div className="flex items-center gap-2">
                    <span>{item.dokumentNummer || '–'}</span>
                    {item.bereitsGezahlt && (
                        <span
                            title="Beim Eingang als bezahlt markiert"
                            className="inline-flex items-center rounded-full bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-700"
                        >
                            {zahlungsartLabel(item.zahlungsart) ?? 'Automatisch bezahlt'}
                        </span>
                    )}
                    {item.ueberfaellig && !item.bezahlt && (
                        <span className="inline-flex items-center gap-1 rounded-full bg-red-100 px-2 py-0.5 text-xs font-medium text-red-700">
                            <AlertTriangle className="w-3 h-3" />
                            Überfällig
                        </span>
                    )}
                </div>
                <ERechnungHinweis
                    originalXmlUrl={item.originalXmlUrl}
                    lesefassung={item.lesefassung}
                    dateiname={item.dateiname}
                    belegName={`Rechnung ${item.dokumentNummer || item.id}`}
                    className="mt-1"
                />
            </td>
            {/* Datum */}
            <td className="px-4 py-3 text-sm text-slate-600 whitespace-nowrap">
                {formatDate(item.dokumentDatum)}
            </td>
            {/* Fällig */}
            <td className="px-4 py-3 text-sm whitespace-nowrap">
                <span className={item.ueberfaellig && !item.bezahlt ? 'text-red-600 font-semibold' : 'text-slate-600'}>
                    {formatDate(item.zahlungsziel)}
                </span>
            </td>
            {/* Skonto */}
            <td className="px-4 py-3 text-center text-sm whitespace-nowrap">
                {item.skontoProzent != null && item.skontoTage != null ? (
                    <div className="flex flex-col items-center gap-1">
                        <span className="text-slate-700 font-medium">{item.skontoProzent}%</span>
                        {!item.bezahlt && (
                            item.skontoAbgelaufen ? (
                                <span className="inline-flex items-center rounded-full bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-500">
                                    abgelaufen
                                </span>
                            ) : item.skontoVerbleibendeTage != null ? (
                                <span className={`inline-flex items-center rounded-full px-2 py-0.5 text-xs font-medium ${item.skontoVerbleibendeTage <= 2
                                    ? 'bg-red-100 text-red-700'
                                    : item.skontoVerbleibendeTage <= 5
                                        ? 'bg-amber-100 text-amber-700'
                                        : 'bg-green-100 text-green-700'
                                    }`}>
                                    noch {item.skontoVerbleibendeTage} {item.skontoVerbleibendeTage === 1 ? 'Tag' : 'Tage'}
                                </span>
                            ) : null
                        )}
                        {item.bezahlt && item.mitSkonto && (
                            <span className="inline-flex items-center rounded-full bg-green-100 px-2 py-0.5 text-xs font-medium text-green-700">
                                ✓ genutzt
                            </span>
                        )}
                    </div>
                ) : (
                    <span className="text-slate-400">–</span>
                )}
            </td>
            {/* Netto */}
            <td className="px-4 py-3 text-right text-sm text-slate-600 whitespace-nowrap">
                {item.betragNetto != null ? `${formatEuro(item.betragNetto)} €` : '–'}
            </td>
            {/* Brutto */}
            <td className="px-4 py-3 text-right text-sm font-semibold text-slate-900 whitespace-nowrap">
                {item.betragBrutto != null ? `${formatEuro(item.betragBrutto)} €` : '–'}
                {item.bezahlt && item.mitSkonto && item.tatsaechlichGezahlt != null && (
                    <div className="text-xs text-green-600 font-normal">
                        gezahlt: {formatEuro(item.tatsaechlichGezahlt)} €
                    </div>
                )}
            </td>

            {/* Dokument öffnen */}
            <td className="px-4 py-3 text-center">
                {item.pdfUrl ? (
                    <button
                        onClick={() => handleOpenDokument(item)}
                        disabled={openingEditor === item.id}
                        className="inline-flex h-9 w-9 items-center justify-center rounded-full border border-slate-200 bg-white text-slate-600 transition hover:border-rose-200 hover:text-rose-600 disabled:opacity-60"
                        title={item.genehmigt ? 'Rechnung öffnen' : 'Rechnung bearbeiten'}
                    >
                        {openingEditor === item.id ? (
                            <RefreshCw className="w-5 h-5 animate-spin" />
                        ) : (
                            <FileText className="w-5 h-5" />
                        )}
                    </button>
                ) : (
                    <span className="inline-flex h-9 w-9 items-center justify-center rounded-full border border-dashed border-slate-200 text-slate-300">
                        <FileText className="w-5 h-5" />
                    </span>
                )}
            </td>

            {/* Genehmigt */}
            <td className="px-4 py-3 text-center">
                <div className="flex justify-center">
                    <label
                        className={cn(
                            'inline-flex items-center justify-center p-1.5 rounded-full transition-colors focus-within:ring-2 focus-within:ring-rose-500',
                            !canApprove ? 'cursor-not-allowed opacity-70'
                                : inArbeit.has(item.id) ? 'cursor-wait opacity-60'
                                    : 'cursor-pointer hover:bg-slate-100'
                        )}
                        title={!canApprove ? 'Nur mit dem Abteilungsrecht „Rechnungen genehmigen“'
                            : inArbeit.has(item.id) ? 'Wird gespeichert …' : 'Status ändern'}
                    >
                        <input
                            type="checkbox"
                            className="sr-only"
                            aria-label={item.genehmigt ? 'Genehmigung zurücknehmen' : 'Rechnung genehmigen'}
                            checked={item.genehmigt}
                            onChange={() => toggleGenehmigt(item.id, item.genehmigt)}
                            disabled={!canApprove || inArbeit.has(item.id)}
                        />
                        {item.genehmigt ? (
                            <ShieldCheck className="w-5 h-5 text-emerald-600" />
                        ) : (
                            <ShieldCheck className="w-5 h-5 text-slate-300" />
                        )}
                    </label>
                </div>
            </td>

            {/* Bezahlt */}
            <td className="px-4 py-3 text-center">
                <label
                    title={inArbeit.has(item.id) ? 'Wird gespeichert …' : undefined}
                    className={cn(
                        'inline-flex items-center gap-2 text-sm font-medium',
                        inArbeit.has(item.id) ? 'cursor-wait opacity-60' : 'cursor-pointer'
                    )}
                >
                    <input
                        type="checkbox"
                        checked={item.bezahlt}
                        disabled={inArbeit.has(item.id)}
                        onChange={() => toggleBezahlt(item.id, item.bezahlt)}
                        className="h-4 w-4 rounded border-slate-300 text-green-600 focus:ring-green-500"
                    />
                    <span className={item.bezahlt ? 'text-green-600' : 'text-slate-600'}>
                        {item.bezahlt ? 'Bezahlt' : 'Offen'}
                    </span>
                </label>
            </td>
        </tr>
    );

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
