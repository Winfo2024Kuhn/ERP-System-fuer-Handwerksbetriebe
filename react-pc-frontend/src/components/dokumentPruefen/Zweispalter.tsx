import { useState, type HTMLAttributes, type ReactNode, type Ref } from 'react';
import { ArrowLeft, Eye } from 'lucide-react';
import { cn } from '../../lib/utils';
import { Button } from '../ui/button';

interface Props extends Omit<HTMLAttributes<HTMLDivElement>, 'children'> {
    ref?: Ref<HTMLDivElement>;
    /** Name des Bereichs für Vorleseprogramme. */
    name: string;
    /** Knopf auf schmalen Bildschirmen, z. B. „Beleg ansehen“. */
    ansehen: string;
    /** Die Datei. */
    links: ReactNode;
    /** Die Angaben. */
    children: ReactNode;
    /** Bleibt unter den Angaben stehen: Folge und Knöpfe. */
    fuss?: ReactNode;
}

/** Links die Datei, rechts die Angaben zum Prüfen. Unter 1024 px steht nur eins davon da, ein Knopf schaltet um. */
export function Zweispalter({ ref, name, ansehen, links, children, fuss, className, ...rest }: Props) {
    const [zeigtDatei, setZeigtDatei] = useState(false);
    return (
        <div ref={ref} tabIndex={-1} role="group" aria-label={name} {...rest}
            className={cn('grid min-h-0 flex-1 focus:outline-none lg:grid-cols-[minmax(0,1fr)_minmax(26rem,32rem)]', className)}>
            <div data-spalte="datei" className={cn('min-h-0 flex-col bg-slate-100 p-4 lg:flex', zeigtDatei ? 'flex' : 'hidden')}>
                <Button type="button" variant="outline" className="mb-3 min-h-11 self-start lg:hidden" onClick={() => setZeigtDatei(false)}><ArrowLeft className="h-4 w-4" aria-hidden="true" />Zurück zu den Angaben</Button>
                {links}
            </div>
            <div data-spalte="angaben" className={cn('min-h-0 flex-col border-slate-200 lg:flex lg:border-l', zeigtDatei ? 'hidden' : 'flex')}>
                <div className="min-h-0 flex-1 overflow-y-auto px-5 py-4">
                    <Button type="button" variant="outline" className="mb-5 min-h-11 w-full lg:hidden" onClick={() => setZeigtDatei(true)}><Eye className="h-4 w-4" aria-hidden="true" />{ansehen}</Button>
                    {children}
                </div>
                {fuss && <footer className="shrink-0 space-y-3 border-t border-slate-200 bg-slate-50 px-5 py-4">{fuss}</footer>}
            </div>
        </div>
    );
}
