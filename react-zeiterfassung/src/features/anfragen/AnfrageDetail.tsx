import { useNavigate } from 'react-router-dom'
import { User } from 'lucide-react'
import { AnrufKnopf } from '../../components/AnrufKnopf'
import { AdressKarte, DetailKarte, KundenAngaben } from '../../components/DetailKarte'
import { LadeKreis } from '../../components/ListenKarte'
import type { Bild } from '../vorgaenge/bild'
import { BilderKarte } from '../vorgaenge/BilderKarte'
import { TagebuchKnopf } from '../vorgaenge/TagebuchKnopf'
import type { Anfrage } from './anfrage'

interface Props {
    anfrage: Anfrage
    bilder: Bild[]
    detailLaedt: boolean
    laeuftHoch: boolean
    onFotosHinzufuegen: () => void
}

/**
 * Detailansicht einer Anfrage in der Handy-App: Bilder, Bau-Tagebuch,
 * Projektadresse (sonst Kundenadresse, nur wenn es eine Straße gibt) und Kunde
 * mit Kundennummer, Ansprechpartner und Anruf.
 */
export function AnfrageDetail({ anfrage, bilder, detailLaedt, laeuftHoch, onFotosHinzufuegen }: Props) {
    const navigate = useNavigate()
    if (detailLaedt) {
        return <div className="p-4 space-y-4"><LadeKreis label="Anfrage wird geladen" /></div>
    }
    return (
        <div className="p-4 space-y-4">
            <BilderKarte
                titel="Anfrage-Bilder"
                bilder={bilder}
                laeuftHoch={laeuftHoch}
                onHinzufuegen={onFotosHinzufuegen}
                leerHinweis="Oben auf + tippen, um Bilder hinzuzufügen."
                vollansichtAlt="Anfragebild Vollansicht"
            />
            <TagebuchKnopf untertitel="Einträge und Infos" onClick={() => navigate(`/anfragen/${anfrage.id}/notizen`)} />
            {(anfrage.projektStrasse || anfrage.kundenStrasse) && (
                <AdressKarte
                    titel="Projektadresse"
                    strasse={anfrage.projektStrasse || anfrage.kundenStrasse}
                    plz={anfrage.projektPlz || anfrage.kundenPlz}
                    ort={anfrage.projektOrt || anfrage.kundenOrt}
                />
            )}
            <DetailKarte titel="Kunde" icon={User}>
                <p className="text-lg font-semibold text-slate-900 mb-3">{anfrage.kundenName}</p>
                <KundenAngaben kundennummer={anfrage.kundennummer} ansprechpartner={anfrage.ansprechpartner} className="space-y-3 mb-4" />
                <AnrufKnopf festnetz={anfrage.kundenTelefon} mobil={anfrage.kundenMobil} />
            </DetailKarte>
        </div>
    )
}
