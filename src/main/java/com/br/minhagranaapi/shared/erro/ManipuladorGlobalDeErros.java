package com.br.minhagranaapi.shared.erro;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.List;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import tools.jackson.databind.exc.MismatchedInputException;

/**
 * Converte toda exceção em Problem Details (RFC 9457) com os tipos do contrato.
 * Erros de validação trazem a lista {@code erros[campo, mensagem]}.
 */
@RestControllerAdvice
public class ManipuladorGlobalDeErros extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ManipuladorGlobalDeErros.class);
    private static final String TIPO_ERRADO = "tem tipo ou valor inválido";

    record CampoErro(String campo, String mensagem) {
    }

    @ExceptionHandler(LoginBloqueadoException.class)
    ResponseEntity<ProblemDetail> tratarLoginBloqueado(LoginBloqueadoException ex, HttpServletRequest request) {
        return ResponseEntity.status(ex.tipo().status())
                .header(HttpHeaders.RETRY_AFTER, Long.toString(ex.segundosRestantes()))
                .body(tratarErroDeNegocio(ex, request));
    }

    @ExceptionHandler(CamposInvalidosException.class)
    ProblemDetail tratarCamposInvalidos(CamposInvalidosException ex, HttpServletRequest request) {
        var problema = tratarErroDeNegocio(ex, request);
        problema.setProperty("erros", ex.erros().stream()
                .map(erro -> new CampoErro(erro.campo(), erro.mensagem())).toList());
        return problema;
    }

    @ExceptionHandler(MinhaGranaException.class)
    ProblemDetail tratarErroDeNegocio(MinhaGranaException ex, HttpServletRequest request) {
        return comInstancia(problema(ex.tipo(), ex.getMessage()), request.getRequestURI());
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail tratarErroInesperado(Exception ex, HttpServletRequest request) {
        log.error("Erro inesperado", ex);
        var problema = problema(TipoDeErro.ERRO_INTERNO, "Ocorreu um erro inesperado. Tente novamente mais tarde.");
        return comInstancia(problema, request.getRequestURI());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var problema = problema(TipoDeErro.DADOS_INVALIDOS, "Um ou mais campos estão inválidos.");
        List<CampoErro> erros = ex.getBindingResult().getFieldErrors().stream()
                .map(erro -> new CampoErro(erro.getField(),
                        erro.isBindingFailure() ? TIPO_ERRADO : erro.getDefaultMessage()))
                .toList();
        problema.setProperty("erros", erros);
        return handleExceptionInternal(ex, problema, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var campo = campoComTipoErrado(ex);
        if (campo.isEmpty()) {
            var problema = problema(TipoDeErro.DADOS_INVALIDOS, "O corpo da requisição não é um JSON válido.");
            return handleExceptionInternal(ex, problema, headers, status, request);
        }
        var problema = problema(TipoDeErro.DADOS_INVALIDOS, "Um ou mais campos estão inválidos.");
        problema.setProperty("erros", List.of(new CampoErro(campo, TIPO_ERRADO)));
        return handleExceptionInternal(ex, problema, headers, status, request);
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(NoResourceFoundException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        var problema = problema(TipoDeErro.NAO_ENCONTRADO, "Recurso não encontrado.");
        return handleExceptionInternal(ex, problema, headers, status, request);
    }

    /** Preenche {@code instance} com o caminho da requisição em todo erro tratado pelo Spring MVC. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, @Nullable Object body,
            HttpHeaders headers, HttpStatusCode statusCode, WebRequest request) {
        if (body instanceof ProblemDetail problema && request instanceof ServletWebRequest servlet) {
            comInstancia(problema, servlet.getRequest().getRequestURI());
        }
        return super.handleExceptionInternal(ex, body, headers, statusCode, request);
    }

    /** JSON bem formado com valor de tipo errado (texto em número, enum desconhecido): devolve o caminho do campo. */
    private static String campoComTipoErrado(HttpMessageNotReadableException ex) {
        for (Throwable causa = ex.getCause(); causa != null; causa = causa.getCause()) {
            if (causa instanceof MismatchedInputException incompativel) {
                return incompativel.getPath().stream()
                        .map(ref -> ref.getPropertyName() != null ? ref.getPropertyName() : "[" + ref.getIndex() + "]")
                        .collect(Collectors.joining("."));
            }
        }
        return "";
    }

    private static ProblemDetail comInstancia(ProblemDetail problema, String caminho) {
        if (problema.getInstance() == null) {
            problema.setInstance(URI.create(caminho));
        }
        return problema;
    }

    private static ProblemDetail problema(TipoDeErro tipo, String detalhe) {
        var problema = ProblemDetail.forStatusAndDetail(tipo.status(), detalhe);
        problema.setType(tipo.tipo());
        problema.setTitle(tipo.titulo());
        return problema;
    }
}
