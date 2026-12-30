import { useEffect } from 'react'
import { Loader2, Truck } from 'lucide-react'
import { useNavigate, useParams } from 'react-router-dom'
import { LadeFehler } from '../components/LadeFehler'
import { ListenKopf } from '../components/ListenKopf'
import { InfoAbschnitt, InfoButton } from '../components/ui/info-button'
import { HAUPTKNOPF, ZWEITKNOPF } from '../components/ui/knoepfe'
import { useToast } from '../components/ui/toast'
import { datumText } from '../features/dokumente-scannen/anzeige'
import { lieferscheinText } from '../features/wareneingang/anzeige'
import { hauptknopfText } from '../features/wareneingang/kontrolle'
import { KontrollErgebnis } from '../features/wareneingang/KontrollErgebnis'
import { KontrollListe } from '../features/wareneingang/KontrollListe'
import { useKontrolle } from '../features/wareneingang/useKontrolle'
import type { LieferungDetail } from '../features/wareneingang/wareneingang'
import { WARENEINGANG_SEITE } from '../features/wareneingang/wareneingangWege'
import { WartendeFotos } from '../features/wareneingang/WartendeFotos'
import { ApiFehler, fehlerSatz } from '../lib/apiAnfrage'
import { zurueck } from '../lib/zurueck'

const MELDUNG = 'wareneingang-kontrolle'
const OHNE_NETZ = 'Keine Verbindung. Deine Eingaben sind auf dem Handy gespeichert. Tippe noch einmal, sobald du Netz hast.'

function bestellText({ bestellung }: LieferungDetail): string {
    if (!bestellung) return 'Keine Bestellung dazu gefunden. Vergleich nur mit dem Lieferschein.'
    const { nummer, datum } = bestellung
    return `Verglichen mit ${nummer ? `Bestellung ${nummer}` : 'der Bestellung'}${datum ? ` vom ${datumText(datum)}` : ''}.`
}

/** Eine Lieferung kontrollieren: Positionen vergleichen, Mängel eintragen, mit einem Tipp annehmen. */
export default function WareneingangKontrollePage() {
    const { id } = useParams()
    const navigate = useNavigate()
    const toast = useToast()
    const stand = useKontrolle(Number(id))
    const { lage, fehler, sendet } = stand
    const hinweis = lage?.hinweis
    const geheZurueck = () => zurueck(navigate, WARENEINGANG_SEITE)

    useEffect(() => { if (hinweis) toast.warning(hinweis) }, [hinweis, toast])

    const speichere = () => stand.speichere().then(
        ({ kontrolle, aeltereFassung }) => {
            toast.schliesse(MELDUNG)
            if (aeltereFassung) toast.warning('Deine Kontrolle war schon beim ersten Versuch gespeichert. Was du danach geändert hast, ist nicht dabei. Sag bitte im Büro Bescheid.')
            else toast.success(kontrolle.ergebnis === 'MANGEL' ? 'Ware angenommen, Mangel gemeldet.' : 'Ware angenommen.')
        },
        (f: unknown) => toast.error(
            f instanceof ApiFehler && f.status === 0 ? OHNE_NETZ : fehlerSatz(f, 'Die Kontrolle konnte nicht gespeichert werden.'),
            { schluessel: MELDUNG },
        ),
    )

    const kontrolle = lage?.detail.kontrolle
    const maengel = lage?.entwurf.eingaben.filter(e => e.mangel !== null).length ?? 0
    const nichtsDa = !!lage && !stand.wirdGelesen && lage.detail.positionen.length === 0 && lage.entwurf.eingaben.length === 0

    return (
        <div className="flex h-full flex-col bg-slate-50">
            <ListenKopf
                icon={Truck}
                titel={lage?.detail.lieferung.lieferantName ?? 'Ware kontrollieren'}
                untertitel={lage && lieferscheinText(lage.detail.lieferung)}
                onZurueck={geheZurueck}
                info={(
                    <InfoButton titel="Ware kontrollieren" className="h-12 w-12">
                        <InfoAbschnitt titel="Was passiert im Hintergrund?">
                            <p>Das Programm vergleicht den Lieferschein mit der Bestellung. Frühere Teillieferungen sind schon mitgezählt.</p>
                        </InfoAbschnitt>
                        <InfoAbschnitt titel="Was bewirkt das?">
                            <p>Gibst du einen Mangel an, bekommt das Büro automatisch eine Reklamation. An den Lieferanten geht nichts von selbst raus.</p>
                            <p>Eine gespeicherte Kontrolle lässt sich am Handy nicht mehr ändern.</p>
                        </InfoAbschnitt>
                    </InfoButton>
                )}
            />
            <main className="min-h-0 flex-1 space-y-5 overflow-y-auto overflow-x-hidden p-4">
                {fehler && !lage && <LadeFehler text={fehler} onNeuLaden={() => void stand.neuLaden()} />}
                {!fehler && !lage && (
                    <div role="status" aria-label="Lieferung wird geladen" className="space-y-3">
                        {[0, 1, 2].map(i => <div key={i} className="h-36 rounded-xl bg-slate-200 motion-safe:animate-pulse" />)}
                    </div>
                )}
                {kontrolle && <><KontrollErgebnis kontrolle={kontrolle} /><WartendeFotos /></>}
                {lage && !kontrolle && (
                    <>
                        {lage.detail.positionen.length > 0 && <p className="break-words text-sm text-slate-700">{bestellText(lage.detail)} Stimmt etwas nicht, tippe die Position an.</p>}
                        <KontrollListe stand={stand} lage={lage} />
                    </>
                )}
            </main>
            {lage && (
                <footer className="border-t border-slate-200 bg-white p-3">
                    {kontrolle || nichtsDa ? (
                        <button type="button" onClick={geheZurueck} className={`${ZWEITKNOPF} !min-h-14`}>{kontrolle ? 'Zurück' : 'Ohne Kontrolle zurück'}</button>
                    ) : (
                        <>
                            {stand.wirdGelesen && <p className="mb-2 text-center text-sm text-slate-600">Du kannst die Ware annehmen, sobald die Positionen gelesen sind.</p>}
                            {!stand.wirdGelesen && maengel === 0 && <p className="mb-2 text-center text-sm text-slate-600">Passt heißt: Menge, Abmessung und Werkstoff stimmen, keine sichtbaren Schäden.</p>}
                            <button type="button" onClick={() => void speichere()} disabled={sendet || stand.wirdGelesen || stand.sichertFotos} className={HAUPTKNOPF}>
                                {sendet && <Loader2 aria-hidden="true" className="h-5 w-5 motion-safe:animate-spin" />}
                                {hauptknopfText(maengel, lage.detail.bestellung !== null)}
                            </button>
                        </>
                    )}
                </footer>
            )}
        </div>
    )
}
