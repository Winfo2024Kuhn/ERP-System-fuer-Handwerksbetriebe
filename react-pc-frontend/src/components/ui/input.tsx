import { cn } from '../../lib/utils';
import React from 'react';

export type InputProps = React.InputHTMLAttributes<HTMLInputElement>;

export const Input = React.forwardRef<HTMLInputElement, InputProps>(({ className, ...props }, ref) => (
  <input
    ref={ref}
    className={cn(
      'w-full border border-slate-200 rounded px-3 py-2 text-sm max-sm:min-h-11 text-slate-900 focus:outline-none focus:ring-2 focus:ring-rose-500',
      className
    )}
    {...props}
  />
));
Input.displayName = 'Input';
