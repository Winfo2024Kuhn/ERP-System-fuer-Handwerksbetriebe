import React from 'react';
import { useNavigate } from 'react-router-dom';
import { Briefcase, FileText, Receipt } from 'lucide-react';
import { EmailsTab } from '../../components/EmailsTab';
import { KundeNotizenTab } from '../../components/KundeNotizenTab';
import { cn } from '../../lib/utils';
import type { KundeDetail } from '../../types';
import { KontaktAnrufeTab } from '../telefon/KontaktAnrufeTab';
import { KUNDE_BEREICH } from '../ansprechpartner/ansprechpartnerBereich';
import { AnsprechpartnerTab } from '../ansprechpartner/AnsprechpartnerTab';
import { domainDerHauptEmail } from '../lieferanten/lieferantEmail';
import { KartenLeerzustand } from './karten/KartenLeerzustand';
import { KundenAnfrageKarte } from './karten/KundenAnfrageKarte';
import { KundenDokumentKarte } from './karten/KundenDokumentKarte';
import { KundenProjektKarte } from './karten/KundenProjektKarte';
import type { KundeDetailTab } from './useKundeReiter';

export interface KundenReiterEintrag {
    key: KundeDetailTab;
    label: string;
    icon: React.ReactNode;
    count: number;
}

/** Reiterleiste: bricht in eine zweite Zeile um, statt versteckt seitlich zu scrollen. */
export const KundenReiterLeiste: React.FC<{ tabs: KundenReiterEintrag[]; aktiv: KundeDetailTab; onWaehle: (tab: KundeDetailTab) => void }> = ({ tabs, aktiv, onWaehle }) => (
    <div className="flex items-center gap-1 border-b border-slate-200 mb-4 shrink-0 flex-wrap min-w-0" data-testid="kunde-reiterleiste">
        {tabs.map(tab => (
            <button
                key={tab.key}
                onClick={() => onWaehle(tab.key)}
                className={cn(
                    'flex items-center gap-2 px-3 py-2.5 text-sm font-medium transition-colors -mb-px whitespace-nowrap',
                    aktiv === tab.key
                        ? 'text-rose-600 border-b-2 border-rose-500'
                        : 'text-slate-500 hover:text-slate-700'
                )}
            >
                {tab.icon}
                {tab.label}
                <span className="text-xs bg-slate-100 text-slate-600 px-1.5 py-0.5 rounded-full">{tab.count}</span>
            </button>
        ))}
    </div>
);

interface KundenReiterInhaltProps {
    kunde: KundeDetail;
    aktiv: KundeDetailTab;
    onAnsprechpartnerAnzahl: (anzahl: number) => void;
    /** Hauptansprechpartner geändert: Kopf und Kontaktspalte brauchen die frische Akte. */
    onNeuLaden: () => void;
}

/** Inhalt des gewählten Reiters der Kundenakte. */
export const KundenReiterInhalt: React.FC<KundenReiterInhaltProps> = ({ kunde, aktiv, onAnsprechpartnerAnzahl, onNeuLaden }) => {
    const navigate = useNavigate();
    const projekte = kunde.projekte || [];
    const anfragen = kunde.anfragen || [];
    const dokumente = kunde.geschaeftsdokumente || [];

    const dokumentOeffnen = (d: NonNullable<KundeDetail['geschaeftsdokumente']>[number]) => {
        if (d.projektId) navigate(`/projekte?projektId=${d.projektId}`);
        else if (d.anfrageId) navigate(`/anfragen?anfrageId=${d.anfrageId}`);
        else {
            // Hängt nur am Kunden: direkt im Dokument-Editor öffnen (wie in der Dokumentübersicht).
            const params = new URLSearchParams({ dokumentId: String(d.id), dokumentTyp: d.typ });
            window.open(`/dokument-editor?${params.toString()}`, '_blank');
        }
    };

    switch (aktiv) {
        case 'emails':
            return <EmailsTab bezug="kunde" bezugId={kunde.id} showComposeButton={false} showReplyButton={false} />;
        case 'ansprechpartner':
            return (
                <AnsprechpartnerTab
                    key={kunde.id}
                    bereich={KUNDE_BEREICH}
                    besitzerId={kunde.id}
                    onAnzahl={onAnsprechpartnerAnzahl}
                    onHauptGeaendert={onNeuLaden}
                    hauptDomain={domainDerHauptEmail(kunde.kundenEmails)}
                />
            );
        case 'anrufe':
            return <KontaktAnrufeTab typ="KUNDE" kontaktId={kunde.id} />;
        case 'projekte':
            return projekte.length === 0 ? (
                <KartenLeerzustand icon={<Briefcase className="w-12 h-12" />} text="Keine Projekte vorhanden." />
            ) : (
                <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                    {projekte.map(p => (
                        <KundenProjektKarte key={p.id} projekt={p} onOpen={() => navigate(`/projekte?projektId=${p.id}`)} />
                    ))}
                </div>
            );
        case 'anfragen':
            return anfragen.length === 0 ? (
                <KartenLeerzustand icon={<FileText className="w-12 h-12" />} text="Keine Anfragen vorhanden." />
            ) : (
                <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                    {anfragen.map(a => (
                        <KundenAnfrageKarte key={a.id} anfrage={a} onOpen={() => navigate(`/anfragen?anfrageId=${a.id}`)} />
                    ))}
                </div>
            );
        case 'dokumente':
            return dokumente.length === 0 ? (
                <KartenLeerzustand icon={<Receipt className="w-12 h-12" />} text="Keine Geschäftsdokumente vorhanden." />
            ) : (
                <div className="space-y-3">
                    {dokumente.map(d => <KundenDokumentKarte key={d.id} dok={d} onOpen={() => dokumentOeffnen(d)} />)}
                </div>
            );
        case 'notizen':
            return <KundeNotizenTab kundeId={kunde.id} notizen={kunde.notizen || []} />;
    }
};
