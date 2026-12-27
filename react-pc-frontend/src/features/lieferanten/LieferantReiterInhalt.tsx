import type { ReactNode } from 'react';
import { Loader2 } from 'lucide-react';
import { EmailsTab } from '../../components/EmailsTab';
import LieferantDokumenteTab from '../../components/LieferantDokumenteTab';
import { LieferantNotizenTab } from '../../components/LieferantNotizenTab';
import { LieferantReklamationenTab } from '../../components/LieferantReklamationenTab';
import { KontaktAnrufeTab } from '../telefon/KontaktAnrufeTab';
import { AnsprechpartnerTab } from '../ansprechpartner/AnsprechpartnerTab';
import { LIEFERANT_BEREICH } from '../ansprechpartner/ansprechpartnerBereich';
import { LieferantBankverbindungenTab } from './bankverbindungen/LieferantBankverbindungenTab';
import { NeueArtikelnummernReiter } from './artikelnummern/NeueArtikelnummernReiter';
import type { OffeneArtikelnummernListe } from './artikelnummern/useOffeneArtikelnummern';
import type { LieferantTab } from './lieferantHilfen';
import { domainDerHauptEmail } from './lieferantEmail';
import type { LieferantDetail, LieferantNotiz } from '../../types';

const ReiterLaedt = ({ text }: { text: string }) => (
    <div className="flex items-center justify-center gap-2 rounded-xl border border-slate-200 bg-slate-50 px-4 py-10 text-sm text-slate-500">
        <Loader2 className="h-4 w-4 motion-safe:animate-spin text-rose-600" />
        {text}
    </div>
);

/** Jeder Reiter scrollt in seinem eigenen Bereich. */
const Bereich = ({ children }: { children: ReactNode }) => (
    <div className="absolute inset-0 overflow-y-auto pr-2">{children}</div>
);

interface Props {
    lieferant: LieferantDetail;
    aktiv: LieferantTab;
    notizen: LieferantNotiz[] | undefined;
    onNotizenChange: (notizen: LieferantNotiz[]) => void;
    onAnsprechpartnerAnzahl: (anzahl: number) => void;
    onBankverbindungAnzahl: (anzahl: number) => void;
    artikelnummern: OffeneArtikelnummernListe;
}

/** Inhalt des offenen Reiters der Lieferanten-Detailansicht. */
export function LieferantReiterInhalt({ lieferant, aktiv, notizen, onNotizenChange, onAnsprechpartnerAnzahl, onBankverbindungAnzahl, artikelnummern }: Props) {
    const id = Number(lieferant.id);
    return (
        <div className="flex-1 min-h-0 relative">
            {aktiv === 'emails' && (
                <Bereich>
                    <EmailsTab bezug="lieferant" bezugId={id} showComposeButton={false} showReplyButton={false} />
                </Bereich>
            )}
            {aktiv === 'ansprechpartner' && (
                <Bereich>
                    <AnsprechpartnerTab
                        bereich={LIEFERANT_BEREICH}
                        besitzerId={id}
                        onAnzahl={onAnsprechpartnerAnzahl}
                        hauptDomain={domainDerHauptEmail(lieferant.kundenEmails)}
                    />
                </Bereich>
            )}
            {aktiv === 'bankverbindungen' && (
                <Bereich>
                    <LieferantBankverbindungenTab lieferantId={id} onAnzahl={onBankverbindungAnzahl} />
                </Bereich>
            )}
            {aktiv === 'anrufe' && lieferant.id && (
                <Bereich>
                    <KontaktAnrufeTab typ="LIEFERANT" kontaktId={id} />
                </Bereich>
            )}
            {aktiv === 'dokumente' && (
                <Bereich>
                    <LieferantDokumenteTab
                        lieferantId={lieferant.id}
                        lieferantName={lieferant.lieferantenname}
                        dokumente={lieferant.dokumente}
                    />
                </Bereich>
            )}
            {aktiv === 'artikelnummern' && (
                <Bereich>
                    <NeueArtikelnummernReiter liste={artikelnummern} />
                </Bereich>
            )}
            {aktiv === 'notizen' && (
                <Bereich>
                    {notizen === undefined ? <ReiterLaedt text="Notizen werden geladen…" /> : (
                        <LieferantNotizenTab lieferantId={id} notizen={notizen} onNotizenChange={onNotizenChange} />
                    )}
                </Bereich>
            )}
            {aktiv === 'reklamationen' && (
                <Bereich>
                    <LieferantReklamationenTab
                        lieferantId={id}
                        lieferantName={lieferant.lieferantenname}
                        lieferantEmails={lieferant.kundenEmails}
                    />
                </Bereich>
            )}
        </div>
    );
}
