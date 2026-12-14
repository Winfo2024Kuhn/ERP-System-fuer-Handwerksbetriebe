import React from 'react';
import { Briefcase, FileText, Mail, Phone, Receipt, StickyNote } from 'lucide-react';
import { DetailLayout } from '../../components/DetailLayout';
import type { KundeDetail } from '../../types';
import { useKontaktAnrufAnzahl } from '../telefon/useKontaktAnrufAnzahl';
import { useTelefonBerechtigung } from '../telefon/useTelefonBerechtigung';
import { KundenDetailKopf } from './KundenDetailKopf';
import { KundenKontaktSpalte } from './KundenKontaktSpalte';
import { KundenReiterInhalt, KundenReiterLeiste, type KundenReiterEintrag } from './KundenReiter';
import { useKundeReiter, type KundeDetailTab } from './useKundeReiter';

export interface KundenDetailViewProps {
    kunde: KundeDetail;
    onBack: () => void;
    onEdit: () => void;
    /** Nur Admins sehen „Löschen…“. */
    istAdmin: boolean;
    onGeloescht: () => void;
    /** Gesperrt oder anonymisiert: die Antwort ist die aktualisierte Akte. */
    onGesperrt: (kunde: KundeDetail) => void;
}

/** Kundenakte mit Kopf, Reitern (E-Mails, Anrufe, Projekte, Anfragen, Dokumente, Notizen) und Kontaktspalte. */
export const KundenDetailView: React.FC<KundenDetailViewProps> = ({ kunde, onBack, onEdit, istAdmin, onGeloescht, onGesperrt }) => {
    // Gesperrt (Datenschutz): nur noch lesen, nichts Neues am Kunden anlegen.
    const gesperrt = kunde.gesperrt === true;
    // Reiter „Anrufe“ nur mit dem Abteilungs-Recht „Anrufe & Anrufbeantworter“. Bei gesperrten Kunden
    // sind Anrufe gelöst und Notizen gelöscht: beide Reiter entfallen.
    const darfTelefon = useTelefonBerechtigung() === true;
    const zeigeAnrufe = darfTelefon && !gesperrt;
    const anrufAnzahl = useKontaktAnrufAnzahl('KUNDE', kunde.id, zeigeAnrufe);
    const { activeTab, setActiveTab } = useKundeReiter((tab: KundeDetailTab) =>
        (tab === 'anrufe' && !zeigeAnrufe) || (tab === 'notizen' && gesperrt));

    const tabs: KundenReiterEintrag[] = [
        { key: 'emails', label: 'E-Mails', icon: <Mail className="w-4 h-4" />, count: kunde.emailAnzahl ?? 0 },
        ...(zeigeAnrufe ? [{ key: 'anrufe' as const, label: 'Anrufe', icon: <Phone className="w-4 h-4" />, count: anrufAnzahl }] : []),
        { key: 'projekte', label: 'Projekte', icon: <Briefcase className="w-4 h-4" />, count: kunde.projekte?.length ?? 0 },
        { key: 'anfragen', label: 'Anfragen', icon: <FileText className="w-4 h-4" />, count: kunde.anfragen?.length ?? 0 },
        { key: 'dokumente', label: 'Dokumente', icon: <Receipt className="w-4 h-4" />, count: kunde.geschaeftsdokumente?.length ?? 0 },
        ...(gesperrt ? [] : [{ key: 'notizen' as const, label: 'Notizen', icon: <StickyNote className="w-4 h-4" />, count: kunde.notizen?.length || 0 }]),
    ];

    const mainContent = (
        <>
            <KundenReiterLeiste tabs={tabs} aktiv={activeTab} onWaehle={setActiveTab} />
            <div className="flex-1 min-h-0 relative">
                <div className="absolute inset-0 overflow-y-auto pr-2">
                    <KundenReiterInhalt kunde={kunde} aktiv={activeTab} />
                </div>
            </div>
        </>
    );

    return (
        <DetailLayout
            header={<KundenDetailKopf kunde={kunde} onBack={onBack} onEdit={onEdit} istAdmin={istAdmin} onGeloescht={onGeloescht} onGesperrt={onGesperrt} />}
            mainContent={mainContent}
            sideContent={<KundenKontaktSpalte kunde={kunde} gesperrt={gesperrt} darfTelefon={darfTelefon} />}
        />
    );
};
