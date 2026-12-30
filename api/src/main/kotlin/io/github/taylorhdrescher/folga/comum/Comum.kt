package io.github.taylorhdrescher.folga.comum

import org.springframework.boot.context.properties.ConfigurationProperties
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import java.security.MessageDigest
import java.security.SecureRandom
import java.sql.ResultSet
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Base64

/** Erro de regra de negócio: vira 422 com a mensagem em português. */
class RegraNegocioException(mensagem: String) : RuntimeException(mensagem)

/**
 * Não encontrado OU de outra empresa: as duas situações respondem 404,
 * igualzinho, para não revelar que o registro existe em outra empresa.
 */
class NaoEncontradoException(mensagem: String = "Não encontrado.") : RuntimeException(mensagem)

/**
 * As regras de domínio usam `require(...)`, que lança IllegalArgumentException
 * com mensagem pronta para a pessoa. Aqui ela vira erro de negócio (422).
 * Só envolvemos chamadas ao NOSSO domínio, para não expor mensagens internas
 * de bibliotecas.
 */
inline fun <T> regra(bloco: () -> T): T = try {
	bloco()
} catch (e: IllegalArgumentException) {
	throw RegraNegocioException(e.message ?: "Dados inválidos.")
}

@ConfigurationProperties("folga")
data class FolgaProperties(
	val fuso: String = "America/Sao_Paulo",
	val demoHoras: Long = 48,
	val limites: Limites = Limites(),
	/** Esforço do gerador de escala (mais iterações = escala melhor, mais lenta). */
	val gerador: Esforco = Esforco(),
) {
	data class Esforco(val iteracoes: Int = 30_000, val tempoMaximoMs: Long = 5_000)

	data class Limites(
		val loginPorMinuto: Int = 6,
		val cadastroPorMinuto: Int = 3,
		val demoPorMinuto: Int = 4,
		val portalPorMinuto: Int = 40,
		val geracaoPorMinuto: Int = 12,
	)
}

@Configuration
class RelogioConfig {
	/** Um relógio injetável: nos testes, trocamos por um que dá para adiantar. */
	@Bean
	fun relogio(props: FolgaProperties): Clock = Clock.system(ZoneId.of(props.fuso))
}

/** Conversões de hora para a API: sempre texto "HH:mm". */
object Horas {
	private val FORMATO = DateTimeFormatter.ofPattern("HH:mm")

	fun texto(hora: LocalTime): String = hora.format(FORMATO)

	fun ler(texto: String, campo: String): LocalTime = try {
		LocalTime.parse(texto.trim(), FORMATO)
	} catch (_: DateTimeParseException) {
		throw RegraNegocioException("$campo: use o formato HH:mm (ex.: 08:30).")
	}
}

/** Ajudas para ler colunas do banco. */
object Colunas {
	fun data(rs: ResultSet, coluna: String): LocalDate = rs.getObject(coluna, LocalDate::class.java)

	fun hora(rs: ResultSet, coluna: String): LocalTime = rs.getObject(coluna, LocalTime::class.java)

	fun horaOuNulo(rs: ResultSet, coluna: String): LocalTime? = rs.getObject(coluna, LocalTime::class.java)

	fun instante(rs: ResultSet, coluna: String): Instant = rs.getObject(coluna, OffsetDateTime::class.java).toInstant()

	fun instanteOuNulo(rs: ResultSet, coluna: String): Instant? = rs.getObject(coluna, OffsetDateTime::class.java)?.toInstant()

	/** Para gravar: o driver do PostgreSQL entende OffsetDateTime. */
	fun gravar(instante: Instant?): OffsetDateTime? = instante?.atOffset(ZoneOffset.UTC)
}

/**
 * Tokens dos links do funcionário. O link leva 32 bytes aleatórios; o
 * banco guarda só o SHA-256. Se o banco vazar, os links não vazam junto.
 */
object Tokens {
	private val aleatorio = SecureRandom()

	fun novo(): String {
		val bytes = ByteArray(32)
		aleatorio.nextBytes(bytes)
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
	}

	fun hash(token: String): String =
		MessageDigest.getInstance("SHA-256").digest(token.toByteArray()).joinToString("") { "%02x".format(it) }

	/** Formato esperado (43 caracteres de Base64 de URL): recusa lixo antes de ir ao banco. */
	fun formatoValido(token: String): Boolean = token.length == 43 && token.all { it.isLetterOrDigit() || it == '-' || it == '_' }
}
