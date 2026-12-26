import type { ExerciseResponse } from './types.ts';

export interface PlanTemplateDivision {
  code: string;
  title: string;
  keywords: string[];
  sets: number;
  reps: string;
  restSeconds: number;
}

export interface WorkoutPlanTemplate {
  id: string;
  name: string;
  goal: string;
  description: string;
  divisions: PlanTemplateDivision[];
}

/**
 * Templates gratuitos em memória (zero migration, zero custo) que montam divisões e vinculam
 * automaticamente exercícios existentes no catálogo ativo da academia.
 */
export const WORKOUT_PLAN_TEMPLATES: WorkoutPlanTemplate[] = [
  {
    id: 'full-body',
    name: 'Full Body Iniciante',
    goal: 'Adaptação e condicionamento geral',
    description: '2 treinos completos para quem está começando (3 séries de 12-15).',
    divisions: [
      {
        code: 'A',
        title: 'Corpo inteiro A',
        keywords: ['agachamento', 'supino', 'remada', 'prancha'],
        sets: 3,
        reps: '12-15',
        restSeconds: 60,
      },
      {
        code: 'B',
        title: 'Corpo inteiro B',
        keywords: ['leg press', 'puxada', 'desenvolvimento', 'elevação'],
        sets: 3,
        reps: '12-15',
        restSeconds: 60,
      },
    ],
  },
  {
    id: 'ab-upper-lower',
    name: 'AB Superior / Inferior',
    goal: 'Hipertrofia e força equilibrada',
    description: 'Divisão clássica A (Superiores) e B (Inferiores).',
    divisions: [
      {
        code: 'A',
        title: 'Superiores',
        keywords: ['supino', 'remada', 'desenvolvimento', 'puxada', 'bíceps', 'tríceps'],
        sets: 3,
        reps: '8-12',
        restSeconds: 75,
      },
      {
        code: 'B',
        title: 'Inferiores',
        keywords: ['agachamento', 'leg press', 'cadeira extensora', 'mesa flexora', 'panturrilha'],
        sets: 3,
        reps: '10-12',
        restSeconds: 75,
      },
    ],
  },
  {
    id: 'abc-hypertrophy',
    name: 'ABC Hipertrofia',
    goal: 'Ganho de massa muscular',
    description: '3 divisões clássicas (Peito/Tríceps, Costas/Bíceps, Pernas/Ombros).',
    divisions: [
      {
        code: 'A',
        title: 'Peito e Tríceps',
        keywords: ['supino', 'crucifixo', 'tríceps'],
        sets: 4,
        reps: '8-12',
        restSeconds: 60,
      },
      {
        code: 'B',
        title: 'Costas e Bíceps',
        keywords: ['puxada', 'remada', 'bíceps', 'rosca'],
        sets: 4,
        reps: '8-12',
        restSeconds: 60,
      },
      {
        code: 'C',
        title: 'Pernas e Ombros',
        keywords: ['agachamento', 'leg press', 'desenvolvimento', 'elevação'],
        sets: 4,
        reps: '10-12',
        restSeconds: 75,
      },
    ],
  },
];

/** Encontra exercícios ativos do catálogo que combinam com as palavras-chave da divisão. */
export function resolveTemplateExercises(
  catalog: ExerciseResponse[],
  keywords: string[],
): ExerciseResponse[] {
  const used = new Set<string>();
  const matched: ExerciseResponse[] = [];
  for (const kw of keywords) {
    const normalized = kw.toLocaleLowerCase('pt-BR');
    const found = catalog.find(
      (ex) =>
        ex.active &&
        !used.has(ex.id) &&
        ex.name.toLocaleLowerCase('pt-BR').includes(normalized),
    );
    if (found) {
      used.add(found.id);
      matched.push(found);
    }
  }
  return matched;
}
