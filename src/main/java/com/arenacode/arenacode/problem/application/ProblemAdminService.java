package com.arenacode.arenacode.problem.application;

import com.arenacode.arenacode.platform.exception.BusinessRuleViolationException;
import com.arenacode.arenacode.platform.exception.ConflictException;
import com.arenacode.arenacode.platform.exception.ResourceNotFoundException;
import com.arenacode.arenacode.problem.adapter.out.persistence.ProblemRepository;
import com.arenacode.arenacode.problem.adapter.out.persistence.TagRepository;
import com.arenacode.arenacode.problem.domain.Difficulty;
import com.arenacode.arenacode.problem.domain.Problem;
import com.arenacode.arenacode.problem.domain.ProblemStatus;
import com.arenacode.arenacode.problem.domain.Tag;
import com.arenacode.arenacode.problem.domain.TestCase;
import com.arenacode.arenacode.problem.domain.TestCaseVisibility;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gestão de problemas e casos de teste por {@code ADMIN} e {@code MODERATOR} (RF02, issue #25). A
 * autorização por papel fica na configuração de segurança; aqui ficam as regras do catálogo.
 *
 * <ul>
 *   <li>Problema nasce {@code DRAFT}; publicar exige um caso público e um privado habilitados.
 *   <li>{@code DRAFT} e {@code PUBLISHED} são editáveis; {@code ARCHIVED} não muda mais. Um
 *       problema publicado mantém sempre ao menos um caso privado habilitado.
 *   <li>Não há exclusão: partidas e submissões referenciam o problema; o caminho é arquivar.
 * </ul>
 *
 * <p>Erros: regra do domínio violada vira {@code 422}; slug repetido, problema arquivado, transição
 * inválida ou versão desatualizada viram {@code 409}.
 */
@Service
public class ProblemAdminService {

  public static final int DEFAULT_PAGE_SIZE = 20;
  public static final int MAX_PAGE_SIZE = 100;
  public static final int DEFAULT_TEST_CASE_WEIGHT = 1;

  private static final String PROBLEM = "Problem";
  private static final String TEST_CASE = "TestCase";

  private final ProblemRepository problemRepository;
  private final TagRepository tagRepository;

  public ProblemAdminService(ProblemRepository problemRepository, TagRepository tagRepository) {
    this.problemRepository = problemRepository;
    this.tagRepository = tagRepository;
  }

  /** Cria o problema em {@code DRAFT}; limites ausentes ficam com os valores padrão. */
  @Transactional
  public AdminProblemView create(ProblemDraft draft, UUID createdBy) {
    if (problemRepository.existsBySlug(draft.slug())) {
      throw new ConflictException("Slug is already in use: " + draft.slug());
    }
    Problem problem =
        rule(
            () ->
                new Problem(
                    draft.slug(), draft.title(), draft.statement(), draft.difficulty(), createdBy));
    rule(
        () -> {
          problem.updateSpecifications(
              draft.inputSpecification(),
              draft.outputSpecification(),
              draft.constraintsDescription());
          if (draft.timeLimitMs() != null || draft.memoryLimitKb() != null) {
            problem.changeLimits(
                draft.timeLimitMs() == null ? problem.getTimeLimitMs() : draft.timeLimitMs(),
                draft.memoryLimitKb() == null ? problem.getMemoryLimitKb() : draft.memoryLimitKb());
          }
          return null;
        });
    replaceTags(problem, draft.tags());
    problemRepository.save(problem);
    flush();
    return AdminProblemView.of(problem);
  }

  @Transactional(readOnly = true)
  public AdminProblemView.Page list(ProblemStatus status, int page, int size) {
    if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
      throw new BusinessRuleViolationException(
          "page must be >= 0 and size between 1 and " + MAX_PAGE_SIZE);
    }
    Pageable pageable =
        PageRequest.of(page, size, Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.asc("id")));
    org.springframework.data.domain.Page<Problem> found =
        status == null
            ? problemRepository.findAll(pageable)
            : problemRepository.findByStatus(status, pageable);
    return new AdminProblemView.Page(
        found.getContent().stream().map(AdminProblemView.Summary::of).toList(),
        page,
        size,
        found.getTotalElements(),
        found.getTotalPages());
  }

  @Transactional(readOnly = true)
  public AdminProblemView get(UUID problemId) {
    return AdminProblemView.of(load(problemId));
  }

  /**
   * Substitui detalhes, especificações, limites e tags. {@code changes.version()} deve ser a versão
   * lida pelo cliente; se o problema mudou depois disso, {@code 409}.
   */
  @Transactional
  public AdminProblemView update(UUID problemId, ProblemChanges changes) {
    Problem problem = loadEditable(problemId);
    if (problem.getVersion() != changes.version()) {
      throw new ConflictException(
          "Problem was changed by someone else (version "
              + problem.getVersion()
              + "); reload it and try again");
    }
    rule(
        () -> {
          problem.updateDetails(changes.title(), changes.statement(), changes.difficulty());
          problem.updateSpecifications(
              changes.inputSpecification(),
              changes.outputSpecification(),
              changes.constraintsDescription());
          problem.changeLimits(changes.timeLimitMs(), changes.memoryLimitKb());
          return null;
        });
    replaceTags(problem, changes.tags());
    flush();
    return AdminProblemView.of(problem);
  }

  /** Acrescenta um caso de teste habilitado, no fim da ordem. */
  @Transactional
  public AdminProblemView addTestCase(UUID problemId, TestCaseContent content) {
    Problem problem = loadEditable(problemId);
    rule(
        () ->
            problem.addTestCase(
                content.input(),
                content.expectedOutput(),
                content.visibility(),
                weightOf(content)));
    flush();
    return AdminProblemView.of(problem);
  }

  /** Altera conteúdo, visibilidade, peso e, quando informado, se o caso está habilitado. */
  @Transactional
  public AdminProblemView updateTestCase(UUID problemId, UUID testCaseId, TestCaseContent content) {
    Problem problem = loadEditable(problemId);
    TestCase testCase = findTestCase(problem, testCaseId);
    rule(
        () -> {
          testCase.update(
              content.input(), content.expectedOutput(), content.visibility(), weightOf(content));
          if (Boolean.TRUE.equals(content.enabled())) {
            testCase.enable();
          } else if (Boolean.FALSE.equals(content.enabled())) {
            testCase.disable();
          }
          return null;
        });
    flush();
    return AdminProblemView.of(problem);
  }

  /** Remove o caso e renumera os seguintes; resultados antigos perdem só a referência a ele. */
  @Transactional
  public AdminProblemView removeTestCase(UUID problemId, UUID testCaseId) {
    Problem problem = loadEditable(problemId);
    TestCase testCase = findTestCase(problem, testCaseId);
    rule(
        () -> {
          problem.removeTestCase(testCase);
          return null;
        });
    flush();
    return AdminProblemView.of(problem);
  }

  /** {@code DRAFT} → {@code PUBLISHED}: o problema passa a poder ser sorteado em partidas. */
  @Transactional
  public AdminProblemView publish(UUID problemId) {
    Problem problem = loadEditable(problemId);
    if (problem.getStatus() != ProblemStatus.DRAFT) {
      throw new ConflictException("Only DRAFT problems can be published");
    }
    rule(
        () -> {
          problem.publish();
          return null;
        });
    flush();
    return AdminProblemView.of(problem);
  }

  /** Arquiva o problema: sai do sorteio de partidas e não pode mais ser alterado. */
  @Transactional
  public AdminProblemView archive(UUID problemId) {
    Problem problem = loadEditable(problemId);
    problem.archive();
    flush();
    return AdminProblemView.of(problem);
  }

  private Problem load(UUID problemId) {
    return problemRepository
        .findWithTestCasesById(problemId)
        .orElseThrow(() -> new ResourceNotFoundException(PROBLEM, problemId.toString()));
  }

  private Problem loadEditable(UUID problemId) {
    Problem problem = load(problemId);
    if (problem.isArchived()) {
      throw new ConflictException("Archived problems cannot be modified");
    }
    return problem;
  }

  private static TestCase findTestCase(Problem problem, UUID testCaseId) {
    return problem.getTestCases().stream()
        .filter(testCase -> testCase.getId().equals(testCaseId))
        .findFirst()
        .orElseThrow(() -> new ResourceNotFoundException(TEST_CASE, testCaseId.toString()));
  }

  /** Deixa o problema exatamente com estas tags, criando as que ainda não existem. */
  private void replaceTags(Problem problem, List<String> names) {
    Map<String, String> wanted = new LinkedHashMap<>();
    for (String name : names) {
      if (name.isBlank()) {
        throw new BusinessRuleViolationException("tag names must not be blank");
      }
      wanted.putIfAbsent(Tag.normalize(name), name);
    }
    Set<Tag> stale =
        problem.getTags().stream()
            .filter(tag -> !wanted.containsKey(tag.getNormalizedName()))
            .collect(Collectors.toSet());
    stale.forEach(problem::removeTag);
    Set<String> current =
        problem.getTags().stream().map(Tag::getNormalizedName).collect(Collectors.toSet());
    wanted.forEach(
        (normalized, name) -> {
          if (!current.contains(normalized)) {
            Tag tag =
                tagRepository
                    .findByNormalizedName(normalized)
                    .orElseGet(() -> tagRepository.save(rule(() -> new Tag(name))));
            problem.addTag(tag);
          }
        });
  }

  /** Grava agora, para conflitos aparecerem como {@code 409} e a versão devolvida ser a nova. */
  private void flush() {
    try {
      problemRepository.flush();
    } catch (OptimisticLockingFailureException e) {
      throw new ConflictException("Problem was changed concurrently; reload it and try again");
    } catch (DataIntegrityViolationException e) {
      throw new ConflictException("Conflicting change (slug or tag already exists); try again");
    }
  }

  private static int weightOf(TestCaseContent content) {
    return content.weight() == null ? DEFAULT_TEST_CASE_WEIGHT : content.weight();
  }

  /** Executa uma operação do domínio, traduzindo a regra violada para {@code 422}. */
  private static <T> T rule(Supplier<T> action) {
    try {
      return action.get();
    } catch (IllegalArgumentException | IllegalStateException e) {
      throw new BusinessRuleViolationException(e.getMessage());
    }
  }

  /**
   * Problema novo.
   *
   * @param timeLimitMs nulo: padrão do domínio
   * @param memoryLimitKb nulo: padrão do domínio
   */
  public record ProblemDraft(
      String slug,
      String title,
      String statement,
      String inputSpecification,
      String outputSpecification,
      String constraintsDescription,
      Difficulty difficulty,
      Integer timeLimitMs,
      Integer memoryLimitKb,
      List<String> tags) {

    public ProblemDraft {
      tags = tags == null ? List.of() : List.copyOf(tags);
    }
  }

  /**
   * Novo estado editável de um problema; o slug não muda.
   *
   * @param version versão lida pelo cliente
   */
  public record ProblemChanges(
      String title,
      String statement,
      String inputSpecification,
      String outputSpecification,
      String constraintsDescription,
      Difficulty difficulty,
      int timeLimitMs,
      int memoryLimitKb,
      List<String> tags,
      long version) {

    public ProblemChanges {
      tags = tags == null ? List.of() : List.copyOf(tags);
    }
  }

  /**
   * Conteúdo de um caso de teste.
   *
   * @param weight nulo: {@value #DEFAULT_TEST_CASE_WEIGHT}
   * @param enabled nulo: mantém como está (na criação, o caso nasce habilitado)
   */
  public record TestCaseContent(
      String input,
      String expectedOutput,
      TestCaseVisibility visibility,
      Integer weight,
      Boolean enabled) {}
}
