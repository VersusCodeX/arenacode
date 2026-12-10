plugins {
    java
    application
    id("org.springframework.boot") version "4.1.3"
    id("io.spring.dependency-management") version "1.1.7"
    id("com.diffplug.spotless") version "8.10.1"
    id("com.github.spotbugs") version "6.4.1"
}

group = "com.arenacode"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
}

dependencies {
    // Spring Boot Starters
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-actuator")
    implementation("org.springframework.boot:spring-boot-starter-websocket")
    // Aviso de resultado do worker para a API (pub/sub, ADR 0006)
    implementation("org.springframework.boot:spring-boot-starter-data-redis")

    // JWT
    implementation("com.nimbusds:nimbus-jose-jwt:9.37.3")

    // Database
    runtimeOnly("org.postgresql:postgresql")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.flywaydb:flyway-database-postgresql")

    // Monitoring
    implementation("io.micrometer:micrometer-registry-prometheus")

    // Hot reload em desenvolvimento (developmentOnly: fica fora do bootJar e da imagem de producao)
    developmentOnly("org.springframework.boot:spring-boot-devtools")

    // OpenAPI / Swagger
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-ui:3.0.3")

    // Lombok
    compileOnly("org.projectlombok:lombok")
    annotationProcessor("org.projectlombok:lombok")

    // Qualidade (@SuppressFBWarnings, na mesma versão do SpotBugs usado pelo plugin)
    compileOnly("com.github.spotbugs:spotbugs-annotations:${spotbugs.toolVersion.get()}")

    // Testing
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.security:spring-security-test")
    testImplementation("org.testcontainers:postgresql:1.19.8")
    testImplementation("org.testcontainers:junit-jupiter:1.19.8")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

application {
    mainClass.set("com.arenacode.arenacode.ArenacodeApplication")
}

tasks.named<Test>("test") {
    useJUnitPlatform {
        excludeTags("sandbox")
    }
}

// Sandbox de execucao (#39): imagem pre-aprovada e testes que precisam de Docker.
// A tag precisa ser a mesma de app.sandbox.languages.JAVA_21.image (application.yaml).
val sandboxJava21Image = "arenacode-sandbox-java21:1"

val buildSandboxImage = tasks.register<Exec>("buildSandboxImage") {
    group = "sandbox"
    description = "Monta a imagem do sandbox Java 21 ($sandboxJava21Image)."
    inputs.dir("sandbox/java21")
    commandLine("docker", "build", "--quiet", "--tag", sandboxJava21Image, "sandbox/java21")
}

tasks.register<Test>("sandboxTest") {
    group = "verification"
    description = "Testes do sandbox com Docker real (codigo malicioso, limites e veredictos)."
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    useJUnitPlatform {
        includeTags("sandbox")
    }
    systemProperty("arenacode.sandbox.java21.image", sandboxJava21Image)
    dependsOn(buildSandboxImage)
}

// Debug remoto opcional do bootRun (usado pelo docker-compose.dev.yml): BOOT_RUN_DEBUG_PORT=5005
providers.environmentVariable("BOOT_RUN_DEBUG_PORT").orNull?.let { debugPort ->
    tasks.named<JavaExec>("bootRun") {
        jvmArgs("-agentlib:jdwp=transport=dt_socket,server=y,suspend=n,address=*:$debugPort")
    }
}

spotless {
    java {
        googleJavaFormat()
        target("src/main/java/**/*.java", "src/test/java/**/*.java")
    }
}

spotbugs {
    reportLevel = com.github.spotbugs.snom.Confidence.MEDIUM
}

tasks.spotbugsTest {
    enabled = false
}

tasks.spotbugsMain {
    reports {
        create("html") {
            required.set(true)
            outputLocation.set(layout.buildDirectory.file("reports/spotbugs/main/spotbugs.html"))
        }
    }
}