import { useMemo, useRef, useState } from 'react';
import { ZuordnungModal } from '../../components/ZuordnungModal';
import { useToast } from '../../components/ui/toast';
import { BelegLeiste } from './BelegLeiste';
import {
    mitLokalZugeordnet,
    naechsterOffenerBelegId,
    zuordenbareBelege,
    startBelegId,
    type LeistenDokument,
} from './belegLeisteLogik';

/** „Rechnung RE-4711“, ohne Nummer der Dateiname. */
const name = (dok: LeistenDokument) => `${dok.typ === 'GUTSCHRIFT' ? 'Gutschrift' : 'Rechnung'} ${dok.dokumentNummer || dok.dateiname}`;

export interface KettenZuordnungDokument extends LeistenDokument {
    pdfUrl: string | null;
}

interface KettenZuordnungProps {
    kette: { lieferantName: string | null; dokumente: KettenZuordnungDokument[] };
    /** Mit diesem Beleg beginnen, z. B. „Selbst zuordnen“ an einer Gutschrift. Sonst mit dem ersten offenen. */
    startId?: number;
    /** `gespeichert` = mindestens ein Beleg wurde gespeichert, die Seite sollte neu laden. */
    onSchliessen: (gespeichert: boolean) => void;
}

/**
 * „Projekten zuordnen“ für eine ganze Bestellung: Hat sie mehrere Rechnungen oder
 * Gutschriften, steht oben im Dialog die Beleg-Leiste. Nach dem Speichern springt der
 * Dialog zum nächsten offenen Beleg und schließt erst, wenn keiner mehr offen ist.
 */
export function KettenZuordnung({ kette, startId, onSchliessen }: KettenZuordnungProps) {
    const toast = useToast();
    const alleBelege = useMemo(() => zuordenbareBelege(kette.dokumente), [kette.dokumente]);
    const [lokalZugeordnet, setLokalZugeordnet] = useState<ReadonlySet<number>>(() => new Set());
    const [aktuelleId, setAktuelleId] = useState(() => (alleBelege.some(b => b.id === startId) ? startId! : startBelegId(alleBelege)));
    const [leisteFokussieren, setLeisteFokussieren] = useState(false);
    // Ref statt State: onClose läuft im selben Durchgang wie onSuccess.
    const gespeichertRef = useRef(false);

    const belege = useMemo(() => mitLokalZugeordnet(alleBelege, lokalZugeordnet), [alleBelege, lokalZugeordnet]);
    const aktuelle = belege.find(b => b.id === aktuelleId) ?? belege[0];
    if (!aktuelle) return null;

    const gespeichert = (): 'offen-lassen' | void => {
        gespeichertRef.current = true;
        const neu = new Set(lokalZugeordnet).add(aktuelle.id);
        setLokalZugeordnet(neu);
        const naechsteId = naechsterOffenerBelegId(mitLokalZugeordnet(belege, neu), aktuelle.id);
        if (naechsteId == null) return;
        toast.success(`${name(aktuelle)} zugeordnet. Weiter mit ${name(belege.find(b => b.id === naechsteId)!)}.`);
        setLeisteFokussieren(false);
        setAktuelleId(naechsteId);
        return 'offen-lassen';
    };

    return (
        <ZuordnungModal
            // Neuer Beleg = Dialog lädt seine Daten frisch
            key={aktuelle.id}
            geschaeftsdokumentId={aktuelle.id}
            dokumentTyp={aktuelle.typ}
            dokumentNummer={aktuelle.dokumentNummer}
            lieferantName={kette.lieferantName}
            pdfUrl={aktuelle.pdfUrl}
            belegLeiste={belege.length >= 2 ? (
                <BelegLeiste
                    belege={belege}
                    aktivId={aktuelle.id}
                    autoFokus={leisteFokussieren}
                    onWaehlen={id => {
                        setLeisteFokussieren(true);
                        setAktuelleId(id);
                    }}
                />
            ) : undefined}
            onClose={() => onSchliessen(gespeichertRef.current)}
            onSuccess={gespeichert}
        />
    );
}
