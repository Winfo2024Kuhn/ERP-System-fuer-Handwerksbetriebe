import { Briefcase, Cake, CalendarDays, Clock, FileText, Flag, GraduationCap, Inbox, Plane, Stethoscope, Truck, User, UserX } from 'lucide-react'
import type { ComponentType, SVGProps } from 'react'
import type { EintragArt, VerknuepfungArt } from './typen'

export type KalenderIcon = ComponentType<SVGProps<SVGSVGElement>>

/** Icon je Eintragsart – dasselbe Vokabular wie auf der Abwesenheiten-Seite. */
export const ART_ICONS: Record<EintragArt, KalenderIcon> = {
    URLAUB: Plane,
    KRANKHEIT: Stethoscope,
    ABWESEND: UserX,
    FORTBILDUNG: GraduationCap,
    ZEITAUSGLEICH: Clock,
    FEIERTAG: Flag,
    TERMIN: CalendarDays,
    ANFRAGE_FRIST: Inbox,
    GEBURTSTAG: Cake,
}

/** Icon je Verknüpfungsart (Projekt, Kunde, Lieferant, Anfrage). */
export const VERKNUEPFUNG_ICONS: Record<VerknuepfungArt, KalenderIcon> = {
    projekt: Briefcase,
    kunde: User,
    lieferant: Truck,
    anfrage: FileText,
}
