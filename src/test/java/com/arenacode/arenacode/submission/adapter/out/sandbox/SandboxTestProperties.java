package com.arenacode.arenacode.submission.adapter.out.sandbox;

import java.util.HashMap;
import java.util.Map;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;

/** Liga {@link SandboxProperties} como o Spring faria, a partir de propriedades avulsas. */
final class SandboxTestProperties {

  static final String JAVA21_IMAGE =
      System.getProperty("arenacode.sandbox.java21.image", "arenacode-sandbox-java21:1");

  private SandboxTestProperties() {}

  static SandboxProperties java21(Map<String, String> overrides) {
    Map<String, String> values = new HashMap<>();
    values.put("app.sandbox.languages.JAVA_21.image", JAVA21_IMAGE);
    values.put("app.sandbox.languages.JAVA_21.source-file", "Main.java");
    values.putAll(overrides);
    return new Binder(new MapConfigurationPropertySource(values))
        .bind("app.sandbox", SandboxProperties.class)
        .get();
  }
}
