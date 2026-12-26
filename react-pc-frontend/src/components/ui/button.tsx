import { cn } from '../../lib/utils';
import React from 'react';
import { Link, type LinkProps } from 'react-router-dom';

type Variant = 'default' | 'outline' | 'ghost' | 'secondary';
type Size = 'default' | 'sm';

const variantClasses: Record<Variant, string> = {
  default: 'bg-rose-600 text-white hover:bg-rose-700 border border-rose-600',
  outline: 'bg-white text-rose-700 border border-rose-200 hover:bg-rose-50',
  ghost: 'bg-transparent text-rose-700 hover:bg-rose-100',
  secondary: 'bg-slate-100 text-slate-800 border border-slate-200 hover:bg-slate-200'
};

const sizeClasses: Record<Size, string> = {
  default: 'px-4 py-2 text-sm rounded-lg',
  sm: 'px-3 py-1.5 text-sm rounded'
};

const GRUND = 'inline-flex items-center justify-center gap-2 transition-colors cursor-pointer focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-rose-500 focus-visible:ring-offset-1 disabled:opacity-50 disabled:cursor-not-allowed';

// ComponentProps statt ButtonHTMLAttributes: enthält in React 19 auch `ref` (z. B. um den Fokus zurückzugeben).
export interface ButtonProps extends React.ComponentProps<'button'> {
  variant?: Variant;
  size?: Size;
}

export const Button: React.FC<ButtonProps> = ({ className, variant = 'default', size = 'default', ...props }) => {
  return (
    <button
      className={cn(
        GRUND,
        variantClasses[variant],
        sizeClasses[size],
        className
      )}
      {...props}
    />
  );
};

/** Link auf eine andere Seite, der wie ein Knopf aussieht. Bleibt ein echter Link (Mittelklick, neuer Tab). */
export function LinkKnopf({ className, variant = 'default', size = 'default', ...props }: LinkProps & { variant?: Variant; size?: Size }) {
  return <Link className={cn(GRUND, variantClasses[variant], sizeClasses[size], className)} {...props} />;
}
