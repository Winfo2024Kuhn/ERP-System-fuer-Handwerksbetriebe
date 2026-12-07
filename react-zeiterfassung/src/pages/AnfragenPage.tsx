import { useNavigate } from 'react-router-dom'
import { FileText } from 'lucide-react'
import { LadeKreis } from '../components/ListenKarte'
import { ListenKopf } from '../components/ListenKopf'
import { SuchFeld } from '../components/SuchFeld'
import { AnfrageDetail } from '../features/anfragen/AnfrageDetail'
import { AnfragenListe } from '../features/anfragen/AnfragenListe'
import { anfrageFotoAdresse, ladeAnfrage, ladeAnfrageBilder, ladeAnfragen } from '../features/anfragen/anfragenApi'
import { FotoUploadSheet } from '../features/vorgaenge/FotoUploadSheet'
import { useFotoUpload } from '../features/vorgaenge/useFotoUpload'
import { useVorgangAuswahl } from '../features/vorgaenge/useVorgangAuswahl'
import { useSuchListe } from '../hooks/useSuchListe'

interface AnfragenPageProps {
    mitarbeiter?: { id: number; name: string } | null
    syncStatus?: 'syncing' | 'done' | 'error'
    onSync?: () => void
}

/**
 * Anfragen in der Handy-App: Liste der offenen Anfragen mit Suche, ein Tipp
 * öffnet die Detailansicht (`?id=…` in der Adresse, auch aus dem Kalender),
 * dort Bilder, Bau-Tagebuch, Adresse und Kunde; Fotos über den Foto-Dialog.
 */
export default function AnfragenPage({ mitarbeiter, syncStatus, onSync }: AnfragenPageProps) {
    const navigate = useNavigate()
    const liste = useSuchListe(ladeAnfragen, 'Anfragen konnten nicht geladen werden. Bitte Verbindung prüfen und erneut öffnen.')
    const auswahl = useVorgangAuswahl({
        liste: liste.eintraege,
        listeLaedt: liste.laedt,
        ladeEinzeln: ladeAnfrage,
        ladeBilder: ladeAnfrageBilder,
        nichtGefunden: 'Anfrage nicht gefunden oder keine Verbindung. Bitte später erneut öffnen.',
    })
    const anfrage = auswahl.ausgewaehlt
    const upload = useFotoUpload({
        eintragId: anfrage?.id ?? null,
        adresse: anfrageFotoAdresse,
        mitarbeiterId: mitarbeiter?.id,
        nachHochladen: auswahl.bilderNeuLaden,
    })

    return (
        <div className="h-full flex flex-col bg-slate-50">
            <ListenKopf
                icon={FileText}
                titel={anfrage ? anfrage.bauvorhaben : 'Anfragen'}
                untertitel={anfrage?.kundenName}
                onZurueck={() => anfrage ? auswahl.zurueck() : navigate('/')}
                aktualisieren={anfrage ? undefined : {
                    label: 'Anfragen aktualisieren',
                    onClick: () => onSync?.(),
                    dreht: liste.laedt || syncStatus === 'syncing',
                }}
            />

            {!anfrage && (
                <SuchFeld wert={liste.suche} onAendern={liste.setSuche} platzhalter="Anfrage suchen..." label="Anfrage suchen" />
            )}

            {/* Siehe ProjektePage: overflow-auto gab beide Achsen frei und liess die
                Seite seitlich wegschieben; break-words bricht lange Woerter um. */}
            <div className="flex-1 overflow-y-auto overflow-x-hidden break-words">
                {liste.laedt ? (
                    <LadeKreis label="Anfragen werden geladen" />
                ) : anfrage ? (
                    <AnfrageDetail
                        anfrage={anfrage}
                        bilder={auswahl.bilder}
                        detailLaedt={auswahl.detailLaedt}
                        laeuftHoch={upload.laeuft}
                        onFotosHinzufuegen={upload.oeffnen}
                    />
                ) : (
                    <AnfragenListe anfragen={liste.eintraege} onWaehle={auswahl.waehle} />
                )}
            </div>

            <FotoUploadSheet upload={upload} />
        </div>
    )
}
