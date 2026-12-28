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
import { useAbteilungen } from '../features/mitarbeiter/useAbteilungen';
import { useMitarbeiterSeite } from '../features/mitarbeiter/useMitarbeiterSeite';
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
    // Resturlaub gehört zur Zeiterfassung: ohne Recht wird er weder geladen noch angezeigt (null = wird geprüft).
    const darfZeiterfassung = useZeiterfassungSichtbarkeit();
    // Übersicht seitenweise (Seite und Suche in der Adresse); die Detailansicht hält ihren Mitarbeiter selbst.
    const liste = useMitarbeiterSeite();
    const abteilungen = useAbteilungen();
    const [view, setView] = useState<'LIST' | 'DETAIL'>('LIST');
    const [selectedMitarbeiter, setSelectedMitarbeiter] = useState<Mitarbeiter | null>(null);
    const [isDialogOpen, setIsDialogOpen] = useState(false);
    const [formData, setFormData] = useState<MitarbeiterEntwurf>({});
    const [activeTab, setActiveTab] = useState<MitarbeiterReiterId>('dokumente');
    // Link aus dem Stundensatz-Rechner: Feld, das im Bearbeiten-Dialog den Fokus bekommt.
    const [fokusFeld, setFokusFeld] = useState<string | null>(null);
    const dokumente = useMitarbeiterDokumente();
    const notizen = useMitarbeiterNotizen();
    // Löhne ansehen (null = wird noch geprüft). Ändern ist überall Admin-Sache (`isAdmin`).
    const darfLohnSehen = useDarfLohnSehen() === true;
    const lohnabrechnungen = useLohnabrechnungen(activeTab === 'lohnabrechnungen', darfLohnSehen, selectedMitarbeiter);
    // Mit dem Anmelde-Code meldet man sich in der Handy-App als dieser Mitarbeiter an:
    // nur Admins und der Mitarbeiter selbst sehen QR-Code und Code.
    const darfAnmeldeCodeSehen = !!selectedMitarbeiter
        && (isAdmin || user?.mitarbeiter?.id === selectedMitarbeiter.id);

    const aendereMitarbeiter = (id: number, teil: Partial<Mitarbeiter>) => {
        setSelectedMitarbeiter(prev => prev?.id === id ? { ...prev, ...teil } : prev);
    };

    const zeitkonto = useZeitkonto({
        bearbeitenOffen: isDialogOpen,
        setBearbeitenOffen: setIsDialogOpen,
        mitarbeiterId: formData.id,
        onStatus: (status: ZeitkontoStatus) => {
            setFormData(prev => ({ ...prev, fuehrtZeitkonto: status.fuehrtZeitkonto }));
            aendereMitarbeiter(status.mitarbeiterId, { fuehrtZeitkonto: status.fuehrtZeitkonto });
        },
    });

    const anmeldeCode = useAnmeldeCode(selectedMitarbeiter, id => {
        aendereMitarbeiter(id, { hatAnmeldeCode: true });
        liste.neuLaden();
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

    // Link aus dem Stundensatz-Rechner: Person öffnen; für Admins auch Bearbeiten-Dialog auf, Feld anspringen.
    useMitarbeiterAusLink((m, feld) => {
        oeffneMitarbeiter(m);
        if (!isAdmin) return;
        setFokusFeld(feld);
        oeffneDialog(mitarbeiterEntwurf(m));
    });

    const handleSave = async () => {
        try {
            const payload = mitarbeiterPayload(formData);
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
                toast.info('Mitarbeiter gespeichert. Die Arbeitszeit kannst du jetzt bewusst einrichten.');
            } else {
                toast.success('Mitarbeiter gespeichert.');
            }
            liste.neuLaden();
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
            liste.neuLaden();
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
                zeitkonto={zeitkonto}
                fokusFeld={fokusFeld}
                onFokusGesetzt={() => setFokusFeld(null)}
            />
            <ArbeitszeitDialog zeitkonto={zeitkonto} />
            <QrCodeDialog mitarbeiter={selectedMitarbeiter} code={anmeldeCode} />

            {view === 'LIST' || !selectedMitarbeiter ? (
                <MitarbeiterUebersicht liste={liste} abteilungen={abteilungen} darfAendern={isAdmin}
                    onNeu={() => oeffneDialog({})} onOeffnen={oeffneMitarbeiter} />
            ) : (
                <DetailLayout
                    header={
                        <MitarbeiterDetailKopf
                            mitarbeiter={selectedMitarbeiter}
                            darfAnmeldeCodeSehen={darfAnmeldeCodeSehen}
                            darfAendern={isAdmin}
                            codeWirdErstellt={anmeldeCode.erstellt}
                            onQrCode={() => anmeldeCode.setOffen(true)}
                            onCodeErstellen={() => void anmeldeCode.erstellen()}
                            onZurueck={() => setView('LIST')}
                            onBearbeiten={() => oeffneDialog(mitarbeiterEntwurf(selectedMitarbeiter))}
                        />
                    }
                    mainContent={
                        <MitarbeiterReiter
                            mitarbeiter={selectedMitarbeiter}
                            darfLohnSehen={darfLohnSehen}
                            darfAendern={isAdmin}
                            aktiv={activeTab}
                            onAktiv={setActiveTab}
                            dokumente={dokumente}
                            notizen={notizen}
                            lohnabrechnungen={lohnabrechnungen}
                            onStundenlohnGeaendert={liste.neuLaden}
                        />
                    }
                    sideContent={
                        <MitarbeiterSeitenInfo
                            mitarbeiter={selectedMitarbeiter}
                            darfLohnSehen={darfLohnSehen}
                            darfZeiterfassung={darfZeiterfassung}
                            darfAendern={isAdmin}
                            onLoeschen={() => void handleDelete(selectedMitarbeiter.id)}
                        />
                    }
                />
            )}
        </PageLayout>
    );
}
