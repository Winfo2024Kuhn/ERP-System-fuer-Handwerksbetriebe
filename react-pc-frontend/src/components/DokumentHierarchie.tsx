import { useState, useMemo, useEffect } from 'react';
import {
    Calendar,
    Check,
    ChevronDown,
    ChevronRight,
    Edit2,
    FileText,
    GitBranch,
    Lock,
    Mail,
    Plus,
    User,
    X,
} from 'lucide-react';
import { DokumentLoeschenDialog } from './dokument/DokumentLoeschenDialog';
import { GutschriftErstellenDialog } from './GutschriftErstellenDialog';
import { DokumentVerlaufDrawer } from './dokument/DokumentVerlaufDrawer';
import { useNeueRechnungAusStorno } from '../features/ausgangsdokumente/useNeueRechnungAusStorno';
import { oeffneDokumentImEditor } from '../features/ausgangsdokumente/dokumentOeffnen';
import { DokumentAktionsMenue } from '../features/ausgangsdokumente/DokumentAktionsMenue';
import { loeschbarInAnfrage } from '../features/ausgangsdokumente/aktionsMenueRegeln';
import { vorgaengerTypIn } from '../features/ausgangsdokumente/stornoRegeln';
import { ErsatzHinweis } from '../features/ausgangsdokumente/ErsatzHinweis';
import { Button } from './ui/button';
import { cn } from '../lib/utils';
import { hatAktivesBasisdokument } from '../lib/basisdokumente';
import { Dialog, DialogContent, DialogHeader, DialogTitle } from './ui/dialog';
import type {
    AusgangsGeschaeftsDokument,
    AusgangsGeschaeftsDokumentTyp,
} from '../types';
import { AUSGANGS_GESCHAEFTSDOKUMENT_TYPEN } from '../types';

// ============ Farbkonfiguration ============

const TYP_COLORS: Record<string, string> = {
    'ANGEBOT': 'bg-blue-50 text-blue-700 border-blue-200',
    'AUFTRAGSBESTAETIGUNG': 'bg-purple-50 text-purple-700 border-purple-200',
    'RECHNUNG': 'bg-rose-50 text-rose-700 border-rose-200',
    'TEILRECHNUNG': 'bg-rose-50 text-rose-600 border-rose-200',
    'ABSCHLAGSRECHNUNG': 'bg-orange-50 text-orange-700 border-orange-200',
    'SCHLUSSRECHNUNG': 'bg-rose-100 text-rose-800 border-rose-300',
    'GUTSCHRIFT': 'bg-green-50 text-green-700 border-green-200',
    'STORNO': 'bg-red-50 text-red-700 border-red-200',
};

const formatCurrency = (val: number | null | undefined) =>
    val !== null && val !== undefined
        ? new Intl.NumberFormat('de-DE', { style: 'currency', currency: 'EUR' }).format(val)
        : '-';

// ============ Baum-Typen ============

type DokumentTreeNode = {
    dok: AusgangsGeschaeftsDokument;
    children: DokumentTreeNode[];
    depth: number;
};

// ============ Props ============

// ============ DokumentHierarchie Props ============

interface DokumentHierarchieProps {
    ausgangsDokumente: AusgangsGeschaeftsDokument[];
    projektId?: number;
    anfrageId?: number;
    /** Wenn gesetzt, werden nur diese Dokumenttypen im Erstellen-Dialog anfragenn */
    allowedTypes?: AusgangsGeschaeftsDokumentTyp[];
    onRefresh: () => void;
}

export function DokumentHierarchie({
    ausgangsDokumente,
    projektId,
    anfrageId,
    allowedTypes,
    onRefresh,
}: DokumentHierarchieProps) {
    // URL-Param für den Dokument-Editor: projektId oder anfrageId
    const editorParam = projektId ? `projektId=${projektId}` : `anfrageId=${anfrageId}`;
    const [actionMenuId, setActionMenuId] = useState<number | null>(null);
    // Hier wird nicht storniert, nur aus einer stornierten Rechnung eine neue angelegt.
    const editorKontext = { projektId, anfrageId };
    const neueRechnung = useNeueRechnungAusStorno({ kontext: editorKontext, neuLaden: onRefresh });
    /** Rechnung, zu der gerade eine Gutschrift angelegt wird (Dialog offen). */
    const [gutschriftRechnung, setGutschriftRechnung] = useState<AusgangsGeschaeftsDokument | null>(null);
    const [collapsedIds, setCollapsedIds] = useState<Set<number>>(new Set());

    // Lösch-Dialog mit GoBD-konformer Begründung
    const [showDeleteDialog, setShowDeleteDialog] = useState(false);
    const [deleteDokument, setDeleteDokument] = useState<AusgangsGeschaeftsDokument | null>(null);

    // Audit-Verlauf Drawer (Steuerprüfung)
    const [showVerlaufDrawer, setShowVerlaufDrawer] = useState(false);
    const [verlaufDokument, setVerlaufDokument] = useState<AusgangsGeschaeftsDokument | null>(null);

    // Dokumenttyp-Dialog
    const [showDokumentTypDialog, setShowDokumentTypDialog] = useState(false);

    // Freigabe-Status pro Dokument-ID (digital angenommen / wartet / abgelaufen)
    type FreigabeStatusKurz = {
        status: 'PENDING' | 'ACCEPTED' | 'EXPIRED' | 'REVOKED';
        dokumentArt: string;
        dokumentNummer: string;
        akzeptiertAm: string | null;
        ablaufDatum: string;
    };
    const [freigabeStatus, setFreigabeStatus] = useState<Record<number, FreigabeStatusKurz>>({});

    const freigabeIdsParam = ausgangsDokumente
        .map(d => d.id)
        .filter((id): id is number => typeof id === 'number')
        .join(',');

    // Keine Dokumente mehr: Freigabe-Status beim Rendern leeren.
    const [freigabeIdsVorher, setFreigabeIdsVorher] = useState(freigabeIdsParam);
    if (freigabeIdsParam !== freigabeIdsVorher) {
        setFreigabeIdsVorher(freigabeIdsParam);
        if (!freigabeIdsParam) setFreigabeStatus({});
    }

    // Auch bei gleichen Ids neu laden, wenn die Dokumentliste neu geladen wurde
    // (der Freigabe-Status kann sich inzwischen geändert haben).
    useEffect(() => {
        if (!freigabeIdsParam) return;
        fetch(`/api/ausgangs-dokumente/freigabe-status?ids=${encodeURIComponent(freigabeIdsParam)}`)
            .then(res => (res.ok ? res.json() : {}))
            .then(data => setFreigabeStatus(data || {}))
            .catch(() => setFreigabeStatus({}));
    }, [freigabeIdsParam, ausgangsDokumente]);

    // Prüfen ob bereits ein aktives Basisdokument (Root ohne Vorgänger, nicht storniert) existiert
    const hasBasisdokument = useMemo(
        () => hatAktivesBasisdokument(ausgangsDokumente),
        [ausgangsDokumente]
    );

    // ============ Baum aufbauen ============

    const tree = useMemo<DokumentTreeNode[]>(() => {
        if (ausgangsDokumente.length === 0) return [];

        const byId = new Map(ausgangsDokumente.map(d => [d.id, d]));
        const childrenMap = new Map<number, AusgangsGeschaeftsDokument[]>();
        const rootDocs: AusgangsGeschaeftsDokument[] = [];

        for (const dok of ausgangsDokumente) {
            if (dok.vorgaengerId && byId.has(dok.vorgaengerId)) {
                const existing = childrenMap.get(dok.vorgaengerId) || [];
                existing.push(dok);
                childrenMap.set(dok.vorgaengerId, existing);
            } else {
                rootDocs.push(dok);
            }
        }

        const build = (dok: AusgangsGeschaeftsDokument, depth: number): DokumentTreeNode => ({
            dok,
            children: (childrenMap.get(dok.id) || []).map(c => build(c, depth + 1)),
            depth,
        });

        return rootDocs.map(d => build(d, 0));
    }, [ausgangsDokumente]);

    // ============ Knoten ein-/ausklappen ============

    const toggleCollapse = (id: number) => {
        setCollapsedIds(prev => {
            const next = new Set(prev);
            if (next.has(id)) next.delete(id);
            else next.add(id);
            return next;
        });
    };

    // ============ Einzelne Dokument-Zeile rendern ============

    const renderNode = (node: DokumentTreeNode): React.ReactNode => {
        const { dok, children, depth } = node;
        const typConfig = AUSGANGS_GESCHAEFTSDOKUMENT_TYPEN.find(t => t.value === dok.typ);
        const hasChildren = children.length > 0;
        const isCollapsed = collapsedIds.has(dok.id);

        return (
            <div key={dok.id}>
                <div
                    className={cn(
                        'bg-white rounded-xl border border-slate-200 p-4 hover:border-rose-300 hover:shadow-md transition-all cursor-pointer group relative'
                    )}
                    style={{ marginLeft: depth * 28 }}
                    onClick={() => setActionMenuId(actionMenuId === dok.id ? null : dok.id)}
                    onDoubleClick={() => window.open(`/dokument-editor?${editorParam}&dokumentId=${dok.id}`, '_blank')}
                    title="Klick für Aktionen, Doppelklick zum Öffnen"
                >
                    {/* Verbindungslinie links */}
                    {depth > 0 && (
                        <div
                            className="absolute -left-3 top-1/2 w-3 border-t border-slate-300"
                            style={{ marginLeft: 0 }}
                        />
                    )}

                    {/* Storniert-Optik nur am Inhalt: das Aktionsmenü bleibt voll lesbar. */}
                    <div className={cn('flex items-start justify-between gap-4', dok.storniert && 'opacity-60')}>
                        <div className="flex-1 min-w-0">
                            <div className="flex items-center gap-2 mb-1">
                                {/* Collapse button */}
                                {hasChildren && (
                                    <button
                                        onClick={(e) => { e.stopPropagation(); toggleCollapse(dok.id); }}
                                        className="w-5 h-5 flex items-center justify-center text-slate-400 hover:text-rose-600 transition-colors"
                                    >
                                        {isCollapsed
                                            ? <ChevronRight className="w-4 h-4" />
                                            : <ChevronDown className="w-4 h-4" />
                                        }
                                    </button>
                                )}
                                {!hasChildren && depth > 0 && (
                                    <GitBranch className="w-4 h-4 text-slate-300 rotate-180" />
                                )}

                                <span className={cn(
                                    "text-xs font-medium px-2 py-0.5 rounded-full border",
                                    TYP_COLORS[dok.typ] || 'bg-slate-50 text-slate-700 border-slate-200'
                                )}>
                                    {typConfig?.label || dok.typ}
                                {dok.typ === 'ABSCHLAGSRECHNUNG' && (dok as unknown as { abschlagsNummer?: number }).abschlagsNummer
                                    ? ` #${(dok as unknown as { abschlagsNummer?: number }).abschlagsNummer}` : ''}
                                </span>

                                {dok.storniert && (
                                    <span className="text-xs font-medium px-2 py-0.5 rounded-full bg-red-100 text-red-700 border border-red-200">
                                        Storniert
                                    </span>
                                )}
                                {!dok.storniert && dok.gebucht && (
                                    <span className="text-xs font-medium px-2 py-0.5 rounded-full bg-green-100 text-green-700 border border-green-200">
                                        <Lock className="w-3 h-3 inline-block mr-1" />
                                        Gebucht
                                    </span>
                                )}
                                {!dok.storniert && !dok.gebucht && !dok.digitalAngenommen && (
                                    <span className="text-xs font-medium px-2 py-0.5 rounded-full bg-amber-100 text-amber-700 border border-amber-200">
                                        Entwurf
                                    </span>
                                )}
                                {!dok.storniert && dok.digitalAngenommen && (
                                    <span className="text-xs font-medium px-2 py-0.5 rounded-full bg-emerald-100 text-emerald-700 border border-emerald-200">
                                        <Lock className="w-3 h-3 inline-block mr-1" />
                                        Verbindlich
                                    </span>
                                )}
                                {(() => {
                                    const fr = freigabeStatus[dok.id];
                                    if (!fr) return null;
                                    const formatShort = (iso: string | null) => {
                                        if (!iso) return '';
                                        try {
                                            return new Date(iso).toLocaleDateString('de-DE', { day: '2-digit', month: '2-digit', year: '2-digit' });
                                        } catch { return ''; }
                                    };
                                    if (fr.status === 'ACCEPTED') {
                                        return (
                                            <span
                                                title={`Digital angenommen am ${formatShort(fr.akzeptiertAm)}`}
                                                className="inline-flex items-center gap-1 text-xs font-semibold px-2 py-0.5 rounded-full bg-emerald-50 text-emerald-700 border border-emerald-200"
                                            >
                                                <Check className="w-3 h-3" />
                                                Angenommen · {formatShort(fr.akzeptiertAm)}
                                            </span>
                                        );
                                    }
                                    if (fr.status === 'PENDING') {
                                        return (
                                            <span
                                                title={`Freigabe-Link an Kunden versendet, gültig bis ${formatShort(fr.ablaufDatum)}`}
                                                className="inline-flex items-center gap-1 text-xs font-semibold px-2 py-0.5 rounded-full bg-amber-50 text-amber-700 border border-amber-200"
                                            >
                                                <Mail className="w-3 h-3" />
                                                Wartet auf Kunde
                                            </span>
                                        );
                                    }
                                    if (fr.status === 'EXPIRED' || fr.status === 'REVOKED') {
                                        return (
                                            <span
                                                title="Freigabe-Link nicht mehr gültig"
                                                className="inline-flex items-center gap-1 text-xs font-semibold px-2 py-0.5 rounded-full bg-slate-100 text-slate-500 border border-slate-200"
                                            >
                                                <X className="w-3 h-3" />
                                                Link {fr.status === 'EXPIRED' ? 'abgelaufen' : 'zurückgezogen'}
                                            </span>
                                        );
                                    }
                                    return null;
                                })()}
                            </div>
                            <p className="font-semibold text-slate-900 group-hover:text-rose-700 transition-colors">
                                {dok.dokumentNummer}
                            </p>
                            {dok.betreff && (
                                <p className="text-sm text-slate-600 truncate mt-0.5">{dok.betreff}</p>
                            )}
                            <div className="flex items-center gap-4 mt-2 text-xs text-slate-400">
                                <span>
                                    <Calendar className="w-3 h-3 inline-block mr-1" />
                                    {new Date(dok.datum).toLocaleDateString('de-DE')}
                                </span>
                                {dok.kundenName && (
                                    <span>
                                        <User className="w-3 h-3 inline-block mr-1" />
                                        {dok.kundenName}
                                    </span>
                                )}
                                {dok.erstelltVonName && (
                                    <span title="Erstellt von">
                                        <Edit2 className="w-3 h-3 inline-block mr-1" />
                                        {dok.erstelltVonName}
                                    </span>
                                )}
                                {dok.vorgaengerNummer && (
                                    <span className="text-slate-400" title="Basisdokument">
                                        ← {dok.vorgaengerNummer}
                                    </span>
                                )}
                            </div>
                        </div>
                        <div className="text-right shrink-0">
                            {dok.betragNetto !== undefined && dok.betragNetto !== null ? (
                                <>
                                    <p className="text-lg font-bold text-slate-900">
                                        {formatCurrency(dok.betragNetto)}
                                    </p>
                                    <p className="text-xs text-slate-400">netto</p>
                                    {dok.betragBrutto !== undefined && dok.betragBrutto !== null && (
                                        <>
                                            <p className="text-sm font-semibold text-slate-600 mt-0.5">
                                                {formatCurrency(dok.betragBrutto)}
                                            </p>
                                            <p className="text-xs text-slate-400">brutto</p>
                                        </>
                                    )}
                                </>
                            ) : null}
                        </div>
                    </div>
                    {/* Außerhalb des verblassten Inhalts: bleibt an stornierten Karten voll lesbar. */}
                    <ErsatzHinweis dok={dok} onOeffnen={(id) => oeffneDokumentImEditor(id, editorKontext)} />

                    {/* Aktionsmenü. In der Anfrage entstehen keine Folgedokumente (AB und Rechnungen nur
                        im Projekt) und es wird nicht storniert. Rechnungen, Gutschriften und Stornos aus dem
                        Projekt erscheinen hier trotzdem, wenn sie am Angebot der Anfrage hängen (sie erben
                        die Anfrage vom Vorgänger); daher Gutschrift, neue Rechnung und Ersatz-Hinweis. */}
                    {actionMenuId === dok.id && (
                        <DokumentAktionsMenue
                            dok={dok}
                            onSchliessen={() => setActionMenuId(null)}
                            onOeffnen={() => oeffneDokumentImEditor(dok.id, editorKontext)}
                            onGutschrift={setGutschriftRechnung}
                            neueRechnung={{
                                vorgaengerTyp: vorgaengerTypIn(dok, ausgangsDokumente),
                                laeuft: neueRechnung.laeuftFuer === dok.id,
                                onAnlegen: neueRechnung.anlegen,
                                onOeffnen: (id) => oeffneDokumentImEditor(id, editorKontext),
                            }}
                            onVerlauf={(d) => { setVerlaufDokument(d); setShowVerlaufDrawer(true); }}
                            loeschbar={loeschbarInAnfrage(dok)}
                            onLoeschen={(d) => { setDeleteDokument(d); setShowDeleteDialog(true); }}
                        />
                    )}
                </div>

                {/* Kinder rekursiv rendern */}
                {hasChildren && !isCollapsed && (
                    <div className="relative ml-3 pl-3 border-l-2 border-slate-200">
                        {children.map(child => renderNode(child))}
                    </div>
                )}
            </div>
        );
    };

    // ============ Render ============

    return (
        <div className="space-y-6">
            <div>
                <div className="flex items-center justify-between mb-4">
                    <h3 className="text-lg font-medium text-slate-900">Geschäftsdokumente</h3>
                    <div className="flex items-center gap-3">
                        <span className="text-sm text-slate-500">
                            {ausgangsDokumente.length} Dokument{ausgangsDokumente.length !== 1 ? 'e' : ''}
                        </span>
                        <Button
                            size="sm"
                            className="bg-rose-600 text-white hover:bg-rose-700 disabled:opacity-50 disabled:cursor-not-allowed"
                            onClick={() => setShowDokumentTypDialog(true)}
                            disabled={hasBasisdokument}
                            title={hasBasisdokument ? 'Es existiert bereits ein Basisdokument' : undefined}
                        >
                            <Plus className="w-4 h-4 mr-1" /> Dokument erstellen
                        </Button>
                    </div>
                </div>

                {tree.length > 0 ? (
                    <div className="grid gap-3">
                        {tree.map(node => renderNode(node))}
                    </div>
                ) : (
                    <div className="flex flex-col items-center justify-center py-8 text-slate-500 bg-slate-50 rounded-lg border border-dashed border-slate-200">
                        <FileText className="w-10 h-10 text-slate-300 mb-2" />
                        <p className="text-sm">Keine Geschäftsdokumente vorhanden.</p>
                        <p className="text-xs text-slate-400 mt-1">Klicken Sie oben auf "Dokument erstellen"</p>
                    </div>
                )}
            </div>

            {/* Dokumenttyp Auswahl Dialog */}
            <Dialog open={showDokumentTypDialog} onOpenChange={setShowDokumentTypDialog}>
                <DialogContent className="sm:max-w-lg">
                    <DialogHeader>
                        <DialogTitle className="text-lg font-bold text-slate-900">Dokument erstellen</DialogTitle>
                        <p className="text-sm text-slate-500">Welche Art von Dokument möchten Sie erstellen?</p>
                    </DialogHeader>
                    <div className="grid grid-cols-2 gap-3 py-4">
                        {AUSGANGS_GESCHAEFTSDOKUMENT_TYPEN
                            .filter(typ => {
                                const defaultTypes = ['ANGEBOT', 'RECHNUNG', 'AUFTRAGSBESTAETIGUNG'];
                                const allowed = allowedTypes || defaultTypes;
                                return allowed.includes(typ.value as AusgangsGeschaeftsDokumentTyp);
                            })
                            .map(typ => {
                                const isBaseType = typ.value === 'ANGEBOT' || typ.value === 'AUFTRAGSBESTAETIGUNG';
                                const disabled = isBaseType && hasBasisdokument;
                                return (
                                    <button
                                        key={typ.value}
                                        onClick={() => {
                                            if (disabled) return;
                                            setShowDokumentTypDialog(false);
                                            window.open(`/dokument-editor?${editorParam}&dokumentTyp=${typ.value}`, '_blank');
                                        }}
                                        disabled={disabled}
                                        className={`flex items-center gap-3 p-4 rounded-xl border transition-all text-left group ${
                                            disabled
                                                ? 'border-slate-100 bg-slate-50 opacity-50 cursor-not-allowed'
                                                : 'border-slate-200 hover:border-rose-300 hover:bg-rose-50'
                                        }`}
                                        title={disabled ? 'Es existiert bereits ein Basisdokument' : undefined}
                                    >
                                        <div className={`flex-shrink-0 w-10 h-10 rounded-lg flex items-center justify-center transition-colors ${
                                            disabled ? 'bg-slate-100 text-slate-400' : 'bg-rose-100 text-rose-600 group-hover:bg-rose-200'
                                        }`}>
                                            <FileText className="w-5 h-5" />
                                        </div>
                                        <span className={`font-medium transition-colors ${
                                            disabled ? 'text-slate-400' : 'text-slate-700 group-hover:text-rose-700'
                                        }`}>
                                            {typ.label}
                                        </span>
                                    </button>
                                );
                            })}
                    </div>
                </DialogContent>
            </Dialog>

            <GutschriftErstellenDialog
                rechnung={gutschriftRechnung}
                projektId={projektId}
                anfrageId={anfrageId}
                onClose={() => setGutschriftRechnung(null)}
                onErstellt={() => onRefresh()}
            />

            {/* GoBD-konformer Lösch-Dialog (Dropdown + Pflicht-Begründung) */}
            <DokumentLoeschenDialog
                open={showDeleteDialog}
                onOpenChange={(open) => {
                    setShowDeleteDialog(open);
                    if (!open) setDeleteDokument(null);
                }}
                dokumentId={deleteDokument?.id}
                dokumentNummer={deleteDokument?.dokumentNummer}
                onDeleted={() => {
                    onRefresh();
                    setDeleteDokument(null);
                }}
            />

            {/* Verlauf: Stände und Audit-Protokoll für Steuerprüfung */}
            <DokumentVerlaufDrawer
                open={showVerlaufDrawer}
                onOpenChange={(open) => {
                    setShowVerlaufDrawer(open);
                    if (!open) setVerlaufDokument(null);
                }}
                dokumentId={verlaufDokument?.id}
                dokumentNummer={verlaufDokument?.dokumentNummer}
                dokument={verlaufDokument}
                onWiederhergestellt={onRefresh}
            />
        </div>
    );
}
