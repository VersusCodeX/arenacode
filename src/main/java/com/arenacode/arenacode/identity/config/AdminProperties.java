package com.arenacode.arenacode.identity.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Contas que recebem o papel {@code ADMIN} na inicialização (issue #25). Sem isso, não há como ter
 * o primeiro administrador num ambiente novo.
 *
 * @param emails e-mails de contas já cadastradas (variável {@code APP_ADMIN_EMAILS}, separados por
 *     vírgula); vazio desativa
 */
@ConfigurationProperties(prefix = "app.admin")
public record AdminProperties(List<String> emails) {

  public AdminProperties {
    emails =
        emails == null
            ? List.of()
            : List.copyOf(
                emails.stream().filter(email -> email != null && !email.isBlank()).toList());
  }
}
