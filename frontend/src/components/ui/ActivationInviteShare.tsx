import { useState } from 'react';
import { Button } from './Button.tsx';

interface ActivationInviteShareProps {
  recipientName: string;
  token: string;
  roleLabel: 'aluno' | 'profissional';
  expiresAt?: string | null;
  onDismiss?: () => void;
}

/**
 * Compartilhamento gratuito de convite de ativação (copiar token ou abrir WhatsApp `wa.me`),
 * ideal quando SMTP está desligado (`MAIL_ENABLED=false`).
 */
export function ActivationInviteShare({
  recipientName,
  token,
  roleLabel,
  expiresAt,
  onDismiss,
}: ActivationInviteShareProps) {
  const [copied, setCopied] = useState(false);

  const origin =
    typeof window !== 'undefined' && window.location?.origin
      ? window.location.origin
      : 'https://fit-manager-chi.vercel.app';
  const whatsappMessage = `Olá ${recipientName}! Seu acesso de ${roleLabel} no FitManager foi criado. Acesse ${origin}/login e use o token de ativação de uso único: ${token}`;
  const whatsappHref = `https://wa.me/?text=${encodeURIComponent(whatsappMessage)}`;

  async function handleCopy() {
    try {
      await navigator.clipboard.writeText(token);
      setCopied(true);
    } catch {
      setCopied(false);
    }
  }

  return (
    <div
      role="region"
      aria-label={`Convite de ativação para ${recipientName}`}
      className="space-y-2.5 rounded-xl border border-brand-soft-border bg-brand-soft p-4 text-sm text-ink"
    >
      <div role="status" aria-live="polite" className="space-y-0.5">
        <p className="font-semibold">
          Convite de ativação emitido para {recipientName}
        </p>
        <p className="text-xs text-ink-muted">
          Copie ou envie pelo WhatsApp agora — este token não será exibido novamente.
          {expiresAt ? ` Válido até ${new Date(expiresAt).toLocaleString('pt-BR')}.` : ''}
        </p>
      </div>

      <code className="block min-w-0 overflow-x-auto rounded border border-border-default bg-surface px-2.5 py-1.5 font-mono text-xs text-ink">
        {token}
      </code>

      <div className="flex flex-wrap items-center gap-2">
        <Button size="sm" variant="secondary" onClick={() => void handleCopy()}>
          {copied ? 'Copiado!' : 'Copiar token'}
        </Button>
        <a
          href={whatsappHref}
          target="_blank"
          rel="noopener noreferrer"
          className="inline-flex min-h-9 items-center rounded-lg bg-emerald-600 px-3 py-1.5 text-xs font-semibold text-white transition hover:bg-emerald-700 focus-visible:ring-2 focus-visible:ring-emerald-600 focus-visible:outline-none"
        >
          Enviar no WhatsApp
        </a>
        {onDismiss && (
          <Button size="sm" variant="ghost" onClick={onDismiss}>
            Ocultar
          </Button>
        )}
      </div>
    </div>
  );
}
