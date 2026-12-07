import { Building2, Users } from 'lucide-react'
import { AnrufKnopf } from '../../components/AnrufKnopf'
import { AdressKarte, DetailKarte, KundenAngaben } from '../../components/DetailKarte'
import { MailKnopf } from '../../components/MailKnopf'
import type { Kunde } from './kunde'

/** Detailansicht eines Kunden in der Handy-App: Angaben, Kontakt (Anruf, E-Mail) und Adresse mit Karte. */
export function KundeDetail({ kunde }: { kunde: Kunde }) {
    return (
        <div className="p-4 space-y-4">
            {(kunde.kundennummer || kunde.ansprechspartner) && (
                <DetailKarte titel="Kundeninformationen" icon={Users}>
                    <KundenAngaben kundennummer={kunde.kundennummer} ansprechpartner={kunde.ansprechspartner} />
                </DetailKarte>
            )}
            <DetailKarte titel="Kontaktdaten" icon={Building2}>
                <div className="space-y-4">
                    <AnrufKnopf festnetz={kunde.telefon} mobil={kunde.mobiltelefon} />
                    <MailKnopf email={kunde.email} />
                </div>
            </DetailKarte>
            {(kunde.strasse || kunde.ort) && (
                <AdressKarte titel="Adresse" strasse={kunde.strasse} plz={kunde.plz} ort={kunde.ort} />
            )}
        </div>
    )
}
