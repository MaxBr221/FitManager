import { formatLocalDate } from '../student/format.ts';

export interface TrendPoint {
  date: string;
  value: number;
}

interface AssessmentTrendChartProps {
  title: string;
  unit: string;
  points: TrendPoint[];
}

const valueFormatter = new Intl.NumberFormat('pt-BR', {
  minimumFractionDigits: 0,
  maximumFractionDigits: 2,
});

function formatValue(value: number, unit: string): string {
  const formatted = valueFormatter.format(value);
  return unit === '%' ? `${formatted}%` : `${formatted} ${unit}`;
}

/**
 * Gráfico de linha SVG leve e acessível para evolução de avaliações físicas (AVA-05),
 * sem dependências externas e responsivo em telas móveis.
 */
export function AssessmentTrendChart({
  title,
  unit,
  points,
}: AssessmentTrendChartProps) {
  if (points.length === 0) {
    return (
      <div className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
        <h3 className="text-sm font-semibold text-slate-900">{title}</h3>
        <p className="mt-3 text-xs text-slate-500">
          Sem registros suficientes para exibir o gráfico.
        </p>
      </div>
    );
  }

  const width = 320;
  const height = 120;
  const padX = 16;
  const padY = 18;
  const innerW = width - padX * 2;
  const innerH = height - padY * 2;

  const values = points.map((p) => p.value);
  const minVal = Math.min(...values);
  const maxVal = Math.max(...values);
  const span = maxVal - minVal;

  const coords = points.map((point, index) => {
    const x =
      points.length === 1
        ? width / 2
        : padX + (index / (points.length - 1)) * innerW;
    const y =
      span === 0
        ? height / 2
        : padY + (1 - (point.value - minVal) / span) * innerH;
    return { ...point, x, y };
  });

  const polyline = coords.map((c) => `${c.x.toFixed(1)},${c.y.toFixed(1)}`).join(' ');
  const first = points[0];
  const last = points[points.length - 1];
  const ariaLabel =
    points.length === 1
      ? `${title}: ${formatValue(first.value, unit)} em ${formatLocalDate(first.date)} (1 registro)`
      : `${title}: de ${formatValue(first.value, unit)} em ${formatLocalDate(first.date)} para ${formatValue(last.value, unit)} em ${formatLocalDate(last.date)} (${points.length} registros)`;

  return (
    <div className="min-w-0 rounded-2xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <h3 className="text-sm font-semibold text-slate-900">{title}</h3>
        <span className="text-xs font-medium text-slate-500">
          {formatValue(minVal, unit)} – {formatValue(maxVal, unit)}
        </span>
      </div>

      <svg
        viewBox={`0 0 ${width} ${height}`}
        role="img"
        aria-label={ariaLabel}
        className="mt-3 h-auto w-full max-w-full overflow-hidden"
      >
        <title>{ariaLabel}</title>
        <line
          x1={padX}
          y1={height - padY}
          x2={width - padX}
          y2={height - padY}
          stroke="#e2e8f0"
          strokeWidth="1"
        />
        <line
          x1={padX}
          y1={padY}
          x2={width - padX}
          y2={padY}
          stroke="#f1f5f9"
          strokeWidth="1"
          strokeDasharray="4 4"
        />
        {coords.length > 1 && (
          <polyline
            fill="none"
            stroke="#0f172a"
            strokeWidth="2.5"
            strokeLinecap="round"
            strokeLinejoin="round"
            points={polyline}
          />
        )}
        {coords.map((point) => (
          <circle
            key={`${point.date}-${point.x}`}
            cx={point.x}
            cy={point.y}
            r="4"
            fill="#0f172a"
            stroke="#ffffff"
            strokeWidth="2"
          />
        ))}
      </svg>

      <div className="mt-2 flex items-center justify-between gap-2 text-[11px] text-slate-500">
        <span>{formatLocalDate(first.date)}</span>
        {points.length > 1 && <span>{formatLocalDate(last.date)}</span>}
      </div>
    </div>
  );
}
