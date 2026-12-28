import { Euro, FileText, Receipt, StickyNote, type LucideIcon } from 'lucide-react';
import { StundenlohnHistorieList } from '../../components/mitarbeiter/StundenlohnHistorieList';
import { DokumenteReiter } from './DokumenteReiter';
import { LohnabrechnungenReiter } from './LohnabrechnungenReiter';
import { NotizenReiter } from './NotizenReiter';
import type { Mitarbeiter, MitarbeiterReiterId } from './mitarbeiterTypen';
import type { MitarbeiterDokumenteDaten, MitarbeiterNotizenDaten } from './useMitarbeiterAkte';
import type { LohnabrechnungenDaten } from './useLohnabrechnungen';

// Lohndaten (Lohnabrechnungen, Stundenlohn-Verlauf) nur mit Lohn-Recht (`darfLohnSehen`).
// Der Server antwortet anderen mit 403.
type Recht = 'alle' | 'lohn';
const REITER: { id: MitarbeiterReiterId; titel: string; Symbol: LucideIcon; recht: Recht }[] = [
    { id: 'dokumente', titel: 'Dokumente', Symbol: FileText, recht: 'alle' },
    { id: 'notizen', titel: 'Notizen', Symbol: StickyNote, recht: 'alle' },
    { id: 'lohnabrechnungen', titel: 'Lohnabrechnungen', Symbol: Receipt, recht: 'lohn' },
    { id: 'stundenlohn', titel: 'Stundenlohn-Verlauf', Symbol: Euro, recht: 'lohn' },
];

interface Props {
    mitarbeiter: Mitarbeiter;
    /** Admin, Geschäftsführer oder Abteilung mit „Darf Löhne & Lohnabrechnungen sehen“ (`GET /api/lohnabrechnungen/berechtigung`). */
    darfLohnSehen: boolean;
    /** Dokumente, Notizen, Lohnabrechnungen und Stundenlohn ändern nur Admins; alle anderen sehen sie an. */
    darfAendern: boolean;
    aktiv: MitarbeiterReiterId;
    onAktiv: (reiter: MitarbeiterReiterId) => void;
    dokumente: MitarbeiterDokumenteDaten;
    notizen: MitarbeiterNotizenDaten;
    lohnabrechnungen: LohnabrechnungenDaten;
    /** Ein geänderter Stundenlohn-Verlauf ändert auch den Lohn in der Seitenspalte. */
    onStundenlohnGeaendert: () => void;
}

/** Reiterleiste und Inhalt der Mitarbeiter-Detailansicht. */
export function MitarbeiterReiter({ mitarbeiter, darfLohnSehen, darfAendern, aktiv, onAktiv, dokumente, notizen, lohnabrechnungen, onStundenlohnGeaendert }: Props) {
    const erlaubt = (recht: Recht) => recht === 'alle' || darfLohnSehen;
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
                {REITER.filter(r => erlaubt(r.recht)).map(({ id, titel, Symbol }) => (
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
                <DokumenteReiter dokumente={dokumente.dokumente} darfAendern={darfAendern} onHochladen={datei => void dokumente.hochladen(mitarbeiter.id, datei)} />
            )}
            {aktiv === 'notizen' && <NotizenReiter mitarbeiterId={mitarbeiter.id} daten={notizen} darfAendern={darfAendern} />}
            {aktiv === 'lohnabrechnungen' && darfLohnSehen && (
                <LohnabrechnungenReiter daten={lohnabrechnungen} darfAendern={darfAendern} mitarbeiter={{ id: mitarbeiter.id, name: `${mitarbeiter.vorname} ${mitarbeiter.nachname}`.trim() }} />
            )}
            {aktiv === 'stundenlohn' && darfLohnSehen && (
                <StundenlohnHistorieList mitarbeiterId={mitarbeiter.id} darfAendern={darfAendern} onChange={onStundenlohnGeaendert} />
            )}
        </>
    );
}
