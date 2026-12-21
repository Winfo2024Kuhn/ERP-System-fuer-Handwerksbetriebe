import { useCallback, useState } from 'react';
import { DetailLayout } from '../../components/DetailLayout';
import { useKontaktAnrufAnzahl } from '../telefon/useKontaktAnrufAnzahl';
import { useTelefonBerechtigung } from '../telefon/useTelefonBerechtigung';
import { LieferantDetailKopf } from './LieferantDetailKopf';
import { LieferantKontaktSpalte } from './LieferantKontaktSpalte';
import { LieferantReiterInhalt } from './LieferantReiterInhalt';
import { LieferantReiterLeiste } from './LieferantReiterLeiste';
import { useLieferantNachladen } from './useLieferantNachladen';
import { useOffeneArtikelnummern } from './artikelnummern/useOffeneArtikelnummern';
import { zeigeArtikelnummernReiter, type LieferantTab } from './lieferantHilfen';
import type { LieferantDetail } from '../../types';

interface Props {
    lieferant: LieferantDetail;
    /** Wird nach dem Speichern hochgezählt, damit Kennzahlen und Verlauf neu geladen werden. */
    ladeVersion: number;
    activeTab: LieferantTab;
    onTabChange: (tab: LieferantTab) => void;
    onBack: () => void;
    onEdit: () => void;
}

/**
 * Zahl am Reiter (Ansprechpartner, Bankverbindungen): zuerst vom Server (Detaildaten),
 * nach Anlegen oder Ändern die Zahl, die der Reiter meldet. Gilt nur für den Lieferanten
 * und Ladestand, für den sie gemeldet wurde.
 */
function useGemeldeteAnzahl(lieferant: LieferantDetail, ladeVersion: number, vomServer: number | undefined) {
    const schluessel = `${lieferant.id}-${ladeVersion}`;
    const [gemeldet, setGemeldet] = useState<{ fuer: string; anzahl: number } | null>(null);
    const melden = useCallback((anzahl: number) => setGemeldet({ fuer: schluessel, anzahl }), [schluessel]);
    const anzahl = gemeldet?.fuer === schluessel ? gemeldet.anzahl : vomServer ?? 0;
    return { anzahl, melden };
}

/** Detailansicht eines Lieferanten: Kopf, Reiter und Kontaktdaten. */
export function LieferantDetailView({ lieferant, ladeVersion, activeTab: angefragterTab, onTabChange, onBack, onEdit }: Props) {
    // Reiter "Anrufe" nur mit dem Abteilungs-Recht "Anrufe & Anrufbeantworter".
    const darfTelefon = useTelefonBerechtigung() === true;
    const nachgeladen = useLieferantNachladen(lieferant.id, ladeVersion);
    const statistik = nachgeladen.statistik ?? lieferant.statistik;
    const statistikLaedt = nachgeladen.statistik === undefined && !lieferant.statistik;
    const anrufAnzahl = useKontaktAnrufAnzahl('LIEFERANT', Number(lieferant.id) || null, darfTelefon);
    const ansprechpartner = useGemeldeteAnzahl(lieferant, ladeVersion, lieferant.ansprechpartnerAnzahl);
    const bankverbindungen = useGemeldeteAnzahl(lieferant, ladeVersion, lieferant.bankverbindungAnzahl);
    const artikelnummern = useOffeneArtikelnummern(Number(lieferant.id));
    // Ohne Recht fällt ein ?tab=anrufe bzw. ?tab=artikelnummern auf den E-Mail-Verlauf zurück.
    const ohneRecht = (angefragterTab === 'anrufe' && !darfTelefon) || (angefragterTab === 'artikelnummern' && artikelnummern.keinRecht);
    const activeTab: LieferantTab = ohneRecht ? 'emails' : angefragterTab;
    const mitArtikelnummern = zeigeArtikelnummernReiter({
        aktiv: activeTab, anzahl: artikelnummern.gesamt, fehler: artikelnummern.fehler, keinRecht: artikelnummern.keinRecht,
    });

    return (
        <DetailLayout
            header={<LieferantDetailKopf lieferant={lieferant} statistik={statistik} statistikLaedt={statistikLaedt} onBack={onBack} onEdit={onEdit} />}
            mainContent={
                <>
                    <LieferantReiterLeiste
                        aktiv={activeTab}
                        onWechsel={onTabChange}
                        mitAnrufen={darfTelefon}
                        mitArtikelnummern={mitArtikelnummern}
                        zaehler={{
                            emails: lieferant.emailAnzahl ?? 0,
                            ansprechpartner: ansprechpartner.anzahl,
                            bankverbindungen: bankverbindungen.anzahl,
                            anrufe: anrufAnzahl,
                            dokumente: lieferant.dokumenteAnzahl ?? lieferant.dokumente?.length ?? 0,
                            artikelnummern: artikelnummern.gesamt,
                            notizen: nachgeladen.notizen?.length ?? lieferant.notizenAnzahl ?? 0,
                        }}
                    />
                    <LieferantReiterInhalt
                        lieferant={lieferant}
                        aktiv={activeTab}
                        notizen={nachgeladen.notizen}
                        onNotizenChange={nachgeladen.setNotizen}
                        onAnsprechpartnerAnzahl={ansprechpartner.melden}
                        onBankverbindungAnzahl={bankverbindungen.melden}
                        artikelnummern={artikelnummern}
                    />
                </>
            }
            sideContent={<LieferantKontaktSpalte lieferant={lieferant} darfTelefon={darfTelefon} />}
        />
    );
}
