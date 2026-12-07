import { useNavigate } from 'react-router-dom'
import { Briefcase } from 'lucide-react'
import { LadeKreis } from '../components/ListenKarte'
import { ListenKopf } from '../components/ListenKopf'
import { SuchFeld } from '../components/SuchFeld'
import { ProjektDetail } from '../features/projekte/ProjektDetail'
import { ProjekteListe } from '../features/projekte/ProjekteListe'
import { ladeProjekt, ladeProjektBilder, ladeProjekte, projektFotoAdresse } from '../features/projekte/projekteApi'
import { FotoUploadSheet } from '../features/vorgaenge/FotoUploadSheet'
import { useFotoUpload } from '../features/vorgaenge/useFotoUpload'
import { useVorgangAuswahl } from '../features/vorgaenge/useVorgangAuswahl'
import { useSuchListe } from '../hooks/useSuchListe'

interface ProjektePageProps {
    mitarbeiter?: { id: number; name: string } | null
    syncStatus?: 'syncing' | 'done' | 'error'
    onSync?: () => void
}

/**
 * Projekte in der Handy-App: Liste der offenen Projekte mit Suche, ein Tipp
 * öffnet die Detailansicht (`?id=…` in der Adresse, auch aus dem Kalender),
 * dort Bilder, Bau-Tagebuch, Adresse und Kunde; Fotos über den Foto-Dialog.
 */
export default function ProjektePage({ mitarbeiter, syncStatus, onSync }: ProjektePageProps) {
    const navigate = useNavigate()
    const liste = useSuchListe(ladeProjekte, 'Projekte konnten nicht geladen werden. Bitte Verbindung prüfen und erneut öffnen.')
    const auswahl = useVorgangAuswahl({
        liste: liste.eintraege,
        listeLaedt: liste.laedt,
        ladeEinzeln: ladeProjekt,
        ladeBilder: ladeProjektBilder,
        nichtGefunden: 'Auftrag nicht gefunden oder keine Verbindung. Bitte später erneut öffnen.',
    })
    const projekt = auswahl.ausgewaehlt
    const upload = useFotoUpload({
        eintragId: projekt?.id ?? null,
        adresse: projektFotoAdresse,
        mitarbeiterId: mitarbeiter?.id,
        nachHochladen: auswahl.bilderNeuLaden,
    })

    return (
        <div className="h-full flex flex-col bg-slate-50">
            <ListenKopf
                icon={Briefcase}
                titel={projekt ? projekt.name : 'Projekte'}
                untertitel={projekt?.projektNummer}
                onZurueck={() => projekt ? auswahl.zurueck() : navigate('/')}
                aktualisieren={projekt ? undefined : {
                    label: 'Projekte aktualisieren',
                    onClick: () => onSync?.(),
                    dreht: liste.laedt || syncStatus === 'syncing',
                }}
            />

            {!projekt && (
                <SuchFeld wert={liste.suche} onAendern={liste.setSuche} platzhalter="Projekt suchen..." label="Projekt suchen" />
            )}

            {/* overflow-y-auto + overflow-x-hidden statt overflow-auto: letzteres gibt
                BEIDE Achsen frei, wodurch sich die Seite seitlich wegschieben liess,
                sobald ein Kind breiter als der Bildschirm war. In einer PWA fuehlt sich
                das nach Webseite statt nach App an. iOS laesst trotz overflow-x-hidden
                seitlich wischen, wenn etwas uebersteht – deshalb brechen lange Woerter
                (Kundenname, Ort) mit break-words um, statt ueberzustehen. */}
            <div className="flex-1 overflow-y-auto overflow-x-hidden break-words">
                {liste.laedt ? (
                    <LadeKreis label="Projekte werden geladen" />
                ) : projekt ? (
                    <ProjektDetail
                        projekt={projekt}
                        bilder={auswahl.bilder}
                        detailLaedt={auswahl.detailLaedt}
                        laeuftHoch={upload.laeuft}
                        onFotosHinzufuegen={upload.oeffnen}
                    />
                ) : (
                    <ProjekteListe projekte={liste.eintraege} onWaehle={auswahl.waehle} />
                )}
            </div>

            <FotoUploadSheet upload={upload} />
        </div>
    )
}
