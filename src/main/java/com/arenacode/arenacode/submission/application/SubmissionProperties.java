package com.arenacode.arenacode.submission.application;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/**
 * Limites de envio de submissões ({@code app.submission.*}, RF04.6).
 *
 * @param maxSourceSize tamanho máximo do código-fonte, em bytes UTF-8
 * @param minInterval intervalo mínimo entre submissões do mesmo jogador na mesma partida
 */
@ConfigurationProperties(prefix = "app.submission")
public record SubmissionProperties(
    @DefaultValue("64KB") DataSize maxSourceSize, @DefaultValue("5s") Duration minInterval) {}
