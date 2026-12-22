import type {
  Equipment,
  ExecutedExerciseStatus,
  ExperienceLevel,
  MuscleGroup,
  WorkoutSessionStatus,
} from './types.ts';

const dateFormatter = new Intl.DateTimeFormat('pt-BR', {
  day: '2-digit',
  month: '2-digit',
  year: 'numeric',
  timeZone: 'UTC',
});

const dateTimeFormatter = new Intl.DateTimeFormat('pt-BR', {
  day: '2-digit',
  month: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
});

const decimalFormatter = new Intl.NumberFormat('pt-BR', {
  minimumFractionDigits: 1,
  maximumFractionDigits: 1,
});

const integerFormatter = new Intl.NumberFormat('pt-BR');

export function formatFirstName(fullName: string): string {
  const first = fullName.trim().split(/\s+/)[0];
  return first || fullName;
}

export function formatLocalDate(isoDate: string): string {
  const date = new Date(`${isoDate}T00:00:00Z`);
  if (Number.isNaN(date.getTime())) {
    return isoDate;
  }
  return dateFormatter.format(date);
}

export function formatDateTime(isoInstant: string): string {
  const date = new Date(isoInstant);
  if (Number.isNaN(date.getTime())) {
    return isoInstant;
  }
  return dateTimeFormatter.format(date);
}

export function formatValidityRange(
  startsOn: string | null,
  endsOn: string | null,
): string | null {
  if (startsOn && endsOn) {
    return `${formatLocalDate(startsOn)} até ${formatLocalDate(endsOn)}`;
  }
  if (startsOn) {
    return `A partir de ${formatLocalDate(startsOn)}`;
  }
  if (endsOn) {
    return `Até ${formatLocalDate(endsOn)}`;
  }
  return null;
}

export function formatExperienceLevel(level: ExperienceLevel | null): string {
  switch (level) {
    case 'BEGINNER':
      return 'Iniciante';
    case 'INTERMEDIATE':
      return 'Intermediário';
    case 'ADVANCED':
      return 'Avançado';
    default:
      return 'Não informado';
  }
}

export function getSessionStatusMeta(status: WorkoutSessionStatus): {
  label: string;
  badgeClassName: string;
} {
  switch (status) {
    case 'COMPLETED':
      return {
        label: 'Concluída',
        badgeClassName: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
      };
    case 'IN_PROGRESS':
      return {
        label: 'Em andamento',
        badgeClassName: 'bg-amber-50 text-amber-800 ring-amber-200',
      };
    case 'CANCELLED':
      return {
        label: 'Cancelada',
        badgeClassName: 'bg-slate-100 text-slate-600 ring-slate-200',
      };
  }
}

export function getExecutedExerciseStatusMeta(status: ExecutedExerciseStatus): {
  label: string;
  badgeClassName: string;
} {
  switch (status) {
    case 'COMPLETED':
      return {
        label: 'Concluído',
        badgeClassName: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
      };
    case 'SKIPPED':
      return {
        label: 'Pulado',
        badgeClassName: 'bg-slate-100 text-slate-600 ring-slate-200',
      };
    case 'PENDING':
      return {
        label: 'Pendente',
        badgeClassName: 'bg-amber-50 text-amber-800 ring-amber-200',
      };
  }
}

export function formatWeeklyAverage(value: number): string {
  return decimalFormatter.format(value);
}

export function formatVolumeKg(volumeKg: number | null): string {
  if (volumeKg === null) {
    return '—';
  }
  return `${integerFormatter.format(Math.round(volumeKg))} kg`;
}

const MUSCLE_GROUP_LABELS: Record<MuscleGroup, string> = {
  CHEST: 'Peito',
  BACK: 'Costas',
  SHOULDERS: 'Ombros',
  BICEPS: 'Bíceps',
  TRICEPS: 'Tríceps',
  FOREARMS: 'Antebraço',
  CORE: 'Core / Abdômen',
  QUADRICEPS: 'Quadríceps',
  HAMSTRINGS: 'Posterior de coxa',
  GLUTES: 'Glúteos',
  CALVES: 'Panturrilha',
  FULL_BODY: 'Corpo inteiro',
  CARDIO: 'Cardio',
  MOBILITY: 'Mobilidade',
  OTHER: 'Outro',
};

const EQUIPMENT_LABELS: Record<Equipment, string> = {
  BARBELL: 'Barra',
  DUMBBELL: 'Halteres',
  MACHINE: 'Máquina',
  CABLE: 'Cabo / Polia',
  BODYWEIGHT: 'Peso corporal',
  KETTLEBELL: 'Kettlebell',
  RESISTANCE_BAND: 'Elástico',
  BENCH: 'Banco',
  CARDIO_MACHINE: 'Aparelho cardio',
  OTHER: 'Outro',
};

const loadKgFormatter = new Intl.NumberFormat('pt-BR', {
  minimumFractionDigits: 0,
  maximumFractionDigits: 2,
});

export function formatMuscleGroup(group: MuscleGroup | null): string | null {
  return group ? MUSCLE_GROUP_LABELS[group] : null;
}

export function formatEquipment(equipment: Equipment | null): string | null {
  return equipment ? EQUIPMENT_LABELS[equipment] : null;
}

export function formatSuggestedLoadKg(loadKg: number | null): string {
  if (loadKg === null) {
    return 'Livre / a definir';
  }
  return `${loadKgFormatter.format(loadKg)} kg`;
}

export function formatRestSeconds(restSeconds: number | null): string {
  if (restSeconds === null) {
    return 'Livre';
  }
  if (restSeconds < 60) {
    return `${restSeconds} s`;
  }
  const minutes = Math.floor(restSeconds / 60);
  const seconds = restSeconds % 60;
  return seconds === 0 ? `${minutes} min` : `${minutes} min ${seconds} s`;
}
