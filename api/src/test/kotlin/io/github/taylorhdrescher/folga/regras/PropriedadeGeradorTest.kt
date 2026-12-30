package io.github.taylorhdrescher.folga.regras

import org.junit.jupiter.api.Test
import java.time.DayOfWeek
import kotlin.random.Random
import kotlin.test.fail

/**
 * Teste de PROPRIEDADE: em vez de um exemplo escolhido a dedo, gera
 * centenas de empresas aleatórias (equipe, cargas, menores, férias,
 * feriados, turnos noturnos, cobertura...) e confere uma propriedade que
 * tem de valer SEMPRE:
 *
 *   "toda escala que o gerador entrega passa no validador sem bloqueio".
 *
 * Se um dia o gerador "trapacear" para cobrir um horário, este teste pega
 * e diz qual semente reproduz o caso.
 */
class PropriedadeGeradorTest {

	private val gerador = Gerador(config = Gerador.Config(iteracoes = 2_500))

	private val poolModelos = listOf(
		turno("06:00", "14:20", "10:00", 60),
		turno("07:00", "16:00", "12:00", 60),
		turno("08:00", "14:15", "11:00", 15),
		turno("10:00", "14:00"),
		turno("11:00", "20:00", "15:00", 60),
		turno("14:00", "22:20", "18:00", 60),
		turno("16:00", "00:00", "20:00", 60),
		turno("18:00", "23:00", "20:30", 15),
		turno("22:00", "05:00", "01:00", 60),
	)

	@Test
	fun `toda escala gerada passa no validador`() {
		repeat(150) { semente -> verificar(semente.toLong()) }
	}

	private fun verificar(semente: Long) {
		val r = Random(semente)
		val funcoes = listOf(CAIXA, COZINHA)
		val semanas = r.nextInt(1, 5)
		val inicio = if (r.nextBoolean()) SEGUNDA else SEGUNDA.minusWeeks(r.nextLong(1, 8))
		val pessoas = (1L..r.nextInt(1, 11)).map { id ->
			val menor = r.nextInt(8) == 0
			val minhas = funcoes.filter { r.nextBoolean() }.ifEmpty { listOf(funcoes.random(r)) }.toSet()
			val ausencias = if (r.nextInt(4) == 0) {
				val inicioAus = inicio.plusDays(r.nextLong(0, semanas * 7L))
				listOf(Ausencia(TipoAusencia.entries.random(r), inicioAus, inicioAus.plusDays(r.nextLong(0, 10))))
			} else emptyList()
			Funcionario(
				id = id,
				nome = "P$id",
				funcoes = minhas,
				cargaSemanalMin = listOf(20, 30, 36, 40, 42, 44).random(r) * 60,
				salarioCentavos = r.nextLong(150_000, 400_000),
				menorDeIdade = menor,
				aprendiz = menor && r.nextBoolean(),
				folgasPreferidas = DayOfWeek.entries.filter { r.nextInt(7) == 0 }.toSet(),
				ausencias = ausencias,
			)
		}
		val demandas = (0 until r.nextInt(1, 10)).map {
			val ini = r.nextInt(5, 20)
			val fim = (ini + r.nextInt(1, 6)).coerceAtMost(23)
			Demanda(funcoes.random(r), DiaCobertura.entries.random(r), hora("%02d:00".format(ini)), hora("%02d:00".format(fim)), r.nextInt(1, 4))
		}
		val feriados = if (r.nextBoolean()) mapOf(inicio.plusDays(r.nextLong(0, semanas * 7L)) to "Feriado") else emptyMap()
		val politica = Politica(r.nextBoolean(), r.nextBoolean(), r.nextBoolean(), r.nextBoolean(), r.nextInt(4) == 0)
		val historico = if (r.nextBoolean()) {
			(1L..6L).map { Alocacao(pessoas.first().id, inicio.minusDays(it), pessoas.first().funcoes.first(), poolModelos[1]) }
		} else emptyList()
		val modelos = poolModelos.shuffled(r).take(r.nextInt(1, poolModelos.size + 1))

		val ctx = Contexto(Periodo(inicio, semanas), pessoas.associateBy { it.id }, demandas, feriados, politica, historico)
		val resultado = gerador.gerar(ctx, modelos)
		val conferido = Validador().validar(resultado.alocacoes, ctx)

		if (conferido.bloqueios.isNotEmpty()) {
			fail("Semente $semente gerou escala com bloqueio: ${conferido.bloqueios.take(3)}")
		}
		if (!politica.permitirHoraExtra && conferido.violacoes.any { it.regra == CodigoRegra.HORA_EXTRA }) {
			fail("Semente $semente planejou hora extra sem permissão")
		}
		if (resultado.alocacoes.any { !ctx.periodo.contem(it.data) }) {
			fail("Semente $semente escalou fora do período")
		}
	}
}
