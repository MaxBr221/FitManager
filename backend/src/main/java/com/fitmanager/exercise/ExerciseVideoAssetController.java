package com.fitmanager.exercise;

import com.fitmanager.common.tenancy.AcademyScope;
import com.fitmanager.security.AuthenticatedUser;
import com.fitmanager.security.RequireAcademyMember;
import com.fitmanager.security.RequireAcademyProfessional;
import com.fitmanager.security.RequirePlatformAdmin;
import com.fitmanager.security.SecurityAuthorizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Gestão enriquecida de vídeos externos gratuitos (YouTube/Vimeo HTTPS) para exercícios padrão
 * (Admin) e personalizados da academia (Profissional), com leitura por membros da academia (EXE-08).
 */
@RestController
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@SecurityRequirement(name = "bearerAuth")
@Tag(
        name = "Vídeos Externos de Exercícios",
        description =
                "Vinculação, metadados, seleção de vídeo principal e remoção lógica de links"
                        + " YouTube/Vimeo HTTPS (EXE-08).")
public class ExerciseVideoAssetController {

    private final ExerciseVideoAssetService videoAssetService;

    public ExerciseVideoAssetController(ExerciseVideoAssetService videoAssetService) {
        this.videoAssetService = videoAssetService;
    }

    /* ── Biblioteca padrão global (Administrador da Plataforma) ────────────── */

    @GetMapping("/api/v1/admin/exercises/{exerciseId}/video-assets")
    @RequirePlatformAdmin
    @Operation(summary = "Listar vídeos externos ativos de um exercício padrão")
    public List<ExerciseVideoAssetResponse> listForStandard(@PathVariable UUID exerciseId) {
        return videoAssetService.listForStandard(exerciseId);
    }

    @PostMapping("/api/v1/admin/exercises/{exerciseId}/video-assets")
    @RequirePlatformAdmin
    @Operation(summary = "Vincular novo vídeo externo (YouTube/Vimeo) a um exercício padrão")
    public ResponseEntity<ExerciseVideoAssetResponse> createForStandard(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @PathVariable UUID exerciseId,
            @Valid @RequestBody CreateExerciseVideoAssetRequest request) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        ExerciseVideoAssetResponse created =
                videoAssetService.createForStandard(principal.getUserId(), exerciseId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().build().toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PatchMapping("/api/v1/admin/exercises/{exerciseId}/video-assets/{assetId}")
    @RequirePlatformAdmin
    @Operation(summary = "Atualizar título ou duração de um vídeo de exercício padrão")
    public ExerciseVideoAssetResponse updateForStandard(
            @PathVariable UUID exerciseId,
            @PathVariable UUID assetId,
            @Valid @RequestBody UpdateExerciseVideoAssetRequest request) {
        return videoAssetService.updateForStandard(exerciseId, assetId, request);
    }

    @PatchMapping("/api/v1/admin/exercises/{exerciseId}/video-assets/{assetId}/primary")
    @RequirePlatformAdmin
    @Operation(summary = "Definir um vídeo como principal e sincronizar exercises.video_url")
    public ExerciseVideoAssetResponse setPrimaryForStandard(
            @PathVariable UUID exerciseId, @PathVariable UUID assetId) {
        return videoAssetService.setPrimaryForStandard(exerciseId, assetId);
    }

    @DeleteMapping("/api/v1/admin/exercises/{exerciseId}/video-assets/{assetId}")
    @RequirePlatformAdmin
    @Operation(summary = "Remover logicamente um vídeo externo de um exercício padrão")
    public ResponseEntity<Void> deactivateForStandard(
            @PathVariable UUID exerciseId, @PathVariable UUID assetId) {
        videoAssetService.deactivateForStandard(exerciseId, assetId);
        return ResponseEntity.noContent().build();
    }

    /* ── Exercícios no escopo da academia ──────────────────────────────────── */

    @GetMapping("/api/v1/exercises/{exerciseId}/video-assets")
    @RequireAcademyMember
    @Operation(summary = "Listar vídeos externos ativos de um exercício visível na academia")
    public List<ExerciseVideoAssetResponse> listForAcademy(
            @Parameter(hidden = true) AcademyScope scope, @PathVariable UUID exerciseId) {
        return videoAssetService.listForAcademy(scope, exerciseId);
    }

    @PostMapping("/api/v1/exercises/{exerciseId}/video-assets")
    @RequireAcademyProfessional
    @Operation(summary = "Vincular vídeo externo a um exercício personalizado da academia")
    public ResponseEntity<ExerciseVideoAssetResponse> createForAcademy(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser authenticatedUser,
            @Parameter(hidden = true) AcademyScope scope,
            @PathVariable UUID exerciseId,
            @Valid @RequestBody CreateExerciseVideoAssetRequest request) {
        AuthenticatedUser principal =
                SecurityAuthorizationService.requireAuthenticatedPrincipal(authenticatedUser);
        ExerciseVideoAssetResponse created =
                videoAssetService.createForAcademy(
                        scope, principal.getUserId(), exerciseId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().build().toUri();
        return ResponseEntity.created(location).body(created);
    }

    @PatchMapping("/api/v1/exercises/{exerciseId}/video-assets/{assetId}")
    @RequireAcademyProfessional
    @Operation(summary = "Atualizar título ou duração de um vídeo de exercício personalizado")
    public ExerciseVideoAssetResponse updateForAcademy(
            @Parameter(hidden = true) AcademyScope scope,
            @PathVariable UUID exerciseId,
            @PathVariable UUID assetId,
            @Valid @RequestBody UpdateExerciseVideoAssetRequest request) {
        return videoAssetService.updateForAcademy(scope, exerciseId, assetId, request);
    }

    @PatchMapping("/api/v1/exercises/{exerciseId}/video-assets/{assetId}/primary")
    @RequireAcademyProfessional
    @Operation(summary = "Definir vídeo principal de um exercício personalizado da academia")
    public ExerciseVideoAssetResponse setPrimaryForAcademy(
            @Parameter(hidden = true) AcademyScope scope,
            @PathVariable UUID exerciseId,
            @PathVariable UUID assetId) {
        return videoAssetService.setPrimaryForAcademy(scope, exerciseId, assetId);
    }

    @DeleteMapping("/api/v1/exercises/{exerciseId}/video-assets/{assetId}")
    @RequireAcademyProfessional
    @Operation(summary = "Remover logicamente um vídeo de exercício personalizado da academia")
    public ResponseEntity<Void> deactivateForAcademy(
            @Parameter(hidden = true) AcademyScope scope,
            @PathVariable UUID exerciseId,
            @PathVariable UUID assetId) {
        videoAssetService.deactivateForAcademy(scope, exerciseId, assetId);
        return ResponseEntity.noContent().build();
    }
}
