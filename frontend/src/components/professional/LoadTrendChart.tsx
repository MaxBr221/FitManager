import type { ExerciseLoadTrend } from '../../professional/types.ts';

interface LoadTrendChartProps {
  trends: ExerciseLoadTrend[];
}

const DIRECTION_COLOR: Record<string, string> = {
  IMPROVING: '#059669',
  STABLE: '#64748b',
  DECLINING: '#dc2626',
  INSUFFICIENT_DATA: '#94a3b8',
};

/**
 * Mini gráfico SVG puro (zero dependências externas, custo \$0) comparando carga máxima anterior
 * vs. atual dos exercícios analisados pelo Assistente Analítico (IA-03).
 */
export function LoadTrendChart({ trends }: LoadTrendChartProps) {
  if (trends.length === 0) {
    return null;
  }

  const visible = trends.slice(0, 6);
  const maxLoad = Math.max(
    1,
    ...visible.flatMap((item) => [item.previousMaxLoadKg, item.currentMaxLoadKg]),
  );

  return (
    <div className="space-y-2 rounded-lg border border-border-default bg-surface p-3">
      <p className="text-xs font-semibold text-ink">
        Evolução de carga máxima (anterior → atual)
      </p>
      <ul className="space-y-2">
        {visible.map((item) => {
          const prevPct = Math.max(4, Math.round((item.previousMaxLoadKg / maxLoad) * 100));
          const currPct = Math.max(4, Math.round((item.currentMaxLoadKg / maxLoad) * 100));
          const color = DIRECTION_COLOR[item.direction] ?? '#64748b';
          const deltaLabel =
            item.deltaLoadKg > 0
              ? `+${item.deltaLoadKg.toLocaleString('pt-BR')} kg`
              : `${item.deltaLoadKg.toLocaleString('pt-BR')} kg`;

          return (
            <li key={item.exerciseId} className="space-y-1">
              <div className="flex items-center justify-between gap-2 text-xs">
                <span className="truncate font-medium text-ink">{item.exerciseName}</span>
                <span className="shrink-0 font-semibold" style={{ color }}>
                  {item.previousMaxLoadKg.toLocaleString('pt-BR')} →{' '}
                  {item.currentMaxLoadKg.toLocaleString('pt-BR')} kg ({deltaLabel})
                </span>
              </div>
              <svg
                viewBox="0 0 100 12"
                preserveAspectRatio="none"
                role="img"
                aria-label={`${item.exerciseName}: de ${item.previousMaxLoadKg} kg para ${item.currentMaxLoadKg} kg`}
                className="h-3 w-full"
              >
                <rect x="0" y="0" width={prevPct} height="5" rx="2" fill="#cbd5e1" />
                <rect x="0" y="6" width={currPct} height="5" rx="2" fill={color} />
              </svg>
            </li>
          );
        })}
      </ul>
    </div>
  );
}
