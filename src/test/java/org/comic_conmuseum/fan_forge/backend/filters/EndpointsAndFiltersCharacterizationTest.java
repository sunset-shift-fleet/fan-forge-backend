package org.comic_conmuseum.fan_forge.backend.filters;

import com.amazonaws.services.s3.model.AmazonS3Exception;
import org.comic_conmuseum.fan_forge.backend.endpoints.GlobalExceptionHandler;
import org.comic_conmuseum.fan_forge.backend.endpoints.HealthcheckEndpoints;
import org.comic_conmuseum.fan_forge.backend.endpoints.responses.ErrorResponse;
import org.junit.After;
import org.junit.Test;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import javax.servlet.FilterChain;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.lang.reflect.InvocationTargetException;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Characterizes healthcheck endpoints, the global exception handler and the servlet filters. */
public class EndpointsAndFiltersCharacterizationTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final HttpServletRequest req = mock(HttpServletRequest.class);

    @After
    public void clearMdc() {
        MDC.clear();
    }

    // ---- healthcheck ----

    @Test
    public void healthchecks() {
        HealthcheckEndpoints h = new HealthcheckEndpoints();
        assertEquals("DB OK", h.dbHealthcheck().getBody());
        assertEquals(HttpStatus.OK, h.dbHealthcheck().getStatusCode());
        assertEquals("S3 OK", h.s3Healthcheck().getBody());
        ResponseEntity<Map<String, Boolean>> all = h.allHealthcheck();
        assertEquals(HttpStatus.OK, all.getStatusCode());
        assertEquals(2, all.getBody().size());
        assertEquals(Boolean.TRUE, all.getBody().get("db"));
        assertEquals(Boolean.TRUE, all.getBody().get("s3"));
    }

    // ---- exception handler ----

    @Test
    public void missingParameter() {
        ResponseEntity<ErrorResponse> r = handler.missingParameter(req,
                new MissingServletRequestParameterException("p", "String"));
        assertEquals(HttpStatus.BAD_REQUEST, r.getStatusCode());
        assertEquals("Expected String parameter p", r.getBody().getError());
        assertEquals("Pass request parameter p; see documentation for more information", r.getBody().getFix());
    }

    @Test
    public void noResultAndIntegrity() {
        ResponseEntity<ErrorResponse> r = handler.noResult(req, new EmptyResultDataAccessException(1));
        assertEquals(HttpStatus.NOT_FOUND, r.getStatusCode());
        assertNull(r.getBody());
        assertEquals(HttpStatus.NOT_FOUND, handler.noResult(req, new DataIntegrityViolationException("x")).getStatusCode());
        ResponseEntity<ErrorResponse> d = handler.integrityViolation(req, new DuplicateKeyException("dup"));
        assertEquals(HttpStatus.BAD_REQUEST, d.getStatusCode());
        assertNull(d.getBody());
    }

    @Test
    public void unsupportedOperation() {
        when(req.getMethod()).thenReturn("GET");
        when(req.getRequestURI()).thenReturn("/x");
        ResponseEntity<ErrorResponse> r = handler.nyi(req, new UnsupportedOperationException());
        assertEquals(HttpStatus.NOT_IMPLEMENTED, r.getStatusCode());
        assertEquals("The endpoint hasn't yet been coded", r.getBody().getError());
        assertEquals("Let us know something broke! Be sure to save the code.", r.getBody().getFix());
    }

    @Test
    public void methodNotSupported() {
        when(req.getRequestURI()).thenReturn("/x");
        ResponseEntity<ErrorResponse> r = handler.methodNotSupported(req,
                new HttpRequestMethodNotSupportedException("PUT"));
        assertEquals(HttpStatus.METHOD_NOT_ALLOWED, r.getStatusCode());
        assertEquals("The method used is not supported for this endpoint", r.getBody().getError());
        assertEquals("Use one of the supported methods.", r.getBody().getFix());
    }

    @Test
    public void oversizedUpload() {
        when(req.getRequestURI()).thenReturn("/x");
        when(req.getContentLengthLong()).thenReturn(10L);
        ResponseEntity<ErrorResponse> r = handler.oversizedUpload(req, new MaxUploadSizeExceededException(5));
        assertEquals(HttpStatus.PAYLOAD_TOO_LARGE, r.getStatusCode());
        assertEquals("Upload was too large", r.getBody().getError());
    }

    @Test
    public void s3ExceptionUsesItsStatus() {
        AmazonS3Exception e = new AmazonS3Exception("boom");
        e.setStatusCode(403);
        ResponseEntity<ErrorResponse> r = handler.s3Exception(req, e);
        assertEquals(HttpStatus.FORBIDDEN, r.getStatusCode());
        assertNull(r.getBody());
    }

    @Test
    public void invocationTargetIsUnwrapped() {
        IllegalStateException cause = new IllegalStateException("inner");
        try {
            handler.unwrapReflectionError(req, new InvocationTargetException(cause));
            fail("expected rethrow");
        } catch (Throwable t) {
            assertSame(cause, t);
        }
    }

    @Test
    public void unreadableBody() {
        ResponseEntity<ErrorResponse> r = handler.badHttpRequest(req, new HttpMessageNotReadableException("m"));
        assertEquals(HttpStatus.BAD_REQUEST, r.getStatusCode());
        assertEquals("Body expected but none provided", r.getBody().getError());
        assertEquals("Provide a body that follows the documented requirements.", r.getBody().getFix());
    }

    @ResponseStatus(code = HttpStatus.CONFLICT, reason = "conflicting")
    private static class WithReason extends RuntimeException { }

    @ResponseStatus(HttpStatus.GONE)
    private static class WithoutReason extends RuntimeException {
        WithoutReason(String m) { super(m); }
    }

    @Test
    public void defaultHandlerAnnotatedAndUnknown() {
        ResponseEntity<ErrorResponse> a = handler.defaultErrorHandler(req, new WithReason());
        assertEquals(HttpStatus.CONFLICT, a.getStatusCode());
        assertEquals("conflicting", a.getBody().getError());
        assertNull(a.getBody().getFix());

        ResponseEntity<ErrorResponse> b = handler.defaultErrorHandler(req, new WithoutReason("msg"));
        assertEquals(HttpStatus.GONE, b.getStatusCode());
        assertEquals("msg", b.getBody().getError());

        ResponseEntity<ErrorResponse> c = handler.defaultErrorHandler(req, new RuntimeException("x"));
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, c.getStatusCode());
        assertEquals("An unknown exception occurred", c.getBody().getError());
        assertEquals("Let us know something broke! Be sure to save the code.", c.getBody().getFix());
    }

    @Test
    public void errorResponseCodeComesFromMdc() {
        MDC.put("request", "abc");
        assertEquals("abc", new ErrorResponse("e", "f").getCode());
    }

    // ---- filters ----

    @Test
    public void requestIdFilterSetsMdcAndContinues() throws Exception {
        HttpServletRequest r = mock(HttpServletRequest.class);
        HttpServletResponse s = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        new RequestIDFilter().doFilter(r, s, chain);
        assertNotNull(MDC.get("request"));
        assertEquals(36, MDC.get("request").length());
        verify(chain).doFilter(r, s);
    }

    @Test
    public void requestIdFilterIgnoresNonHttp() throws Exception {
        ServletRequest r = mock(ServletRequest.class);
        ServletResponse s = mock(ServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        new RequestIDFilter().doFilter(r, s, chain);
        assertNull(MDC.get("request"));
        verify(chain).doFilter(r, s);
        new RequestIDFilter().init(null);
        new RequestIDFilter().destroy();
    }

    @Test
    public void corsFilterNormalRequest() throws Exception {
        HttpServletRequest r = mock(HttpServletRequest.class);
        HttpServletResponse s = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        when(r.getMethod()).thenReturn("GET");
        when(r.getHeader("Origin")).thenReturn("http://o");
        when(r.getHeader("Access-Control-Request-Method")).thenReturn("POST");
        when(r.getHeader("Access-Control-Request-Headers")).thenReturn("X-A");
        new CORSAllowAllFilter().doFilter(r, s, chain);
        verify(s).addHeader("Access-Control-Allow-Origin", "http://o");
        verify(s).addHeader("Access-Control-Allow-Methods", "POST");
        verify(s).addHeader("Access-Control-Allow-Headers", "X-A");
        verify(s).addHeader("Access-Control-Max-Age", "86400");
        verify(s).addHeader("Access-Control-Allow-Credentials", "true");
        verify(chain).doFilter(r, s);
    }

    @Test
    public void corsFilterPreflightStopsChain() throws Exception {
        HttpServletRequest r = mock(HttpServletRequest.class);
        HttpServletResponse s = mock(HttpServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        when(r.getMethod()).thenReturn("OPTIONS");
        new CORSAllowAllFilter().doFilter(r, s, chain);
        verify(s).setStatus(200);
        verify(chain, never()).doFilter(r, s);
    }

    @Test
    public void corsFilterNonHttpPassesThrough() throws Exception {
        ServletRequest r = mock(ServletRequest.class);
        ServletResponse s = mock(ServletResponse.class);
        FilterChain chain = mock(FilterChain.class);
        new CORSAllowAllFilter().doFilter(r, s, chain);
        verify(chain).doFilter(r, s);
        new CORSAllowAllFilter().init(null);
        new CORSAllowAllFilter().destroy();
    }

    private BearerTokenAuthFilter bearer(boolean requireHttps) {
        BearerTokenAuthFilter f = new BearerTokenAuthFilter(mock(RequestMatcher.class));
        f.requireHttps = requireHttps;
        return f;
    }

    @Test
    public void bearerFilterAlwaysRequiresAuthentication() {
        assertTrue(bearer(false).requiresAuthentication(mock(HttpServletRequest.class),
                mock(HttpServletResponse.class)));
    }

    @Test
    public void bearerFilterTokens() {
        HttpServletRequest r = mock(HttpServletRequest.class);
        when(r.getMethod()).thenReturn("GET");
        when(r.getRequestURI()).thenReturn("/x");

        when(r.getHeader("Authorization")).thenReturn(null);
        Authentication none = bearer(false).attemptAuthentication(r, null);
        assertNull(none.getPrincipal());
        assertNull(none.getCredentials());

        when(r.getHeader("Authorization")).thenReturn("Basic abc");
        assertNull(bearer(false).attemptAuthentication(r, null).getPrincipal());

        when(r.getHeader("Authorization")).thenReturn("Bearer  tok123 ");
        Authentication ok = bearer(false).attemptAuthentication(r, null);
        assertTrue(ok instanceof UsernamePasswordAuthenticationToken);
        assertEquals("tok123", ok.getPrincipal());
        assertEquals("tok123", ok.getCredentials());
        assertFalse(ok.isAuthenticated());
    }

    @Test
    public void bearerFilterRequireHttps() {
        HttpServletRequest r = mock(HttpServletRequest.class);
        when(r.getMethod()).thenReturn("GET");
        when(r.getRequestURI()).thenReturn("/x");
        when(r.getHeader("Authorization")).thenReturn("Bearer tok");

        // Protocol strings from the servlet API look like "HTTP/1.1", which never
        // equals "https", so with requireHttps every request is anonymous.
        when(r.getProtocol()).thenReturn("HTTP/1.1");
        assertNull(bearer(true).attemptAuthentication(r, null).getPrincipal());
        when(r.getProtocol()).thenReturn("https");
        assertEquals("tok", bearer(true).attemptAuthentication(r, null).getPrincipal());
    }
}
