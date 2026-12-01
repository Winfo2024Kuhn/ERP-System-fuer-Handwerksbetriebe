import { Euro, FileText, Receipt, StickyNote, type LucideIcon } from 'lucide-react';
import { StundenlohnHistorieList } from '../../components/mitarbeiter/StundenlohnHistorieList';
import { DokumenteReiter } from './DokumenteReiter';
import { LohnabrechnungenReiter } from './LohnabrechnungenReiter';
import { NotizenReiter } from './NotizenReiter';
import type { Mitarbeiter, MitarbeiterReiterId } from './mitarbeiterTypen';
import type { MitarbeiterDokumenteDaten, MitarbeiterNotizenDaten } from './useMitarbeiterAkte';
import type { LohnabrechnungenDaten } from './useLohnabrechnungen';

// Lohnabrechnungen und Stundenlohn-Verlauf sind Lohndaten: nur für Admins (Server antwortet sonst 403).
const REITER: { id: MitarbeiterReiterId; titel: string; Symbol: LucideIcon; nurAdmin: boolean }[] = [
    { id: 'dokumente', titel: 'Dokumente', Symbol: FileText, nurAdmin: false },
    { id: 'notizen', titel: 'Notizen', Symbol: StickyNote, nurAdmin: false },
    { id: 'lohnabrechnungen', titel: 'Lohnabrechnungen', Symbol: Receipt, nurAdmin: true },
    { id: 'stundenlohn', titel: 'Stundenlohn-Verlauf', Symbol: Euro, nurAdmin: true },
];

interface Props {
    mitarbeiter: Mitarbeiter;
    isAdmin: boolean;
    aktiv: MitarbeiterReiterId;
    onAktiv: (reiter: MitarbeiterReiterId) => void;
    dokumente: MitarbeiterDokumenteDaten;
    notizen: MitarbeiterNotizenDaten;
    lohnabrechnungen: LohnabrechnungenDaten;
    /** Ein geänderter Stundenlohn-Verlauf ändert auch den Lohn in der Seitenspalte. */
    onStundenlohnGeaendert: () => void;
}

/** Reiterleiste und Inhalt der Mitarbeiter-Detailansicht. */
export function MitarbeiterReiter({ mitarbeiter, isAdmin, aktiv, onAktiv, dokumente, notizen, lohnabrechnungen, onStundenlohnGeaendert }: Props) {
    return (
        <>
            {/*
              Gemeinsame Rezeptur aus Abschnitt 3/4 (siehe Plan-Datei,
              "Gemeinsame Rezeptur fuer Kopfzeile und Reiterleiste"):
              overflow-x-auto raus, flex-wrap + min-w-0 rein -- eine versteckt
              scrollende Reiterleiste ist keine Loesung, lieber umbrechen.
              data-testid fuer eine praezise Test-Auswahl (ein Selektor ueber
              Klassen traf in anderen Specs auch fremde "border-b"-Knoepfe).
            */}
            <div data-testid="mitarbeiter-reiterleiste" className="flex flex-wrap min-w-0 gap-2 mb-6 border-b border-slate-200 pb-2">
                {REITER.filter(r => isAdmin || !r.nurAdmin).map(({ id, titel, Symbol }) => (
                    <button
                        key={id}
                        onClick={() => onAktiv(id)}
                        className={`px-3 py-2 text-sm font-medium rounded-t-lg transition whitespace-nowrap ${aktiv === id
                            ? "bg-rose-50 text-rose-700 border-b-2 border-rose-600"
                            : "text-slate-500 hover:text-slate-700 hover:bg-slate-50"
                            }`}
                    >
                        <Symbol className="w-4 h-4 inline-block mr-2" />
                        {titel}
                    </button>
                ))}
            </div>

            {aktiv === 'dokumente' && (
                <DokumenteReiter dokumente={dokumente.dokumente} onHochladen={datei => void dokumente.hochladen(mitarbeiter.id, datei)} />
            )}
            {aktiv === 'notizen' && <NotizenReiter mitarbeiterId={mitarbeiter.id} daten={notizen} />}
            {aktiv === 'lohnabrechnungen' && isAdmin && <LohnabrechnungenReiter daten={lohnabrechnungen} />}
            {aktiv === 'stundenlohn' && isAdmin && (
                <StundenlohnHistorieList mitarbeiterId={mitarbeiter.id} onChange={onStundenlohnGeaendert} />
            )}
        </>
    );
}
