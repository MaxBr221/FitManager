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

export interface BodyMeasurementsResponse {
  neckCm: number | null;
  chestCm: number | null;
  waistCm: number | null;
  abdomenCm: number | null;
  hipCm: number | null;
  rightArmCm: number | null;
  leftArmCm: number | null;
  rightThighCm: number | null;
  leftThighCm: number | null;
  rightCalfCm: number | null;
  leftCalfCm: number | null;
}

export interface StudentAssessmentResponse {
  id: string;
  assessedOn: string;
  weightKg: number | null;
  heightCm: number | null;
  bodyFatPercent: number | null;
  measurements: BodyMeasurementsResponse;
  createdAt: string;
  updatedAt: string;
}

export interface StudentAssessmentPageResponse {
  items: StudentAssessmentResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface MetricDeltaResponse {
  from: number | null;
  to: number | null;
  delta: number | null;
  percentChange: number | null;
}

export interface BodyMeasurementsDeltaResponse {
  neckCm: MetricDeltaResponse | null;
  chestCm: MetricDeltaResponse | null;
  waistCm: MetricDeltaResponse | null;
  abdomenCm: MetricDeltaResponse | null;
  hipCm: MetricDeltaResponse | null;
  rightArmCm: MetricDeltaResponse | null;
  leftArmCm: MetricDeltaResponse | null;
  rightThighCm: MetricDeltaResponse | null;
  leftThighCm: MetricDeltaResponse | null;
  rightCalfCm: MetricDeltaResponse | null;
  leftCalfCm: MetricDeltaResponse | null;
}

export interface AssessmentComparisonResponse {
  baseAssessmentId: string | null;
  baseAssessedOn: string | null;
  targetAssessmentId: string | null;
  targetAssessedOn: string | null;
  totalAssessments: number;
  weightKg: MetricDeltaResponse | null;
  heightCm: MetricDeltaResponse | null;
  bodyFatPercent: MetricDeltaResponse | null;
  measurements: BodyMeasurementsDeltaResponse;
  series: StudentAssessmentResponse[];
}

export type NotificationType =
  | 'WORKOUT_PLAN_RELEASED'
  | 'WORKOUT_PLAN_UPDATED'
  | 'REMINDER'
  | 'EXERCISE_REQUEST_REVIEWED';

export type ExerciseRequestType = 'ADD_EXERCISE' | 'REPLACE_EXERCISE';

export type ExerciseRequestStatus = 'PENDING' | 'APPROVED' | 'REJECTED';

export interface ExerciseRequestResponse {
  id: string;
  studentId: string;
  currentExerciseId: string | null;
  requestType: ExerciseRequestType;
  requestedExerciseName: string;
  reason: string;
  status: ExerciseRequestStatus;
  reviewNote: string | null;
  reviewedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface CreateExerciseRequestPayload {
  requestType: ExerciseRequestType;
  currentExerciseId?: string | null;
  requestedExerciseName: string;
  reason: string;
}

export type DayOfWeek =
  | 'MONDAY'
  | 'TUESDAY'
  | 'WEDNESDAY'
  | 'THURSDAY'
  | 'FRIDAY'
  | 'SATURDAY'
  | 'SUNDAY';

export interface ReminderResponse {
  id: string;
  title: string;
  message: string;
  daysOfWeek: DayOfWeek[];
  timeOfDay: string;
  timezone: string;
  enabled: boolean;
  sendEmail: boolean;
  nextTriggerAt: string | null;
  lastTriggeredAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface SaveReminderPayload {
  title: string;
  message: string;
  daysOfWeek: DayOfWeek[];
  timeOfDay: string;
  timezone: string;
  sendEmail: boolean;
}

export interface NotificationResponse {
  id: string;
  type: NotificationType;
  referenceType: string | null;
  referenceId: string | null;
  title: string;
  message: string;
  readAt: string | null;
  createdAt: string;
}

export interface NotificationPageResponse {
  items: NotificationResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface UnreadNotificationsCountResponse {
  unreadCount: number;
}

export interface StudentHistorySummaryResponse {
  studentId: string;
  windowDays: number;
  windowStart: string;
  windowEnd: string;
  completedSessions: number;
  cancelledSessions: number;
  inProgressSessions: number;
  completedSets: number;
  totalVolumeKg: number;
  assessmentsCount: number;
  pendingExerciseRequests: number;
  latestAssessmentSummary: string | null;
  includesPrivateAssessmentObservations: boolean;
  latestPrivateAssessmentNote: string | null;
  summaryText: string;
  disclaimer: string;
  provider: string;
  generatedAt: string;
}
