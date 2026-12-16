package com.arenacode.arenacode.problem.adapter.in.web;

import com.arenacode.arenacode.problem.application.AdminProblemView;
import com.arenacode.arenacode.problem.application.ProblemAdminService;
import com.arenacode.arenacode.problem.domain.ProblemStatus;
import edu.umd.cs.findbugs.annotations.SuppressFBWarnings;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * Administração de problemas (RF02, issue #25). Só {@code ADMIN} e {@code MODERATOR}: a regra fica
 * na configuração de segurança, para todo {@code /api/v1/admin/**}.
 *
 * <p>As respostas trazem os casos de teste privados; nada daqui pode chegar a jogadores.
 */
@RestController
@RequestMapping("/api/v1/admin/problems")
public class AdminProblemController {

  private final ProblemAdminService service;

  @SuppressFBWarnings(
      value = "EI_EXPOSE_REP2",
      justification =
          "Serviço Spring singleton e sem estado; o SpotBugs o supõe mutável só pelos nomes"
              + " addTestCase/removeTestCase.")
  public AdminProblemController(ProblemAdminService service) {
    this.service = service;
  }

  @PostMapping
  public ResponseEntity<AdminProblemView> create(
      @AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateProblemRequest request) {
    AdminProblemView created = service.create(request.toDraft(), UUID.fromString(jwt.getSubject()));
    return ResponseEntity.created(URI.create("/api/v1/admin/problems/" + created.id()))
        .body(created);
  }

  @GetMapping
  public AdminProblemView.Page list(
      @RequestParam(required = false) ProblemStatus status,
      @RequestParam(defaultValue = "0") @Min(0) int page,
      @RequestParam(defaultValue = "" + ProblemAdminService.DEFAULT_PAGE_SIZE)
          @Min(1)
          @Max(ProblemAdminService.MAX_PAGE_SIZE)
          int size) {
    return service.list(status, page, size);
  }

  @GetMapping("/{problemId}")
  public AdminProblemView get(@PathVariable UUID problemId) {
    return service.get(problemId);
  }

  @PutMapping("/{problemId}")
  public AdminProblemView update(
      @PathVariable UUID problemId, @Valid @RequestBody UpdateProblemRequest request) {
    return service.update(problemId, request.toChanges());
  }

  @PostMapping("/{problemId}/test-cases")
  public ResponseEntity<AdminProblemView> addTestCase(
      @PathVariable UUID problemId, @Valid @RequestBody TestCaseRequest request) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(service.addTestCase(problemId, request.toContent()));
  }

  @PutMapping("/{problemId}/test-cases/{testCaseId}")
  public AdminProblemView updateTestCase(
      @PathVariable UUID problemId,
      @PathVariable UUID testCaseId,
      @Valid @RequestBody TestCaseRequest request) {
    return service.updateTestCase(problemId, testCaseId, request.toContent());
  }

  @DeleteMapping("/{problemId}/test-cases/{testCaseId}")
  public AdminProblemView removeTestCase(
      @PathVariable UUID problemId, @PathVariable UUID testCaseId) {
    return service.removeTestCase(problemId, testCaseId);
  }

  @PostMapping("/{problemId}/publish")
  public AdminProblemView publish(@PathVariable UUID problemId) {
    return service.publish(problemId);
  }

  @PostMapping("/{problemId}/archive")
  public AdminProblemView archive(@PathVariable UUID problemId) {
    return service.archive(problemId);
  }
}
