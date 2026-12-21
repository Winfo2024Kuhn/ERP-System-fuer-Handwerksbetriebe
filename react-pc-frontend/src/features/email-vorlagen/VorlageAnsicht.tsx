import { useEffect, useMemo, useRef, useState } from 'react';
import { Check, Copy, Eye, Lock, Mail, Pencil, Trash2 } from 'lucide-react';
import { Button } from '../../components/ui/button';
import { Card } from '../../components/ui/card';
import { useToast } from '../../components/ui/toast';
import { cn } from '../../lib/utils';
import { htmlToText, sanitizeHtml } from '../../lib/htmlSanitizer';
import { KATEGORIE_BADGE, KATEGORIE_LABEL, NUR_ADMINS_HINWEIS, type EmailTemplate, type Kategorie } from './typen';
import { betreffVorschau, renderPreview } from './vorschau';

/* ─── Ansicht: Kopf, Umschalter und Vorschau einer Vorlage ─── */
export function VorlageAnsicht({
  template,
  dokumenttypLabel,
  useSampleData,
  onToggleSample,
  onEdit,
  onDelete,
  kategorie
}: {
  template: EmailTemplate;
  dokumenttypLabel: string;
  useSampleData: boolean;
  onToggleSample: () => void;
  /** Fehlt bei Nicht-Admins – dann steht dort ein Hinweis statt der Knöpfe. */
  onEdit?: () => void;
  onDelete?: () => void;
  kategorie: Kategorie;
}) {
  const toast = useToast();
  const [copied, setCopied] = useState<'text' | 'html' | null>(null);
  const kopiertTimer = useRef<ReturnType<typeof setTimeout> | null>(null);

  // „Kopiert“-Timer beim Verlassen der Ansicht aufräumen.
  useEffect(() => () => {
    if (kopiertTimer.current) clearTimeout(kopiertTimer.current);
  }, []);

  // renderPreview bereinigt schon; die Anzeige bereinigt trotzdem sichtbar hier,
  // direkt vor dangerouslySetInnerHTML (Regel in FRONTEND_UI.md).
  const preview = useMemo(
    () => sanitizeHtml(renderPreview(template.htmlBody, useSampleData)),
    [template.htmlBody, useSampleData]
  );

  const subjectPreview = useMemo(
    () => betreffVorschau(template.subjectTemplate, useSampleData),
    [template.subjectTemplate, useSampleData]
  );

  const onCopy = async (type: 'text' | 'html', content: string) => {
    try {
      await navigator.clipboard.writeText(content);
      setCopied(type);
      if (kopiertTimer.current) clearTimeout(kopiertTimer.current);
      kopiertTimer.current = setTimeout(() => setCopied(null), 2000);
    } catch {
      toast.error('Kopieren hat nicht geklappt. Bitte den Text von Hand markieren und kopieren.');
    }
  };

  return (
    <div className="space-y-4">
      {/* Header */}
      <Card className="border-rose-100 shadow-lg overflow-hidden">
        <div className="px-6 py-4 flex items-center justify-between">
          <div className="flex items-center gap-3 min-w-0">
            <div className="flex-shrink-0 w-10 h-10 rounded-lg bg-rose-50 flex items-center justify-center">
              <Mail className="w-5 h-5 text-rose-600" />
            </div>
            <div className="min-w-0">
              <h3 className="text-lg font-semibold text-slate-900 truncate">{template.name}</h3>
              <div className="flex flex-wrap gap-1 mt-0.5">
                <span
                  className={cn(
                    'text-xs px-2 py-0.5 rounded-full font-medium',
                    KATEGORIE_BADGE[kategorie]
                  )}
                >
                  {KATEGORIE_LABEL[kategorie]}
                </span>
                <span className="text-xs px-2 py-0.5 rounded-full bg-rose-50 text-rose-600 font-medium">
                  {dokumenttypLabel}
                </span>
                {template.aktiv === false && (
                  <span className="text-xs px-2 py-0.5 rounded-full bg-slate-100 text-slate-500">
                    inaktiv
                  </span>
                )}
              </div>
            </div>
          </div>
          {onEdit && onDelete ? (
            <div className="flex gap-2 flex-shrink-0">
              <Button
                variant="outline"
                size="sm"
                className="border-rose-300 text-rose-700 hover:bg-rose-50"
                onClick={onEdit}
              >
                <Pencil className="w-4 h-4" /> Bearbeiten
              </Button>
              <Button
                variant="ghost"
                size="sm"
                className="text-red-500 hover:text-red-700 hover:bg-red-50"
                onClick={onDelete}
                aria-label="Vorlage löschen"
                title="Vorlage löschen"
              >
                <Trash2 className="w-4 h-4" />
              </Button>
            </div>
          ) : (
            <p className="flex items-center gap-1.5 text-xs text-slate-500 flex-shrink-0">
              <Lock className="w-3.5 h-3.5" aria-hidden="true" />
              {NUR_ADMINS_HINWEIS}
            </p>
          )}
        </div>
      </Card>

      {/* Preview Toggle */}
      <Card className="border-slate-100 shadow-sm overflow-hidden">
        <div className="px-5 py-3 flex items-center justify-between">
          <div className="flex items-center gap-2">
            <Eye className="w-4 h-4 text-slate-400" />
            <span className="text-sm font-medium text-slate-700">Vorschau-Modus</span>
          </div>
          <div className="inline-flex rounded border border-slate-200 overflow-hidden text-xs">
            <button
              type="button"
              className={cn(
                'px-3 py-1.5',
                useSampleData
                  ? 'bg-rose-600 text-white'
                  : 'bg-white text-slate-600 hover:bg-slate-50'
              )}
              onClick={() => {
                if (!useSampleData) onToggleSample();
              }}
            >
              Mit Beispieldaten
            </button>
            <button
              type="button"
              className={cn(
                'px-3 py-1.5 border-l border-slate-200',
                !useSampleData
                  ? 'bg-rose-600 text-white'
                  : 'bg-white text-slate-600 hover:bg-slate-50'
              )}
              onClick={() => {
                if (useSampleData) onToggleSample();
              }}
            >
              Platzhalter sichtbar
            </button>
          </div>
        </div>
      </Card>

      {/* Preview */}
      <Card className="border-slate-100 shadow-lg overflow-hidden">
        <div className="px-6 py-3 border-b border-slate-100 bg-slate-50/50 flex items-center justify-between">
          <div className="flex items-center gap-2 min-w-0">
            <span className="text-xs uppercase tracking-wide text-slate-400 flex-shrink-0">
              Betreff:
            </span>
            <span className="text-sm font-medium text-slate-700 truncate">
              {subjectPreview || '–'}
            </span>
          </div>
          <div className="flex gap-2 flex-shrink-0">
            <Button
              variant="outline"
              size="sm"
              className="h-7 text-xs"
              onClick={() => onCopy('text', htmlToText(preview || ''))}
              aria-label={copied === 'text' ? 'Text kopiert' : 'Text kopieren'}
            >
              {copied === 'text' ? (
                <Check className="w-3.5 h-3.5 text-emerald-600" />
              ) : (
                <Copy className="w-3.5 h-3.5" />
              )}
              {copied === 'text' ? 'Kopiert' : 'Text'}
            </Button>
            <Button
              variant="outline"
              size="sm"
              className="h-7 text-xs"
              onClick={() => onCopy('html', preview || '')}
              aria-label={copied === 'html' ? 'HTML kopiert' : 'HTML kopieren'}
            >
              {copied === 'html' ? (
                <Check className="w-3.5 h-3.5 text-emerald-600" />
              ) : (
                <Copy className="w-3.5 h-3.5" />
              )}
              {copied === 'html' ? 'Kopiert' : 'HTML'}
            </Button>
          </div>
        </div>
        <div
          className="min-h-[400px] p-6 bg-white prose prose-slate max-w-none rich-text-einheitlich"
          dangerouslySetInnerHTML={{ __html: preview || '' }}
        />
      </Card>
    </div>
  );
}
