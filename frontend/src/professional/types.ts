import type { UserStatus } from '../admin/types.ts';
import type {
  Equipment,
  ExerciseRequestResponse,
  ExerciseRequestStatus,
  MuscleGroup,
  StudentHistorySummaryResponse,
  WorkoutPlanStatus,
} from '../student/types.ts';

export type { ExerciseRequestResponse, ExerciseRequestStatus, StudentHistorySummaryResponse };

export interface DashboardSummaryResponse {
  activeStudentsCount: number;
  totalActiveMemberships: number;
  pendingActivationCount: number;
  inactiveStudentsCount: number;
  plansNeedingReviewCount: number;
  generatedAt: string;
}

export interface StudentResponse {
  studentId: string;
  membershipId: string;
  userId: string;
  academyId: string;
  name: string;
  email: string;
  phone: string | null;
  trainingGoal: string | null;
  experienceLevel: string | null;
  availability: string | null;
  observations: string | null;
  active: boolean;
  userStatus: UserStatus;
  createdAt: string;
  updatedAt: string;
  deactivatedAt: string | null;
}

export interface StudentPageResponse {
  items: StudentResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface RegisterStudentPayload {
  name: string;
  email: string;
  phone?: string | null;
}

export interface StudentRegistrationResponse {
  studentId: string;
  membershipId: string;
  userId: string;
  academyId: string;
  name: string;
  email: string;
  phone: string | null;
  active: boolean;
  userStatus: UserStatus;
  activationRequired: boolean;
  activationToken: string | null;
  expiresAt: string | null;
  createdAt: string;
  updatedAt: string;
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

export interface SaveWorkoutPlanPayload {
  title: string;
  goal?: string | null;
  notes?: string | null;
  startsOn?: string | null;
  endsOn?: string | null;
}

export interface WorkoutDayResponse {
  id: string;
  workoutPlanId: string;
  divisionCode: string;
  title: string;
  position: number;
  notes: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface SaveWorkoutDayPayload {
  divisionCode?: string | null;
  title: string;
  notes?: string | null;
}

export interface PrescribedExerciseResponse {
  id: string;
  workoutDayId: string;
  exerciseId: string;
  exercise: {
    id: string;
    name: string;
    muscleGroup: MuscleGroup | null;
    equipment: Equipment | null;
    videoUrl: string | null;
    origin: ExerciseOrigin;
    active: boolean;
  };
  position: number;
  sets: number;
  reps: string;
  suggestedLoadKg: number | null;
  restSeconds: number | null;
  notes: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface SavePrescribedExercisePayload {
  exerciseId: string;
  sets: number;
  reps: string;
  suggestedLoadKg?: number | null;
  restSeconds?: number | null;
  notes?: string | null;
}

export type ExerciseOrigin = 'GLOBAL' | 'CUSTOM';

export interface ExerciseResponse {
  id: string;
  name: string;
  muscleGroup: MuscleGroup | null;
  equipment: Equipment | null;
  description: string | null;
  videoUrl: string | null;
  origin: ExerciseOrigin;
  active: boolean;
  createdAt: string;
  updatedAt: string;
  deactivatedAt: string | null;
}

export interface ExercisePageResponse {
  items: ExerciseResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface SaveCustomExercisePayload {
  name: string;
  muscleGroup?: MuscleGroup | null;
  equipment?: Equipment | null;
  description?: string | null;
  videoUrl?: string | null;
}

export type TrendDirection =
  | 'IMPROVING'
  | 'STABLE'
  | 'DECLINING'
  | 'INSUFFICIENT_DATA';

export interface MetricTrend {
  direction: TrendDirection;
  previousValue: number;
  currentValue: number;
  deltaValue: number;
  deltaPercent: number | null;
}

export interface ExerciseLoadTrend {
  exerciseId: string;
  exerciseName: string;
  direction: TrendDirection;
  previousMaxLoadKg: number;
  currentMaxLoadKg: number;
  deltaLoadKg: number;
  deltaPercent: number | null;
}

export interface StudentTrendsResponse {
  studentId: string;
  windowDays: number;
  windowStart: string;
  windowEnd: string;
  totalCompletedSessions: number;
  minSessionsRequired: number;
  adherenceTrend: MetricTrend;
  volumeTrend: MetricTrend;
  exerciseTrends: ExerciseLoadTrend[];
  summaryText: string;
  disclaimer: string;
  generatedAt: string;
}

export type AssistantSuggestionStatus =
  | 'PENDING_REVIEW'
  | 'APPROVED'
  | 'REJECTED';

export interface AssistantSuggestionRecordResponse {
  id: string;
  studentId: string;
  referenceExerciseId: string | null;
  category: string;
  severity: 'INFO' | 'ATTENTION';
  title: string;
  rationale: string;
  windowDays: number;
  status: AssistantSuggestionStatus;
  requiresHumanApproval: boolean;
  autoApplied: boolean;
  generatedByUserId: string;
  decidedByUserId: string | null;
  decisionNote: string | null;
  decidedAt: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface ProfessionalAssessmentResponse {
  id: string;
  studentId: string;
  authorUserId: string;
  assessedOn: string;
  weightKg: number | null;
  heightCm: number | null;
  bodyFatPercent: number | null;
  observations: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface ProfessionalAssessmentPageResponse {
  items: ProfessionalAssessmentResponse[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface CreateAssessmentPayload {
  assessedOn?: string | null;
  weightKg?: number | null;
  heightCm?: number | null;
  bodyFatPercent?: number | null;
  observations?: string | null;
}
