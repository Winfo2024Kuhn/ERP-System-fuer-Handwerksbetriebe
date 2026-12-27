import React, { useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { ChevronLeft, ChevronRight, MapPin, Plus, RefreshCw } from 'lucide-react';
import { Button } from '../components/ui/button';
import { useToast } from '../components/ui/toast';
import { PageLayout } from '../components/layout/PageLayout';
import { useOptionalAuth } from '../auth/AuthContext';
import { type KundeDetail } from '../types';
import { KundenDetailView } from '../features/kunden/KundenDetailView';
import { KundenFilterLeiste } from '../features/kunden/KundenFilterLeiste';
import { KundenFormular } from '../features/kunden/KundenFormular';
import { KundenKarte } from '../features/kunden/KundenKarte';
import { useKundenListe } from '../features/kunden/useKundenListe';

const EMPTY_KUNDE: KundeDetail = {
    id: 0,
    kundennummer: '',
    name: '',
    anrede: '',
    geburtstag: null,
    strasse: '',
    plz: '',
    ort: '',
    telefon: '',
    mobiltelefon: '',
    zahlungsziel: 8,
    kundenEmails: []
};

/** Lädt die vollständige Kundenakte (Projekte, Dokumente, E-Mails, Kennzahlen). */
const ladeDetail = async (kundeId: number | string): Promise<KundeDetail | null> => {
    try {
        const res = await fetch(`/api/kunden/${kundeId}`);
        return res.ok ? await res.json() : null;
    } catch {
        return null;
    }
};

type ViewMode = 'list' | 'detail';

/** Seite „Kunden“: setzt Übersicht, Formular und Kundenakte zusammen. Teile in `features/kunden/`. */
export const Kundeneditor: React.FC = () => {
    const toast = useToast();
    const [searchParams, setSearchParams] = useSearchParams();
    const [viewMode, setViewMode] = useState<ViewMode>('list');
    const [selectedKunde, setSelectedKunde] = useState<KundeDetail | null>(null);
    const [editingKunde, setEditingKunde] = useState<KundeDetail | null>(null);
    const [isCreating, setIsCreating] = useState(false);
    const istAdmin = useOptionalAuth()?.isAdmin === true;
    const liste = useKundenListe();
    const { setLoading, neuLaden } = liste;

    // Deep-link `?kundeId=123`: merkt sich die zuletzt geöffnete Kennung, damit „Akte öffnen“
    // im Anruf-Fenster auch dann zum richtigen Kunden führt, wenn schon eine andere Akte offen ist.
    const lastDeepLinkId = useRef<string | null>(null);
    useEffect(() => {
        const kundeIdParam = searchParams.get('kundeId');
        if (!kundeIdParam || kundeIdParam === lastDeepLinkId.current) return;
        const kundeId = Number(kundeIdParam);
        if (isNaN(kundeId) || !kundeId) return;
        lastDeepLinkId.current = kundeIdParam;
        (async () => {
            try {
                setLoading(true);
                const res = await fetch(`/api/kunden/${kundeId}`);
                if (!res.ok) throw new Error('Fehler beim Laden der Details');
                const data: KundeDetail = await res.json();
                setSelectedKunde(data);
                setViewMode('detail');
            } catch (err) {
                console.error('Deep-link load error', err);
            } finally {
                setLoading(false);
            }
        })();
    }, [searchParams, setLoading]);

    const handleCreate = () => {
        setEditingKunde({ ...EMPTY_KUNDE });
        setIsCreating(true);
    };

    const zeigeDetail = (kunde: KundeDetail) => {
        setSelectedKunde(kunde);
        setViewMode('detail');
        lastDeepLinkId.current = String(kunde.id);
        setSearchParams({ kundeId: String(kunde.id) }, { replace: true });
    };

    const handleOpenDetail = async (kunde: KundeDetail) => {
        setLoading(true);
        try {
            // Ohne volle Akte zeigen wir wenigstens die Daten aus der Liste.
            zeigeDetail((await ladeDetail(kunde.id)) ?? kunde);
        } finally {
            setLoading(false);
        }
    };

    const handleBestehendenOeffnen = async (kundeId: number) => {
        setLoading(true);
        try {
            const detail = await ladeDetail(kundeId);
            if (detail) {
                // Formular erst jetzt schließen: Klappt das Laden nicht, bleibt das Eingetippte stehen.
                setEditingKunde(null);
                setIsCreating(false);
                zeigeDetail(detail);
            } else {
                toast.error('Der vorhandene Kunde konnte nicht geöffnet werden.');
            }
        } finally {
            setLoading(false);
        }
    };

    const handleBackToList = () => {
        lastDeepLinkId.current = null;
        setViewMode('list');
        setSelectedKunde(null);
        setSearchParams({}, { replace: true });
    };

    const handleGeloescht = () => {
        handleBackToList();
        neuLaden();
    };

    const handleGesperrt = (aktualisiert: KundeDetail) => {
        setSelectedKunde(prev => (prev && prev.id !== aktualisiert.id) ? prev : aktualisiert);
        neuLaden();
    };

    // Mehrere schnelle Wechsel des Hauptansprechpartners: Nur die letzte Antwort zählt.
    const neuLadeRunde = useRef(0);
    const handleAkteNeuLaden = async () => {
        if (!selectedKunde) return;
        const { id } = selectedKunde;
        const runde = ++neuLadeRunde.current;
        const detail = await ladeDetail(id);
        if (runde !== neuLadeRunde.current) return;
        if (!detail) {
            toast.error('Der Kunde konnte nicht neu geladen werden. Name und Anrede oben sind noch der alte Stand.');
            return;
        }
        setSelectedKunde(prev => (prev?.id === id ? detail : prev));
        neuLaden();
    };

    // Immer die volle Akte bearbeiten: Der Listeneintrag hat z. B. keinen Geburtstag, Speichern würde ihn löschen.
    const handleEditFromDetail = async () => {
        if (!selectedKunde) return;
        setLoading(true);
        try {
            const detail = await ladeDetail(selectedKunde.id);
            if (!detail) {
                toast.error('Kunde konnte nicht zum Bearbeiten geladen werden.');
                return;
            }
            setEditingKunde(detail);
            setIsCreating(false);
        } finally {
            setLoading(false);
        }
    };

    const handleSave = async (saved: KundeDetail) => {
        setEditingKunde(null);
        setIsCreating(false);
        if (isCreating) liste.setPage(0);
        neuLaden();
        if (viewMode === 'detail') {
            // Die Antwort aufs Speichern enthält nur die Stammdaten. Damit Projekte,
            // Dokumente und Kennzahlen stehen bleiben, die ganze Akte neu laden.
            const detail = await ladeDetail(saved.id);
            // Hat der Nutzer inzwischen eine andere Akte geöffnet, bleibt die stehen.
            setSelectedKunde(prev => (prev && prev.id !== saved.id) ? prev : (detail ?? { ...(prev ?? saved), ...saved }));
        }
    };

    const handleCancel = () => {
        setEditingKunde(null);
        setIsCreating(false);
    };

    const formular = editingKunde && (
        <KundenFormular
            kunde={editingKunde}
            isCreating={isCreating}
            onSave={handleSave}
            onCancel={handleCancel}
            onBestehendenOeffnen={handleBestehendenOeffnen}
        />
    );

    if (viewMode === 'detail' && selectedKunde) {
        return (
            <>
                <KundenDetailView
                    kunde={selectedKunde}
                    onBack={handleBackToList}
                    onEdit={handleEditFromDetail}
                    istAdmin={istAdmin}
                    onGeloescht={handleGeloescht}
                    onGesperrt={handleGesperrt}
                    onNeuLaden={() => void handleAkteNeuLaden()}
                />
                {formular}
            </>
        );
    }

    return (
        <PageLayout
            ribbonCategory="Stammdaten"
            title="KUNDENÜBERSICHT"
            subtitle="Kunden anlegen, bearbeiten und verwalten."
            actions={
                <>
                    <Button size="sm" className="bg-rose-600 text-white hover:bg-rose-700" onClick={handleCreate}>
                        <Plus className="w-4 h-4 mr-2" />
                        Neuer Kunde
                    </Button>
                    <Button variant="outline" size="sm" onClick={neuLaden}>
                        <RefreshCw className="w-4 h-4 mr-2" />
                        Neu laden
                    </Button>
                </>
            }
        >
            <KundenFilterLeiste
                filter={liste.filters}
                onAendern={liste.filterAendern}
                // Der Knopf startet keinen zweiten, konkurrierenden Request; gefiltert wird schon beim Tippen.
                onSenden={() => liste.setPage(0)}
                onZuruecksetzen={liste.filterZuruecksetzen}
                istAdmin={istAdmin}
            />

            {liste.loading ? (
                <div className="text-center py-8 text-slate-500">Kunden werden geladen...</div>
            ) : liste.kunden.length === 0 ? (
                <div className="bg-white p-8 rounded-2xl text-center text-slate-500 border-dashed border-2">
                    <MapPin className="w-10 h-10 mx-auto mb-2 text-rose-200" />
                    Keine Kunden gefunden.
                </div>
            ) : (
                // Bei 1440 drei breitere Karten (Platz für den zweizeiligen Titel), ab 1536 vier.
                <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 2xl:grid-cols-4 gap-4">
                    {liste.kunden.map(kunde => (
                        <KundenKarte key={kunde.id} kunde={kunde} onSelect={() => handleOpenDetail(kunde)} />
                    ))}
                </div>
            )}

            <div className="flex flex-col md:flex-row md:items-center justify-between gap-3">
                <p className="text-sm text-gray-600">{liste.statusText}</p>
                <div className="flex gap-2 justify-end">
                    <Button variant="outline" size="sm" disabled={liste.page === 0} onClick={() => liste.setPage(p => Math.max(0, p - 1))}>
                        <ChevronLeft className="w-4 h-4" /> zurück
                    </Button>
                    <Button variant="outline" size="sm" disabled={liste.page >= liste.totalPages - 1} onClick={() => liste.setPage(p => p + 1)}>
                        Weiter <ChevronRight className="w-4 h-4" />
                    </Button>
                </div>
            </div>

            {formular}
        </PageLayout>
    );
};

export default Kundeneditor;
