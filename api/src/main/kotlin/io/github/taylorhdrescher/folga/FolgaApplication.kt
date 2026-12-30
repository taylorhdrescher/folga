package io.github.taylorhdrescher.folga

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.context.properties.ConfigurationPropertiesScan
import org.springframework.boot.runApplication
import org.springframework.scheduling.annotation.EnableScheduling

/**
 * Ponto de partida da API da Folga.
 *
 * A organização é um "monólito modular": um único programa, dividido em
 * pacotes que conversam pouco entre si.
 *
 * - `regras`    : o coração. Regras da lei (jornada, folgas, descanso...),
 *                 o validador e o gerador de escala. Kotlin puro, sem Spring:
 *                 dá para testar sem banco e sem servidor.
 * - `empresa`   : empresa, usuários, login e papéis.
 * - `operacao`  : funções, modelos de turno, cobertura mínima e feriados.
 * - `equipe`    : funcionários e ausências (férias, licenças).
 * - `escala`    : escalas salvas, versões, publicação e custos.
 * - `trocas`    : pedidos de troca de folga entre colegas.
 * - `portal`    : o link do funcionário (sem login).
 * - `painel`    : números para o dono.
 * - `demo`      : a padaria fictícia de demonstração.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
class FolgaApplication

fun main(args: Array<String>) {
	runApplication<FolgaApplication>(*args)
}
