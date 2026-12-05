import { useState } from 'react';
import { PageLayout } from '../components/layout/PageLayout';
import { DetailLayout } from '../components/DetailLayout';
import { useConfirm } from '../components/ui/confirm-dialog';
import { useToast } from '../components/ui/toast';
import { useAuth } from '../auth/AuthContext';
import { useZeiterfassungSichtbarkeit } from '../features/zeiterfassung/useZeiterfassungSichtbarkeit';
import { ArbeitszeitDialog } from '../features/mitarbeiter/ArbeitszeitDialog';
import { MitarbeiterBearbeitenDialog } from '../features/mitarbeiter/MitarbeiterBearbeitenDialog';
import { MitarbeiterDetailKopf } from '../features/mitarbeiter/MitarbeiterDetailKopf';
import { MitarbeiterReiter } from '../features/mitarbeiter/MitarbeiterReiter';
import { useDarfLohnSehen } from '../features/mitarbeiter/useDarfLohnSehen';
import { MitarbeiterSeitenInfo } from '../features/mitarbeiter/MitarbeiterSeitenInfo';
import { MitarbeiterUebersicht } from '../features/mitarbeiter/MitarbeiterUebersicht';
import { QrCodeDialog } from '../features/mitarbeiter/QrCodeDialog';
import { antwortFehler, mitarbeiterEntwurf, mitarbeiterPayload, type MitarbeiterEntwurf } from '../features/mitarbeiter/mitarbeiterEntwurf';
import { MITARBEITER_API, type Mitarbeiter, type MitarbeiterReiterId } from '../features/mitarbeiter/mitarbeiterTypen';
import { useAnmeldeCode } from '../features/mitarbeiter/useAnmeldeCode';
import { useLohnabrechnungen } from '../features/mitarbeiter/useLohnabrechnungen';
import { useMitarbeiterAusLink } from '../features/mitarbeiter/useMitarbeiterAusLink';
import { useMitarbeiterDokumente, useMitarbeiterNotizen } from '../features/mitarbeiter/useMitarbeiterAkte';
import { useMitarbeiterListe } from '../features/mitarbeiter/useMitarbeiterListe';
import { useZeitkonto } from '../features/mitarbeiter/useZeitkonto';
import type { ZeitkontoStatus } from '../types/zeitkonto';

/**
 * Seite „Mitarbeiter“: setzt nur Übersicht, Detailansicht, Dialoge und Hooks zusammen.
 * Teile und Logik liegen in `features/mitarbeiter/`; dort erweitern, nicht hier.
 */
export default function MitarbeiterEditor() {
    const confirmDialog = useConfirm();
    const toast = useToast();
    const { isAdmin, user } = useAuth();
    // Arbeitszeit und Zeitkonto gehören zur Zeiterfassung: ohne Recht wird nichts geladen oder angezeigt (null = wird geprüft).
    const darfZeiterfassung = useZeiterfassungSichtbarkeit();
    const { mitarbeiter, setMitarbeiter, abteilungen, ladeMitarbeiter } = useMitarbeiterListe();
    const [view, setView] = useState<'LIST' | 'DETAIL'>('LIST');
    const [selectedMitarbeiter, setSelectedMitarbeiter] = useState<Mitarbeiter | null>(null);
    const [isDialogOpen, setIsDialogOpen] = useState(false);
    const [formData, setFormData] = useState<MitarbeiterEntwurf>({});
    const [activeTab, setActiveTab] = useState<MitarbeiterReiterId>('dokumente');
    const [isQrModalOpen, setIsQrModalOpen] = useState(false);
    // Link aus dem Stundensatz-Rechner: Feld, das im Bearbeiten-Dialog den Fokus bekommt.
    const [fokusFeld, setFokusFeld] = useState<string | null>(null);
    const dokumente = useMitarbeiterDokumente();
    const notizen = useMitarbeiterNotizen();
    const darfLohnSehen = useDarfLohnSehen() === true;
    const lohnabrechnungen = useLohnabrechnungen(activeTab === 'lohnabrechnungen', darfLohnSehen, selectedMitarbeiter);
    // Mit dem Anmelde-Code meldet man sich in der Handy-App als dieser Mitarbeiter an:
    // nur Admins und der Mitarbeiter selbst sehen QR-Code und Code.
    const darfAnmeldeCodeSehen = !!selectedMitarbeiter
        && (isAdmin || user?.mitarbeiter?.id === selectedMitarbeiter.id);

    const aendereMitarbeiter = (id: number, teil: Partial<Mitarbeiter>) => {
        setSelectedMitarbeiter(prev => prev?.id === id ? { ...prev, ...teil } : prev);
        setMitarbeiter(prev => prev.map(m => m.id === id ? { ...m, ...teil } : m));
    };

    const zeitkonto = useZeitkonto({
        bearbeitenOffen: isDialogOpen,
        setBearbeitenOffen: setIsDialogOpen,
        mitarbeiterId: formData.id,
        darfZeiterfassung,
        onStatus: (status: ZeitkontoStatus) => {
            setFormData(prev => ({ ...prev, fuehrtZeitkonto: status.fuehrtZeitkonto }));
            aendereMitarbeiter(status.mitarbeiterId, { fuehrtZeitkonto: status.fuehrtZeitkonto });
        },
    });

    const anmeldeCode = useAnmeldeCode(selectedMitarbeiter, (m, code) => {
        setSelectedMitarbeiter({ ...m, loginToken: code });
        setMitarbeiter(prev => prev.map(x => x.id === m.id ? { ...x, loginToken: code } : x));
    });

    const oeffneMitarbeiter = (m: Mitarbeiter) => {
        setSelectedMitarbeiter(m);
        void dokumente.laden(m.id);
        void notizen.laden(m.id);
        setView('DETAIL');
        setActiveTab('dokumente');
    };

    const oeffneDialog = (entwurf: MitarbeiterEntwurf) => {
        setFormData(entwurf);
        setIsDialogOpen(true);
    };

    // Link aus dem Stundensatz-Rechner: Person öffnen, Bearbeiten-Dialog auf, Feld anspringen.
    useMitarbeiterAusLink(mitarbeiter, (m, feld) => {
        oeffneMitarbeiter(m);
        setFokusFeld(feld);
        oeffneDialog(mitarbeiterEntwurf(m));
    });

    const handleSave = async () => {
        try {
            const payload = mitarbeiterPayload(formData, isAdmin);
            const res = await fetch(formData.id ? `${MITARBEITER_API}/${formData.id}` : MITARBEITER_API, {
                method: formData.id ? 'PUT' : 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(payload)
            });
            if (!res.ok) throw new Error(await antwortFehler(res, 'Mitarbeiter konnte nicht gespeichert werden.'));
            const saved = await res.json();
            // „Arbeitszeit erfassen“ stammt aus dem Zeitkonto-Wechsel, nicht aus dem Stamm-Endpoint.
            const status = zeitkonto.status;
            const mitAktuellemZeitkonto = status && status.mitarbeiterId === saved.id
                ? { ...saved, fuehrtZeitkonto: status.fuehrtZeitkonto } : saved;
            if (view === 'DETAIL' && selectedMitarbeiter?.id === saved.id) setSelectedMitarbeiter(mitAktuellemZeitkonto);
            if (!formData.id) {
                setSelectedMitarbeiter(mitAktuellemZeitkonto);
                setView('DETAIL');
                toast.info('Mitarbeiter angelegt. Arbeitszeit können Sie jetzt bewusst einrichten.');
            } else {
                toast.success('Mitarbeiter gespeichert.');
            }
            void ladeMitarbeiter();
            setIsDialogOpen(false);
            setFormData({});
        } catch (error) {
            toast.error(error instanceof Error ? error.message : 'Mitarbeiter konnte nicht gespeichert werden.');
        }
    };

    const handleDelete = async (id: number) => {
        if (!await confirmDialog({ title: 'Mitarbeiter löschen', message: 'Mitarbeiter wirklich löschen?', variant: 'danger', confirmLabel: 'Löschen' })) return;
        try {
            const res = await fetch(`${MITARBEITER_API}/${id}`, { method: 'DELETE' });
            if (!res.ok) throw new Error('Mitarbeiter konnte nicht gelöscht werden.');
            void ladeMitarbeiter();
            if (selectedMitarbeiter?.id === id) {
                setView('LIST');
                setSelectedMitarbeiter(null);
            }
        } catch (error) {
            console.error("Error deleting employee", error);
            toast.error('Mitarbeiter konnte nicht gelöscht werden.');
        }
    };

    return (
        <PageLayout>
            <MitarbeiterBearbeitenDialog
                offen={isDialogOpen}
                onOffen={setIsDialogOpen}
                onSpeichern={() => void handleSave()}
                formular={formData}
                onChange={teil => setFormData(f => ({ ...f, ...teil }))}
                abteilungen={abteilungen}
                isAdmin={isAdmin}
                darfZeiterfassung={darfZeiterfassung}
                zeitkonto={zeitkonto}
                fokusFeld={fokusFeld}
                onFokusGesetzt={() => setFokusFeld(null)}
            />
            <ArbeitszeitDialog zeitkonto={zeitkonto} />
            <QrCodeDialog offen={isQrModalOpen} onOffen={setIsQrModalOpen} mitarbeiter={selectedMitarbeiter} code={anmeldeCode} />

            {view === 'LIST' || !selectedMitarbeiter ? (
                <MitarbeiterUebersicht mitarbeiter={mitarbeiter} onNeu={() => oeffneDialog({})} onOeffnen={oeffneMitarbeiter} />
            ) : (
                <DetailLayout
                    header={
                        <MitarbeiterDetailKopf
                            mitarbeiter={selectedMitarbeiter}
                            darfAnmeldeCodeSehen={darfAnmeldeCodeSehen}
                            codeWirdErstellt={anmeldeCode.erneuert}
                            onQrCode={() => setIsQrModalOpen(true)}
                            onCodeErstellen={() => void anmeldeCode.erstellen()}
                            onZurueck={() => setView('LIST')}
                            onBearbeiten={() => oeffneDialog(mitarbeiterEntwurf(selectedMitarbeiter))}
                        />
                    }
                    mainContent={
                        <MitarbeiterReiter
                            mitarbeiter={selectedMitarbeiter}
                            isAdmin={isAdmin}
                            darfLohnSehen={darfLohnSehen}
                            aktiv={activeTab}
                            onAktiv={setActiveTab}
                            dokumente={dokumente}
                            notizen={notizen}
                            lohnabrechnungen={lohnabrechnungen}
                            onStundenlohnGeaendert={() => void ladeMitarbeiter()}
                        />
                    }
                    sideContent={
                        <MitarbeiterSeitenInfo
                            mitarbeiter={selectedMitarbeiter}
                            isAdmin={isAdmin}
                            darfZeiterfassung={darfZeiterfassung}
                            onLoeschen={() => void handleDelete(selectedMitarbeiter.id)}
                        />
                    }
                />
            )}
        </PageLayout>
    );
}
