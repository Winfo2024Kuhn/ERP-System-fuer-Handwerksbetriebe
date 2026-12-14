import type { ComponentType, SVGProps } from 'react'

/** Eine Zeile „Symbol, Beschriftung, Wert“ in den Kalender-Details (innerhalb eines `<dl>`). */
export function InfoZeile({ icon: Icon, label, wert }: { icon: ComponentType<SVGProps<SVGSVGElement>>; label: string; wert: string }) {
    return (
        <div className="flex items-center gap-3 py-3 first:pt-0 last:pb-0">
            <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-lg bg-slate-100">
                <Icon aria-hidden="true" className="h-4 w-4 text-slate-600" />
            </span>
            <div className="min-w-0">
                <dt className="text-xs text-slate-500">{label}</dt>
                <dd className="break-words text-sm font-medium text-slate-900">{wert}</dd>
            </div>
        </div>
    )
}
