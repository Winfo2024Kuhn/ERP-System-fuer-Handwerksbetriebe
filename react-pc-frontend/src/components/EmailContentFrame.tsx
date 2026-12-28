import React, { useCallback, useLayoutEffect, useRef } from 'react';
import { cn } from '../lib/utils';
import { beobachteHoehe, passeHoeheAn, schreibeMail, type RahmenOptionen } from './emailRahmen';

interface EmailContentFrameProps extends Partial<RahmenOptionen> {
    html: string;
    className?: string;
}

/**
 * Zeigt fremdes E-Mail-HTML abgeschottet im iframe, sofort in voller Höhe.
 *
 * Inhalt und Höhe stehen vor dem ersten Zeichnen (`useLayoutEffect`). Auf `load` wird nicht gewartet: Das
 * Ereignis kommt erst, wenn das letzte externe Bild da ist, und das kann bei Newslettern ewig dauern.
 * Bilder passen die Höhe nur noch nach. Bausteine: `emailRahmen.ts`.
 */
export const EmailContentFrame: React.FC<EmailContentFrameProps> = ({ html, className, hideQuotes = false, keepForwardedContent = false }) => {
    const rahmenRef = useRef<HTMLIFrameElement>(null);
    const huelleRef = useRef<HTMLDivElement>(null);
    /** Dokument, in dem die Mail steht; hat der Rahmen ein anderes, ist sie weg. */
    const beschriebenRef = useRef<Document | null>(null);
    const aufraeumenRef = useRef<(() => void) | null>(null);
    const nachgeschriebenRef = useRef(false);

    const messen = useCallback(() => {
        if (rahmenRef.current && huelleRef.current) passeHoeheAn(rahmenRef.current, huelleRef.current);
    }, []);

    const schreiben = useCallback(() => {
        const dokument = rahmenRef.current?.contentDocument;
        if (!dokument) return;
        aufraeumenRef.current?.();
        beschriebenRef.current = dokument;
        schreibeMail(dokument, html, { hideQuotes, keepForwardedContent }, messen);
        messen();
        aufraeumenRef.current = beobachteHoehe(dokument, messen);
    }, [html, hideQuotes, keepForwardedContent, messen]);

    useLayoutEffect(() => {
        nachgeschriebenRef.current = false;
        schreiben();
        return () => {
            aufraeumenRef.current?.();
            aufraeumenRef.current = null;
        };
    }, [schreiben]);

    /** Manche Browser (Firefox) tauschen das leere Startdokument nachträglich aus: dann einmal neu schreiben. */
    const handleLoad = () => {
        const dokument = rahmenRef.current?.contentDocument;
        if (!dokument || dokument === beschriebenRef.current || nachgeschriebenRef.current) return;
        nachgeschriebenRef.current = true;
        schreiben();
    };

    return (
        <div ref={huelleRef} className="min-h-[60px]">
            <iframe
                ref={rahmenRef}
                className={cn('w-full h-full block border-none overflow-hidden', className)}
                onLoad={handleLoad}
                title="Inhalt der E-Mail"
                sandbox="allow-same-origin allow-popups allow-popups-to-escape-sandbox"
            />
        </div>
    );
};
