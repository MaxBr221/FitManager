export type ExperienceLevel = 'BEGINNER' | 'INTERMEDIATE' | 'ADVANCED';
export type UserStatus = 'PENDING_ACTIVATION' | 'ACTIVE' | 'INACTIVE';
export type WorkoutPlanStatus = 'DRAFT' | 'RELEASED' | 'ARCHIVED';
export type WorkoutSessionStatus = 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED';

export interface StudentSelfResponse {
  studentId: string;
  membershipId: string;
  userId: string;
  academy: {
    academyId: string;
    name: string;
    active: boolean;
  };
  registration: {
    name: string;
    email: string;
    phone: string | null;
    createdAt: string;
    updatedAt: string;
  };
  membership: {
    active: boolean;
    userStatus: UserStatus;
    linkedAt: string;
    updatedAt: string;
    deactivatedAt: string | null;
  };
  trainingGoal: string | null;
  experienceLevel: ExperienceLevel | null;
  availability: string | null;
  generatedAt: string;
}

export interface WorkoutPlanResponse {
  id: string;
  studentId: string;
  createdByUserId: string;
  sourcePlanId: string | null;
  title: string;
  goal: string | null;
  notes: string | null;
  status: WorkoutPlanStatus;
  startsOn: string | null;
  endsOn: string | null;
  releasedAt: string | null;
  archivedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface StudentWorkoutDayResponse {
  id: string;
  workoutPlanId: string;
  divisionCode: string;
  title: string;
  position: number;
  notes: string | null;
  exercisesCount: number;
}

export type MuscleGroup =
  | 'CHEST'
  | 'BACK'
  | 'SHOULDERS'
  | 'BICEPS'
  | 'TRICEPS'
  | 'FOREARMS'
  | 'CORE'
  | 'QUADRICEPS'
  | 'HAMSTRINGS'
  | 'GLUTES'
  | 'CALVES'
  | 'FULL_BODY'
  | 'CARDIO'
  | 'MOBILITY'
  | 'OTHER';

export type Equipment =
  | 'BARBELL'
  | 'DUMBBELL'
  | 'MACHINE'
  | 'CABLE'
  | 'BODYWEIGHT'
  | 'KETTLEBELL'
  | 'RESISTANCE_BAND'
  | 'BENCH'
  | 'CARDIO_MACHINE'
  | 'OTHER';

export type ExerciseOrigin = 'GLOBAL' | 'CUSTOM';

export interface ExerciseSummary {
  id: string;
  name: string;
  muscleGroup: MuscleGroup | null;
  equipment: Equipment | null;
  videoUrl: string | null;
  origin: ExerciseOrigin;
  active: boolean;
}

export interface PrescribedExerciseResponse {
  id: string;
  workoutDayId: string;
  exerciseId: string;
  exercise: ExerciseSummary;
  position: number;
  sets: number;
  reps: string;
  suggestedLoadKg: number | null;
  restSeconds: number | null;
  notes: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface WorkoutSessionSummaryResponse {
  prescribedExercisesCount: number;
  completedPrescribedExercisesCount: number;
  skippedPrescribedExercisesCount: number;
  extraExercisesCount: number;
  completedSetsCount: number;
  totalVolumeKg: number | null;
}

/** Subconjunto de `WorkoutSessionResponse` usado no painel inicial (omite lista `exercises`). */
export interface WorkoutSessionResponse {
  id: string;
  studentId: string;
  workoutPlanId: string | null;
  workoutDayId: string | null;
  status: WorkoutSessionStatus;
  startedAt: string;
  completedAt: string | null;
  cancelledAt: string | null;
  notes: string | null;
  createdAt: string;
  updatedAt: string;
  summary: WorkoutSessionSummaryResponse;
}

export type ExecutedExerciseOrigin = 'PRESCRIBED' | 'EXTRA';
export type ExecutedExerciseStatus = 'PENDING' | 'COMPLETED' | 'SKIPPED';

export interface ExecutedSetResponse {
  id: string;
  setNumber: number;
  performedReps: number | null;
  performedLoadKg: number | null;
  completed: boolean;
  notes: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface SaveExecutedSetPayload {
  performedReps: number | null;
  performedLoadKg: number | null;
  completed: boolean;
  notes: string | null;
}

export interface PrescribedSnapshotResponse {
  prescribedExerciseId: string | null;
  sets: number;
  reps: string;
  loadKg: number | null;
  restSeconds: number | null;
}

export interface PerformedSummaryResponse {
  status: ExecutedExerciseStatus;
  notes: string | null;
  totalSets: number;
  completedSets: number;
  totalCompletedReps: number;
  maxCompletedLoadKg: number | null;
  totalVolumeKg: number | null;
}

export interface ExecutedExerciseResponse {
  id: string;
  exerciseId: string;
  position: number;
  origin: ExecutedExerciseOrigin;
  prescribed: PrescribedSnapshotResponse | null;
  performed: PerformedSummaryResponse;
  createdAt: string;
  updatedAt: string;
  sets: ExecutedSetResponse[];
}

export interface UpdateExecutedExercisePayload {
  status?: ExecutedExerciseStatus;
  notes?: string | null;
}

export interface CloseWorkoutSessionPayload {
  notes?: string | null;
}

export interface WorkoutSessionDetailResponse extends WorkoutSessionResponse {
  exercises: ExecutedExerciseResponse[];
}

export interface WeeklyFrequencyItemResponse {
  week: string;
  weekStartDate: string;
  completedSessions: number;
  distinctTrainingDays: number;
}

export interface WorkoutFrequencyResponse {
  from: string;
  to: string;
  inclusiveDays: number;
  totalCompletedSessions: number;
  distinctTrainingDays: number;
  averageSessionsPerWeek: number;
  currentStreakDays: number;
  weeklyBreakdown: WeeklyFrequencyItemResponse[];
}

export interface WorkoutSessionHistoryItemResponse {
  id: string;
  studentId: string;
  workoutPlanId: string | null;
  workoutDayId: string | null;
  status: WorkoutSessionStatus;
  startedAt: string;
  completedAt: string | null;
  cancelledAt: string | null;
  notes: string | null;
  summary: WorkoutSessionSummaryResponse;
}

export interface WorkoutSessionHistoryPageResponse {
  items: WorkoutSessionHistoryItemResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface DashboardSectionResult<T> {
  data: T | null;
  error: string | null;
}

export interface StudentDashboardData {
  profile: DashboardSectionResult<StudentSelfResponse>;
  currentPlan: DashboardSectionResult<WorkoutPlanResponse>;
  activeSession: DashboardSectionResult<WorkoutSessionResponse>;
  frequency: DashboardSectionResult<WorkoutFrequencyResponse>;
  recentSessions: DashboardSectionResult<WorkoutSessionHistoryPageResponse>;
}
