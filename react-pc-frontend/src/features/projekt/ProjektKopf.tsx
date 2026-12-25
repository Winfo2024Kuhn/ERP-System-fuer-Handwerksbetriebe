import { Briefcase, Edit2, FileText, GitMerge, MapPin, User } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { BaustellenblattKnopf } from '../../components/BaustellenblattKnopf';
import { PreisKennzahlen } from '../../components/vorgangKopf/PreisKennzahlen';
import { VorgangKopfKarte, type KopfZeile } from '../../components/vorgangKopf/VorgangKopfKarte';
import { cn } from '../../lib/utils';
import type { ProjektDetail } from '../../types';
import { NachkalkulationKennzahlen } from './NachkalkulationKennzahlen';
import type { NachkalkulationStand } from './useNachkalkulation';

export interface ProjektKopfZahlen {
    brutto?: number | null;
    netto?: number | null;
    /** Arbeitskosten, Material und Ergebnis vom Server. */
    nachkalkulation: NachkalkulationStand;
}

export interface ProjektKopfProps {
    projekt: Pick<ProjektDetail, 'id' | 'bauvorhaben' | 'kunde' | 'auftragsnummer' | 'bezahlt'>;
    /** Projektadresse, sonst Kundenadresse, als eine Zeile; leer = keine Zeile. */
    adresse: string;
    zahlen: ProjektKopfZahlen;
    onBack: () => void;
    onEdit: () => void;
    onZusammenfuehren: () => void;
}

/** Kopf der Projekt-Detailseite: Titel, Zahlungsstatus, Kennzahlen und Knöpfe. */
export function ProjektKopf({ projekt, adresse, zahlen, onBack, onEdit, onZusammenfuehren }: ProjektKopfProps) {
    const zeilen: KopfZeile[] = [];
    if (projekt.kunde) zeilen.push({ schluessel: 'kunde', symbol: User, text: projekt.kunde });
    if (adresse) zeilen.push({ schluessel: 'adresse', symbol: MapPin, text: adresse });
    if (projekt.auftragsnummer) zeilen.push({ schluessel: 'auftragsnummer', symbol: FileText, text: projekt.auftragsnummer });

    return (
        <VorgangKopfKarte
            onBack={onBack}
            symbol={Briefcase}
            titel={projekt.bauvorhaben}
            schilder={
                <span className={cn(
                    'px-2.5 py-0.5 rounded-full text-xs font-medium border',
                    projekt.bezahlt
                        ? 'bg-green-50 text-green-700 border-green-200'
                        : 'bg-amber-50 text-amber-700 border-amber-200',
                )}>
                    {projekt.bezahlt ? 'Bezahlt' : 'Offen'}
                </span>
            }
            zeilen={zeilen}
            kennzahlen={<>
                <PreisKennzahlen brutto={zahlen.brutto} netto={zahlen.netto} />
                <NachkalkulationKennzahlen stand={zahlen.nachkalkulation} />
            </>}
            aktionen={<>
                <Button variant="outline" onClick={onEdit}>
                    <Edit2 className="w-4 h-4 mr-2" /> Bearbeiten
                </Button>
                <BaustellenblattKnopf art="projekt" id={projekt.id} />
                <Button variant="outline" onClick={onZusammenfuehren}>
                    <GitMerge className="w-4 h-4 mr-2" /> mit Anfrage zusammenführen
                </Button>
            </>}
        />
    );
}
