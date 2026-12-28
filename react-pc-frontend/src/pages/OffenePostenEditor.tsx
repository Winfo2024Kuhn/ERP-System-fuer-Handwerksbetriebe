import { useState, useEffect, useCallback, useMemo } from 'react';
import { useSearchParams } from 'react-router-dom';
import { Card } from '../components/ui/card';
import { Button } from '../components/ui/button';
import { RefreshCw, FileText, AlertTriangle, Building2, ArrowUpRight, Clock, BadgeAlert, Wallet, CheckCircle2 } from 'lucide-react';
import { PageLayout } from '../components/layout/PageLayout';
import type { OffenerPosten } from '../types';
import EingangsrechnungenTab from '../components/EingangsrechnungenTab';
import DocumentPreviewModal, { type PreviewDoc } from '../components/DocumentPreviewModal';
import { scrolleMittigInDenBlick } from '../lib/scrollInDenBlick';
import { useHakenSpeichern } from '../hooks/useHakenSpeichern';
import { useToast } from '../components/ui/toast';
import { leseFehlermeldung } from '../lib/apiFehler';
import { formatEuro } from '../features/offenePosten/eingangsrechnung';
import { BezahltInfo, BezahlteAnzeigenInfo } from '../features/offenePosten/ausgang/AusgangInfos';
import { AusgangsrechnungZeile } from '../features/offenePosten/ausgang/AusgangsrechnungZeile';
import { ZumDruckenHinweis } from '../features/offenePosten/ausgang/ZumDruckenHinweis';
import { gruppiereRechnungen, offenerBetragVon, zumDruckenAnzahl, type RechnungMitMahnungen } from '../features/offenePosten/ausgang/ausgangsrechnung';
import { useMahnungDruck } from '../features/offenePosten/ausgang/useMahnungDruck';

export default function OffenePostenEditor() {
    const toast = useToast();
    const [searchParams, setSearchParams] = useSearchParams();
    const [items, setItems] = useState<OffenerPosten[]>([]);
    // Bezahlte Kundenrechnungen (letzte 12 Monate) – nur geladen, solange „Bezahlte anzeigen“ an ist.
    const [showBezahlt, setShowBezahlt] = useState(false);
    const [bezahlteItems, setBezahlteItems] = useState<OffenerPosten[]>([]);
    const [loading, setLoading] = useState(true);
    const [error, setError] = useState<string | null>(null);
    const [previewDoc, setPreviewDoc] = useState<PreviewDoc | null>(null);
    const [activeTab, setActiveTab] = useState<'ausgang' | 'eingang'>(() => {
        const tabParam = searchParams.get('tab');
        return tabParam === 'eingang' ? 'eingang' : 'ausgang';
    });
    const [fokusId, setFokusId] = useState<number | null>(() => {
        const v = searchParams.get('dokumentId');
        return v ? Number(v) : null;
    });

    // Deep-link: tab + optionalen dokumentId aus URL übernehmen.
    // dokumentId wird nach Verarbeitung wieder entfernt, damit Reload nicht erneut springt.
    // Den Zustand übernehmen wir beim Rendern, das Aufräumen der Adresszeile im Effekt.
    const [verarbeiteteParams, setVerarbeiteteParams] = useState(searchParams);
    if (verarbeiteteParams !== searchParams) {
        setVerarbeiteteParams(searchParams);
        const tabParam = searchParams.get('tab');
        const dokParam = searchParams.get('dokumentId');
        if (tabParam === 'eingang' || tabParam === 'ausgang') setActiveTab(tabParam);
        if (dokParam) setFokusId(Number(dokParam));
    }
    useEffect(() => {
        if (searchParams.get('tab') || searchParams.get('dokumentId')) {
            setSearchParams({}, { replace: true });
        }
    }, [searchParams, setSearchParams]);

    // Scroll + Highlight, sobald die geladene Liste die fokussierte ID enthält.
    useEffect(() => {
        if (fokusId == null) return;
        if (!items.some(i => i.id === fokusId)) return;
        const t = window.setTimeout(() => {
            const el = document.querySelector(`[data-dokument-id="${fokusId}"]`) as HTMLElement | null;
            if (el) {
                scrolleMittigInDenBlick(el);
                el.classList.add('ring-2', 'ring-rose-400');
                window.setTimeout(() => {
                    el.classList.remove('ring-2', 'ring-rose-400');
                    setFokusId(null);
                }, 2400);
            } else {
                setFokusId(null);
            }
        }, 80);
        return () => window.clearTimeout(t);
    }, [fokusId, items]);


    // Load open items
    // Promise-Kette: Zustand wird erst gesetzt, wenn die Antwort da ist.
    // Ladeanzeige und Fehler-Reset setzen die Aufrufer (Startwert bzw. Knopf).
    const loadData = useCallback(() => fetch('/api/projekte/offene-posten')
        .then(async (res) => {
            if (!res.ok) throw new Error('Laden fehlgeschlagen');
            const data: OffenerPosten[] = await res.json();
            setItems(data);
            setError(null);
        })
        .catch((err) => {
            console.error('Offene Posten konnten nicht geladen werden:', err);
            setError('Fehler beim Laden der offenen Posten.');
        })
        .finally(() => {
            setLoading(false);
        }), []);

    const aktualisieren = () => {
        setLoading(true);
        setError(null);
        void loadData();
    };

    // Bezahlte Rechnungen laden. Fehler zeigt ein Toast; die offenen Posten bleiben davon unberührt.
    const loadBezahlte = useCallback(() => fetch('/api/projekte/offene-posten/bezahlt')
        .then(async (res) => {
            if (!res.ok) {
                toast.error(await leseFehlermeldung(res, 'Die bezahlten Rechnungen konnten nicht geladen werden.'));
                return;
            }
            const data: unknown = await res.json();
            setBezahlteItems(Array.isArray(data) ? data as OffenerPosten[] : []);
        })
        .catch(() => {
            toast.error('Die bezahlten Rechnungen konnten nicht geladen werden. Bitte die Verbindung prüfen.');
        }), [toast]);

    useEffect(() => {
        void loadData();
    }, [loadData]);

    // Ausgeblendete bezahlte Rechnungen verwerfen, eingeblendete im Effekt laden.
    const [bezahltWarSichtbar, setBezahltWarSichtbar] = useState(showBezahlt);
    if (bezahltWarSichtbar !== showBezahlt) {
        setBezahltWarSichtbar(showBezahlt);
        if (!showBezahlt) setBezahlteItems([]);
    }
    useEffect(() => {
        if (showBezahlt) void loadBezahlte();
    }, [showBezahlt, loadBezahlte]);

    // Nach einem Haken beide Listen neu laden, damit die Rechnung in die richtige Liste wandert.
    const ladeAlles = useCallback(async () => {
        await Promise.all([loadData(), showBezahlt ? loadBezahlte() : Promise.resolve()]);
    }, [loadData, loadBezahlte, showBezahlt]);
    const neuLaden = useCallback(async () => {
        setLoading(true);
        setError(null);
        await ladeAlles();
    }, [ladeAlles]);

    // Group invoices with their reminders – nur die offenen zählen für Summen und Kennzahlen.
    const groupedInvoices = useMemo(() => gruppiereRechnungen(items), [items]);
    const bezahlteGruppen = useMemo(() => {
        if (!showBezahlt) return [];
        const offeneIds = new Set(items.map(i => i.id));
        return gruppiereRechnungen(bezahlteItems.filter(i => !offeneIds.has(i.id)));
    }, [items, bezahlteItems, showBezahlt]);

    // Calculate total sum
    const totalSum = useMemo(() => {
        return groupedInvoices.reduce((sum, { invoice }) => sum + (offenerBetragVon(invoice) ?? 0), 0);
    }, [groupedInvoices]);

    // KPI stats for Ausgangsrechnungen
    const kpiStats = useMemo(() => {
        const overdue = groupedInvoices.filter(({ invoice }) => {
            if (!invoice.faelligkeitsdatum) return false;
            const d = new Date(invoice.faelligkeitsdatum);
            const heute = new Date();
            heute.setHours(0, 0, 0, 0);
            d.setHours(0, 0, 0, 0);
            return d.getTime() < heute.getTime();
        }).length;
        const mitMahnung = groupedInvoices.filter(({ mahnungen }) => mahnungen.length > 0).length;
        const overdueSum = groupedInvoices
            .filter(({ invoice }) => {
                if (!invoice.faelligkeitsdatum) return false;
                const d = new Date(invoice.faelligkeitsdatum);
                const heute = new Date();
                heute.setHours(0, 0, 0, 0);
                d.setHours(0, 0, 0, 0);
                return d.getTime() < heute.getTime();
            })
            .reduce((sum, { invoice }) => sum + (offenerBetragVon(invoice) ?? 0), 0);
        return { overdue, mitMahnung, overdueSum };
    }, [groupedInvoices]);

    // Haken „Bezahlt“: Zeile während des Speicherns gesperrt, Fehler als Toast, danach neu laden.
    const { inArbeit: bezahltWirdGespeichert, speichern } = useHakenSpeichern(neuLaden);

    const toggleBezahlt = async (id: number, currentValue: boolean) => {
        let gespeichert = false;
        await speichern({
            id,
            senden: async () => {
                const res = await fetch(`/api/projekte/dokumente/${id}/bezahlt?bezahlt=${!currentValue}`, { method: 'PATCH' });
                gespeichert = res.ok;
                return res;
            },
            fehlertext: currentValue
                ? 'Die Rechnung konnte nicht wieder auf offen gesetzt werden.'
                : 'Die Rechnung konnte nicht als bezahlt markiert werden.',
        });
        if (!gespeichert) return;
        // Der Toast kann keine Knöpfe – deshalb der Hinweis, wo man den Haken zurücknimmt.
        if (currentValue) toast.success('Die Rechnung ist wieder offen.');
        else toast.success('Als bezahlt markiert. Über „Bezahlte anzeigen“ kannst du den Haken wieder herausnehmen.', 6000);
    };

    const drucken = useMahnungDruck(ladeAlles);
    const zumDrucken = zumDruckenAnzahl(groupedInvoices);
    const zeile = (gruppe: RechnungMitMahnungen, erledigt = false) => (
        <AusgangsrechnungZeile
            key={gruppe.invoice.id}
            gruppe={gruppe}
            erledigt={erledigt}
            inArbeit={bezahltWirdGespeichert.has(gruppe.invoice.id)}
            onBezahlt={toggleBezahlt}
            onVorschau={(url, title) => setPreviewDoc({ url, title })}
            drucken={drucken}
        />
    );

    return (
        <PageLayout
            ribbonCategory="Buchhaltung"
            title="Offene Posten"
            subtitle="Übersicht aller unbezahlten Rechnungen"
            actions={
                activeTab === 'ausgang' ? (
                    <Button variant="outline" size="sm" onClick={aktualisieren} disabled={loading}>
                        <RefreshCw className={`w-4 h-4 mr-1 ${loading ? 'animate-spin' : ''}`} />
                        Neu laden
                    </Button>
                ) : null
            }
        >
            {/* Tab Navigation */}
            <div className="animate-fadeInUp">
                <div className="flex gap-1 mb-5 border-b border-slate-200">
                    <button
                        onClick={() => setActiveTab('ausgang')}
                        className={`flex items-center gap-2 px-4 py-2.5 text-sm font-medium border-b-2 transition-colors ${activeTab === 'ausgang'
                            ? 'border-rose-500 text-rose-600'
                            : 'border-transparent text-slate-500 hover:text-slate-900 hover:border-slate-300'
                            }`}
                    >
                        <ArrowUpRight className="w-4 h-4" />
                        Ausgangsrechnungen
                    </button>
                    <button
                        onClick={() => setActiveTab('eingang')}
                        className={`flex items-center gap-2 px-4 py-2.5 text-sm font-medium border-b-2 transition-colors ${activeTab === 'eingang'
                            ? 'border-rose-500 text-rose-600'
                            : 'border-transparent text-slate-500 hover:text-slate-900 hover:border-slate-300'
                            }`}
                    >
                        <Building2 className="w-4 h-4" />
                        Eingangsrechnungen
                    </button>
                </div>
            </div>

            {/* Tab Content */}
            {activeTab === 'ausgang' ? (
                <>
                    {/* KPI Stats */}
                    <div className="grid grid-cols-2 sm:grid-cols-4 gap-3 mb-5 animate-fadeInUp delay-1">
                        <Card className="px-4 py-3 border-0 shadow-sm bg-white rounded-xl">
                            <div className="flex items-center gap-2.5">
                                <div className="p-1.5 bg-rose-50 rounded-lg">
                                    <Wallet className="w-4 h-4 text-rose-600" />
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
                                    <p className="text-[11px] text-slate-400 uppercase tracking-wide leading-none mb-0.5">Rechnungen</p>
                                    <p className="text-base font-bold text-slate-900">{groupedInvoices.length}</p>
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
                                    <p className="text-base font-bold text-red-600">{kpiStats.overdue}</p>
                                </div>
                            </div>
                        </Card>
                        <Card className="px-4 py-3 border-0 shadow-sm bg-white rounded-xl">
                            <div className="flex items-center gap-2.5">
                                <div className="p-1.5 bg-amber-50 rounded-lg">
                                    <BadgeAlert className="w-4 h-4 text-amber-500" />
                                </div>
                                <div>
                                    <p className="text-[11px] text-slate-400 uppercase tracking-wide leading-none mb-0.5">Mit Mahnung</p>
                                    <p className="text-base font-bold text-amber-700">{kpiStats.mitMahnung}</p>
                                </div>
                            </div>
                        </Card>
                    </div>

                    {/* Controls – wie bei den Eingangsrechnungen */}
                    <div className="flex items-center gap-1 mb-3 animate-fadeInUp delay-1">
                        <ZumDruckenHinweis anzahl={zumDrucken} />
                        <label className="ml-auto flex items-center gap-2 text-sm text-slate-600 cursor-pointer">
                            <input
                                type="checkbox"
                                checked={showBezahlt}
                                onChange={(e) => setShowBezahlt(e.target.checked)}
                                className="h-4 w-4 rounded border-slate-300 text-rose-600 focus:ring-rose-500"
                            />
                            Bezahlte anzeigen
                        </label>
                        <BezahlteAnzeigenInfo />
                    </div>

                    {/* Content */}
                    <div className="animate-fadeInUp delay-2">
                        {loading ? (
                            <Card className="p-8 text-center text-slate-500 border-0 shadow-sm rounded-xl">
                                <RefreshCw className="w-6 h-6 mx-auto mb-2 animate-spin text-rose-400" />
                                <p className="text-sm">Lade offene Posten...</p>
                            </Card>
                        ) : error ? (
                            <Card className="p-8 text-center text-red-500 border-0 shadow-sm rounded-xl">
                                <AlertTriangle className="w-8 h-8 mx-auto mb-2 text-red-300" />
                                <p className="text-sm">{error}</p>
                            </Card>
                        ) : groupedInvoices.length === 0 && bezahlteGruppen.length === 0 ? (
                            <Card className="p-8 text-center border-0 shadow-sm rounded-xl">
                                <FileText className="w-10 h-10 mx-auto mb-2 text-slate-300" />
                                <p className="text-sm font-medium text-slate-600">Keine offenen Rechnungen vorhanden</p>
                                <p className="text-xs mt-1 text-slate-400">Alle Rechnungen wurden bezahlt.</p>
                            </Card>
                        ) : (
                            <Card className="overflow-hidden border-0 shadow-sm rounded-xl">
                                <div className="overflow-x-auto">
                                    <table className="w-full">
                                        <thead>
                                            <tr className="bg-slate-50 border-b border-slate-200">
                                                <th className="px-2 py-2.5 2xl:px-3 text-left text-xs font-semibold uppercase tracking-wide text-slate-500">Projekt</th>
                                                <th className="px-2 py-2.5 2xl:px-3 text-left text-xs font-semibold uppercase tracking-wide text-slate-500">Kunde</th>
                                                <th className="px-2 py-2.5 2xl:px-3 text-left text-xs font-semibold uppercase tracking-wide text-slate-500">Rechnungsnr.</th>
                                                <th className="px-2 py-2.5 2xl:px-3 text-left text-xs font-semibold uppercase tracking-wide text-slate-500">Datum</th>
                                                <th className="px-2 py-2.5 2xl:px-3 text-left text-xs font-semibold uppercase tracking-wide text-slate-500">Versandt</th>
                                                <th className="px-2 py-2.5 2xl:px-3 text-left text-xs font-semibold uppercase tracking-wide text-slate-500">Fällig</th>
                                                <th className="px-2 py-2.5 2xl:px-3 text-left text-xs font-semibold uppercase tracking-wide text-slate-500">Tage</th>
                                                <th className="px-2 py-2.5 2xl:px-3 text-right text-xs font-semibold uppercase tracking-wide text-slate-500">Betrag</th>
                                                <th className="px-2 py-2.5 2xl:px-3 text-center text-xs font-semibold uppercase tracking-wide text-slate-500">Dokument</th>
                                                <th className="px-2 py-2.5 2xl:px-3 text-center text-xs font-semibold uppercase tracking-wide text-slate-500">
                                                    <span className="inline-flex items-center gap-1">
                                                        Status
                                                        <BezahltInfo />
                                                    </span>
                                                </th>
                                            </tr>
                                        </thead>
                                        <tbody className="divide-y divide-slate-100">
                                            {groupedInvoices.length === 0 ? (
                                                <tr>
                                                    <td colSpan={10} className="px-4 py-6 text-center text-sm text-slate-500">
                                                        Keine offenen Rechnungen vorhanden
                                                    </td>
                                                </tr>
                                            ) : groupedInvoices.map(gruppe => zeile(gruppe))}
                                        </tbody>
                                        {bezahlteGruppen.length > 0 && (
                                            <tbody className="divide-y divide-slate-100 border-t-2 border-slate-200" aria-label="Bezahlte Rechnungen">
                                                <tr className="bg-slate-50">
                                                    <th colSpan={10} scope="colgroup" className="px-4 py-2 text-left text-xs font-semibold uppercase tracking-wide text-slate-600">
                                                        <span className="inline-flex items-center gap-1.5">
                                                            <CheckCircle2 className="w-4 h-4" aria-hidden="true" />
                                                            Bezahlt (letzte 12 Monate) – zählt nicht zu den offenen Posten
                                                        </span>
                                                    </th>
                                                </tr>
                                                {bezahlteGruppen.map(gruppe => zeile(gruppe, true))}
                                            </tbody>
                                        )}
                                    </table>
                                </div>
                            </Card>
                        )}
                    </div>
                </>
            ) : (
                <EingangsrechnungenTab
                    onOpenPdf={(url, title) => setPreviewDoc({ url, title })}
                />
            )}

            {/* Document Preview Modal */}
            {previewDoc && (
                <DocumentPreviewModal doc={previewDoc} onClose={() => setPreviewDoc(null)} />
            )}
        </PageLayout>
    );
}
