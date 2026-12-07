import { useNavigate } from 'react-router-dom'
import { User } from 'lucide-react'
import { AnrufKnopf } from '../../components/AnrufKnopf'
import { AdressKarte, DetailKarte, KundenAngaben } from '../../components/DetailKarte'
import { LadeKreis } from '../../components/ListenKarte'
import type { Bild } from '../vorgaenge/bild'
import { BilderKarte } from '../vorgaenge/BilderKarte'
import { TagebuchKnopf } from '../vorgaenge/TagebuchKnopf'
import type { Projekt } from './projekt'

interface Props {
    projekt: Projekt
    bilder: Bild[]
    detailLaedt: boolean
    laeuftHoch: boolean
    onFotosHinzufuegen: () => void
}

/**
 * Detailansicht eines Projekts in der Handy-App: Bilder, Bau-Tagebuch,
 * Kundeninformationen, Projektadresse (sonst Kundenadresse) und Kunde mit Anruf.
 */
export function ProjektDetail({ projekt, bilder, detailLaedt, laeuftHoch, onFotosHinzufuegen }: Props) {
    const navigate = useNavigate()
    if (detailLaedt) {
        return <div className="p-4 space-y-4"><LadeKreis label="Projekt wird geladen" /></div>
    }
    return (
        <div className="p-4 space-y-4">
            <BilderKarte
                titel="Projektbilder"
                bilder={bilder}
                laeuftHoch={laeuftHoch}
                onHinzufuegen={onFotosHinzufuegen}
                leerHinweis="Oben auf + tippen, um Bilder aufzunehmen."
                vollansichtAlt="Projektbild Vollansicht"
            />
            <TagebuchKnopf untertitel="Einträge anzeigen & hinzufügen" onClick={() => navigate(`/projekte/${projekt.id}/notizen`)} />
            {(projekt.ansprechpartner || projekt.kundennummer) && (
                <DetailKarte titel="Kundeninformationen" icon={User}>
                    <KundenAngaben kundennummer={projekt.kundennummer} ansprechpartner={projekt.ansprechpartner} />
                </DetailKarte>
            )}
            <AdressKarte
                titel="Projektadresse"
                strasse={projekt.projektStrasse || projekt.kundenStrasse}
                plz={projekt.projektPlz || projekt.kundenPlz}
                ort={projekt.projektOrt || projekt.kundenOrt}
            />
            <DetailKarte titel="Kunde" icon={User}>
                <p className="text-lg font-semibold text-slate-900 mb-3">{projekt.kundenName}</p>
                <AnrufKnopf festnetz={projekt.kundenTelefon} mobil={projekt.kundenMobil} />
            </DetailKarte>
        </div>
    )
}
