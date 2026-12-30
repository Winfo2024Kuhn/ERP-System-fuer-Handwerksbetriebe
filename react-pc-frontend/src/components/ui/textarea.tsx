import { forwardRef, type TextareaHTMLAttributes } from 'react';
import { cn } from '../../lib/utils';

/** Mehrzeiliges Textfeld, sieht aus wie `Input`. Mit `aria-invalid` wird der Rahmen rot. */
export const Textarea = forwardRef<HTMLTextAreaElement, TextareaHTMLAttributes<HTMLTextAreaElement>>(({ className, rows = 2, ...props }, ref) => {
    const falsch = props['aria-invalid'] === true || props['aria-invalid'] === 'true';
    return (
        <textarea ref={ref} rows={rows} {...props} className={cn(
            'w-full resize-y rounded border px-3 py-2 text-sm text-slate-900 focus:outline-none focus:ring-2 focus:ring-rose-500',
            falsch ? 'border-red-500' : 'border-slate-200',
            className,
        )} />
    );
});
Textarea.displayName = 'Textarea';
