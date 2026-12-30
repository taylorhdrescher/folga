package io.github.taylorhdrescher.folga.comum

import org.slf4j.LoggerFactory
import org.springframework.dao.DuplicateKeyException
import org.springframework.http.HttpHeaders
import org.springframework.http.HttpStatus
import org.springframework.http.HttpStatusCode
import org.springframework.http.ProblemDetail
import org.springframework.http.ResponseEntity
import org.springframework.http.converter.HttpMessageNotReadableException
import org.springframework.security.access.AccessDeniedException
import org.springframework.web.bind.MethodArgumentNotValidException
import org.springframework.web.bind.annotation.ExceptionHandler
import org.springframework.web.bind.annotation.RestControllerAdvice
import org.springframework.web.context.request.WebRequest
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler

/**
 * Converte erros em respostas padronizadas (Problem Details, RFC 9457) com
 * mensagem em português. Nunca devolve a pilha de erro do servidor.
 */
@RestControllerAdvice
class ApiExceptionHandler : ResponseEntityExceptionHandler() {

	private val log = LoggerFactory.getLogger(javaClass)

	@ExceptionHandler(NaoEncontradoException::class)
	fun naoEncontrado(ex: NaoEncontradoException) = problema(HttpStatus.NOT_FOUND, "Não encontrado", ex.message)

	@ExceptionHandler(RegraNegocioException::class)
	fun regra(ex: RegraNegocioException) = problema(HttpStatus.UNPROCESSABLE_CONTENT, "Não foi possível concluir", ex.message)

	@ExceptionHandler(AccessDeniedException::class)
	fun proibido(ex: AccessDeniedException) = problema(HttpStatus.FORBIDDEN, "Sem permissão", "Seu papel na empresa não permite fazer isso.")

	/** Corrida entre dois pedidos iguais (ex.: dois rascunhos ao mesmo tempo). */
	@ExceptionHandler(DuplicateKeyException::class)
	fun duplicado(ex: DuplicateKeyException): ProblemDetail {
		log.debug("Chave duplicada", ex)
		return problema(HttpStatus.CONFLICT, "Já existe", "Esse registro já existe. Atualize a tela.")
	}

	override fun handleHttpMessageNotReadable(
		ex: HttpMessageNotReadableException, headers: HttpHeaders, status: HttpStatusCode, request: WebRequest,
	): ResponseEntity<Any>? {
		log.debug("Corpo ilegível", ex)
		return ResponseEntity.badRequest().body(problema(HttpStatus.BAD_REQUEST, "Dados inválidos", "O corpo do pedido não está no formato esperado."))
	}

	override fun handleMethodArgumentNotValid(
		ex: MethodArgumentNotValidException, headers: HttpHeaders, status: HttpStatusCode, request: WebRequest,
	): ResponseEntity<Any>? {
		val erros = linkedMapOf<String, String>()
		for (erro in ex.bindingResult.fieldErrors) erros.putIfAbsent(erro.field, erro.defaultMessage ?: "Valor inválido.")
		val corpo = problema(HttpStatus.BAD_REQUEST, "Dados inválidos", "Confira os campos destacados.")
		corpo.setProperty("erros", erros)
		return ResponseEntity.badRequest().body(corpo)
	}

	private fun problema(status: HttpStatus, titulo: String, detalhe: String?): ProblemDetail =
		ProblemDetail.forStatusAndDetail(status, detalhe ?: titulo).apply { title = titulo }
}
