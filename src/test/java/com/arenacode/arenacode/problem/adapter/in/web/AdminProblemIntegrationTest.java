package com.arenacode.arenacode.problem.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.persistence.EntityManager;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/**
 * Administração de problemas (RF02, issue #25): só {@code ADMIN} e {@code MODERATOR}, ciclo
 * rascunho → casos de teste → publicação → arquivamento, e os erros de cada regra. Tudo numa
 * transação revertida no fim.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@ActiveProfiles("test")
class AdminProblemIntegrationTest {

  private static final String PROBLEMS = "/api/v1/admin/problems";
  private static final String PASSWORD = "correct-horse-battery";

  @Autowired private MockMvc mockMvc;
  @Autowired private JdbcTemplate jdbcTemplate;
  @Autowired private EntityManager entityManager;

  private final ObjectMapper objectMapper = new ObjectMapper();
  private String moderator;

  @BeforeEach
  void setUp() throws Exception {
    moderator = account("MODERATOR");
  }

  @Test
  void onlyAdminsAndModeratorsShouldManageProblems() throws Exception {
    mockMvc.perform(get(PROBLEMS)).andExpect(status().isUnauthorized());
    perform(get(PROBLEMS), guest()).andExpect(status().isForbidden());
    perform(get(PROBLEMS), account(null)).andExpect(status().isForbidden());
    perform(post(PROBLEMS).contentType(MediaType.APPLICATION_JSON).content(draft()), account(null))
        .andExpect(status().isForbidden());

    perform(get(PROBLEMS), moderator).andExpect(status().isOk());
    perform(get(PROBLEMS), account("ADMIN")).andExpect(status().isOk());
  }

  @Test
  void moderatorShouldRunTheWholeLifecycle() throws Exception {
    ResultActions created = send(post(PROBLEMS), draft()).andExpect(status().isCreated());
    JsonNode problem = json(created);
    String id = problem.get("id").asText();
    created.andExpect(header().string(HttpHeaders.LOCATION, PROBLEMS + "/" + id));
    assertThat(problem.get("status").asText()).isEqualTo("DRAFT");
    assertThat(problem.get("timeLimitMs").asInt()).isEqualTo(2000);
    assertThat(problem.get("memoryLimitKb").asInt()).isEqualTo(262_144);
    assertThat(problem.get("tags")).extracting(JsonNode::asText).containsExactly("Arrays", "math");
    assertThat(problem.get("createdBy").isTextual()).isTrue();

    send(post(PROBLEMS + "/" + id + "/publish"), null).andExpect(status().isUnprocessableContent());

    send(post(PROBLEMS + "/" + id + "/test-cases"), testCase("1 2", "3", "PUBLIC", null))
        .andExpect(status().isCreated());
    problem =
        json(
            send(post(PROBLEMS + "/" + id + "/test-cases"), testCase("5 7", "12", "PRIVATE", null))
                .andExpect(status().isCreated()));
    assertThat(problem.get("testCases"))
        .extracting(testCase -> testCase.get("ordinal").asInt())
        .containsExactly(1, 2);
    String privateCase = problem.at("/testCases/1/id").asText();

    problem = json(send(post(PROBLEMS + "/" + id + "/publish"), null).andExpect(status().isOk()));
    assertThat(problem.get("status").asText()).isEqualTo("PUBLISHED");
    assertThat(problem.get("publishedAt").isTextual()).isTrue();
    send(post(PROBLEMS + "/" + id + "/publish"), null).andExpect(status().isConflict());

    send(
            put(PROBLEMS + "/" + id + "/test-cases/" + privateCase),
            testCase("5 7", "12", "PRIVATE", false))
        .andExpect(status().isUnprocessableContent());
    send(post(PROBLEMS + "/" + id + "/test-cases"), testCase("0 0", "0", "PRIVATE", 3))
        .andExpect(status().isCreated());
    problem =
        json(
            send(
                    put(PROBLEMS + "/" + id + "/test-cases/" + privateCase),
                    testCase("5 7", "12", "PRIVATE", false))
                .andExpect(status().isOk()));
    assertThat(problem.at("/testCases/1/enabled").asBoolean()).isFalse();
    assertThat(problem.at("/testCases/2/weight").asInt()).isEqualTo(3);

    problem =
        json(
            send(delete(PROBLEMS + "/" + id + "/test-cases/" + privateCase), null)
                .andExpect(status().isOk()));
    assertThat(problem.get("testCases"))
        .extracting(testCase -> testCase.get("input").asText())
        .containsExactly("1 2", "0 0");
    assertThat(problem.get("testCases"))
        .extracting(testCase -> testCase.get("ordinal").asInt())
        .containsExactly(1, 2);

    long version = problem.get("version").asLong();
    send(put(PROBLEMS + "/" + id), changes(version + 1, List.of("math")))
        .andExpect(status().isConflict());
    problem =
        json(
            send(put(PROBLEMS + "/" + id), changes(version, List.of("Math", "graphs")))
                .andExpect(status().isOk()));
    assertThat(problem.get("title").asText()).isEqualTo("Soma de dois");
    assertThat(problem.get("timeLimitMs").asInt()).isEqualTo(1000);
    assertThat(problem.get("tags")).extracting(JsonNode::asText).containsExactly("graphs", "math");
    assertThat(problem.get("version").asLong()).isGreaterThan(version);

    problem = json(send(post(PROBLEMS + "/" + id + "/archive"), null).andExpect(status().isOk()));
    assertThat(problem.get("status").asText()).isEqualTo("ARCHIVED");
    send(post(PROBLEMS + "/" + id + "/test-cases"), testCase("1 1", "2", "PUBLIC", null))
        .andExpect(status().isConflict());
    send(post(PROBLEMS + "/" + id + "/archive"), null).andExpect(status().isConflict());
    assertThat(
            json(perform(get(PROBLEMS + "/" + id), moderator).andExpect(status().isOk()))
                .get("status")
                .asText())
        .isEqualTo("ARCHIVED");
  }

  @Test
  void listShouldFilterByStatusAndPage() throws Exception {
    String draftId =
        json(send(post(PROBLEMS), draft()).andExpect(status().isCreated())).get("id").asText();

    JsonNode page =
        json(
            perform(get(PROBLEMS).param("status", "DRAFT").param("size", "100"), moderator)
                .andExpect(status().isOk()));
    assertThat(page.get("items")).extracting(item -> item.get("id").asText()).contains(draftId);
    assertThat(page.get("items"))
        .allSatisfy(item -> assertThat(item.get("status").asText()).isEqualTo("DRAFT"));
    assertThat(page.get("items").get(0).has("statement")).isFalse();
    assertThat(page.get("size").asInt()).isEqualTo(100);
    assertThat(page.get("totalItems").asLong()).isPositive();

    perform(get(PROBLEMS).param("size", "101"), moderator).andExpect(status().isBadRequest());
    perform(get(PROBLEMS).param("page", "-1"), moderator).andExpect(status().isBadRequest());
  }

  @Test
  void invalidRequestsShouldBeRejected() throws Exception {
    ObjectNode badSlug = (ObjectNode) objectMapper.readTree(draft());
    badSlug.put("slug", "Not A Slug");
    send(post(PROBLEMS), badSlug.toString()).andExpect(status().isBadRequest());

    ObjectNode noTitle = (ObjectNode) objectMapper.readTree(draft());
    noTitle.remove("title");
    send(post(PROBLEMS), noTitle.toString()).andExpect(status().isBadRequest());

    ObjectNode nullTag = (ObjectNode) objectMapper.readTree(draft());
    nullTag.putArray("tags").addNull();
    send(post(PROBLEMS), nullTag.toString()).andExpect(status().isBadRequest());

    ObjectNode tooFast = (ObjectNode) objectMapper.readTree(draft());
    tooFast.put("timeLimitMs", 10);
    send(post(PROBLEMS), tooFast.toString()).andExpect(status().isUnprocessableContent());

    String id =
        json(send(post(PROBLEMS), draft()).andExpect(status().isCreated())).get("id").asText();
    ObjectNode sameSlug = (ObjectNode) objectMapper.readTree(draft());
    sameSlug.put("slug", json(perform(get(PROBLEMS + "/" + id), moderator)).get("slug").asText());
    send(post(PROBLEMS), sameSlug.toString()).andExpect(status().isConflict());

    send(post(PROBLEMS + "/" + id + "/test-cases"), "{\"input\":\"1\"}")
        .andExpect(status().isBadRequest());
    send(
            put(PROBLEMS + "/" + id + "/test-cases/" + UUID.randomUUID()),
            testCase("1", "1", "PUBLIC", null))
        .andExpect(status().isNotFound());
    perform(get(PROBLEMS + "/" + UUID.randomUUID()), moderator).andExpect(status().isNotFound());
  }

  private String draft() throws Exception {
    return objectMapper.writeValueAsString(
        objectMapper
            .createObjectNode()
            .put("slug", "soma-" + UUID.randomUUID())
            .put("title", "Soma")
            .put("statement", "Some dois inteiros.")
            .put("inputSpecification", "Dois inteiros a e b.")
            .put("outputSpecification", "A soma a + b.")
            .put("constraintsDescription", "-10^9 <= a, b <= 10^9")
            .put("difficulty", "EASY")
            .set("tags", objectMapper.valueToTree(List.of("math", "Arrays", "MATH"))));
  }

  private String changes(long version, List<String> tags) throws Exception {
    return objectMapper.writeValueAsString(
        objectMapper
            .createObjectNode()
            .put("title", "Soma de dois")
            .put("statement", "Some dois inteiros a e b.")
            .put("difficulty", "EASY")
            .put("timeLimitMs", 1000)
            .put("memoryLimitKb", 131_072)
            .put("version", version)
            .set("tags", objectMapper.valueToTree(tags)));
  }

  private String testCase(String input, String output, String visibility, Object extra)
      throws Exception {
    ObjectNode body =
        objectMapper
            .createObjectNode()
            .put("input", input)
            .put("expectedOutput", output)
            .put("visibility", visibility);
    if (extra instanceof Boolean enabled) {
      body.put("enabled", enabled);
    } else if (extra instanceof Integer weight) {
      body.put("weight", weight);
    }
    return objectMapper.writeValueAsString(body);
  }

  private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
    if (body != null) {
      request.contentType(MediaType.APPLICATION_JSON).content(body);
    }
    return perform(request, moderator);
  }

  private ResultActions perform(MockHttpServletRequestBuilder request, String token)
      throws Exception {
    return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
  }

  private JsonNode json(ResultActions actions) throws Exception {
    return objectMapper.readTree(actions.andReturn().getResponse().getContentAsString());
  }

  /** Conta cadastrada; com {@code role}, recebe também esse papel. Devolve o access token. */
  private String account(String role) throws Exception {
    String email = "admin-it-" + UUID.randomUUID() + "@example.com";
    mockMvc
        .perform(
            post("/api/v1/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    objectMapper.writeValueAsString(
                        objectMapper
                            .createObjectNode()
                            .put("email", email)
                            .put("password", PASSWORD)
                            .put("displayName", "Admin IT"))))
        .andExpect(status().isCreated());
    if (role != null) {
      entityManager.flush();
      jdbcTemplate.update(
          "INSERT INTO user_roles (user_id, role_id) SELECT u.id, r.id FROM users u, roles r"
              + " WHERE lower(u.email) = lower(?) AND r.code = ?",
          email,
          role);
      entityManager.clear();
    }
    return json(mockMvc
            .perform(
                post("/api/v1/auth/login")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            objectMapper
                                .createObjectNode()
                                .put("email", email)
                                .put("password", PASSWORD))))
            .andExpect(status().isOk()))
        .get("accessToken")
        .asText();
  }

  private String guest() throws Exception {
    return json(mockMvc
            .perform(
                post("/api/v1/auth/guest")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"displayName\":\"Guest\"}"))
            .andExpect(status().isCreated()))
        .get("accessToken")
        .asText();
  }
}
