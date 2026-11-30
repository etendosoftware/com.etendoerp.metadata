package com.etendoerp.metadata.http;

import org.junit.Before;
import org.junit.Test;
import org.openbravo.base.weld.test.WeldBaseTest;

import jakarta.servlet.FilterChain;
import jakarta.servlet.FilterConfig;
import jakarta.servlet.ServletContext;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Method;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the MetadataFilter class.
 */
public class MetadataFilterTest extends WeldBaseTest {

  private MetadataFilter filter;
  private HttpServletRequest request;
  private HttpServletResponse response;
  private FilterChain chain;

  private static final String FORWARD_PATH = "forwardPath";
  private static final String ACCEPT_HEADER = "Accept";
  private static final String APPLICATION_JSON = "application/json";
  private static final String TEXT_HTML = "text/html";
  private static final String TEXT_PLAIN = "text/plain";

  private static final String META_API_TEST_URI = "/etendo/meta/api/test";
  private static final String META_API_PREFIX = "/etendo/meta/api/";

  @Override
  @Before
  public void setUp() throws Exception {
    super.setUp();
    filter = new MetadataFilter();
    request = mock(HttpServletRequest.class);
    response = mock(HttpServletResponse.class);
    chain = mock(FilterChain.class);
  }

  @Test
  public void testInitWithDefaultForwardPath() {
    FilterConfig config = mock(FilterConfig.class);
    ServletContext servletContext = mock(ServletContext.class);

    when(config.getServletContext()).thenReturn(servletContext);
    when(config.getInitParameter(FORWARD_PATH)).thenReturn(null);

    filter.init(config);

    verify(config).getInitParameter(FORWARD_PATH);
  }

  @Test
  public void testInitWithCustomForwardPath() {
    FilterConfig config = mock(FilterConfig.class);
    ServletContext servletContext = mock(ServletContext.class);

    when(config.getServletContext()).thenReturn(servletContext);
    when(config.getInitParameter(FORWARD_PATH)).thenReturn("/custom-forward/");

    filter.init(config);

    verify(config).getInitParameter(FORWARD_PATH);
  }

  @Test
  public void testInitWithEmptyForwardPath() {
    FilterConfig config = mock(FilterConfig.class);
    ServletContext servletContext = mock(ServletContext.class);

    when(config.getServletContext()).thenReturn(servletContext);
    when(config.getInitParameter(FORWARD_PATH)).thenReturn("   ");

    filter.init(config);

    verify(config).getInitParameter(FORWARD_PATH);
  }

  @Test(expected = ServletException.class)
  public void testNonHttpRequestThrowsException() throws Exception {
    ServletRequest req = mock(ServletRequest.class);
    ServletResponse res = mock(ServletResponse.class);

    filter.doFilter(req, res, chain);
  }

  @Test
  public void testDoFilterWithNullPathInfo() throws Exception {
    when(request.getPathInfo()).thenReturn(null);

    filter.doFilter(request, response, chain);

    verify(chain).doFilter(request, response);
  }

  @Test
  public void testHtmlRequestHandledByLegacyServlet() throws Exception {
    setupHtmlRequest("/SalesOrder/Header.html");

    try {
      filter.doFilter(request, response, chain);
    } catch (Exception e) {
      // expected
    }

    verify(chain, never()).doFilter(request, response);
  }

  @Test
  public void returnsJsonWhenIscDataFormatJsonOnException() throws Exception {
    setupJsonRequest("/etendo/meta/window/foo", "GET");
    when(request.getParameter("isc_dataFormat")).thenReturn("json");
    setupJsonResponse();

    FilterChain exceptionChain = createExceptionChain("boom");

    filter.doFilter(request, response, exceptionChain);

    verify(response).setContentType(contains(APPLICATION_JSON));
    verify(response).setStatus(anyInt());
  }

  @Test
  public void testHtmlErrorResponseOnException() throws Exception {
    StringWriter stringWriter = setupHtmlResponse();
    when(request.getRequestURI()).thenReturn("/etendo/meta/SalesOrder/Header.html");
    when(request.getMethod()).thenReturn("GET");
    when(request.getHeader(ACCEPT_HEADER)).thenReturn(TEXT_HTML);

    FilterChain exceptionChain = createExceptionChain("Test exception");

    filter.doFilter(request, response, exceptionChain);

    verify(response).setContentType("text/html; charset=UTF-8");
    verify(response).setStatus(anyInt());
    assertTrue(stringWriter.toString().contains("Etendo Meta Error"));
  }

  @Test
  public void testCommittedResponseNotModifiedOnException() throws Exception {
    setupJsonRequest(META_API_TEST_URI, "GET");
    when(response.isCommitted()).thenReturn(true);

    FilterChain exceptionChain = createExceptionChain("boom");

    filter.doFilter(request, response, exceptionChain);

    verify(response, never()).setStatus(anyInt());
    verify(response, never()).setContentType(anyString());
  }

  @Test
  public void testJsonResponseWhenAcceptNotHtml() throws Exception {
    setupJsonRequest(META_API_PREFIX + "endpoint", "POST");
    setupJsonResponse();

    FilterChain exceptionChain = createExceptionChain("Test error");

    filter.doFilter(request, response, exceptionChain);

    verify(response).setContentType(contains(APPLICATION_JSON));
  }

  @Test
  public void testDestroy() {
    filter.destroy();
  }

  @Test
  public void testHtmlExtensionCaseInsensitive() throws Exception {
    setupHtmlRequest("/SalesOrder/Header.HTML");

    try {
      filter.doFilter(request, response, chain);
    } catch (Exception e) {
      // expected
    }

    verify(chain, never()).doFilter(request, response);
  }

  @Test
  public void testErrorResponseWithQueryString() throws Exception {
    setupJsonRequest(META_API_TEST_URI, "GET");
    when(request.getQueryString()).thenReturn("param1=value1&param2=value2");
    setupJsonResponse();

    FilterChain exceptionChain = createExceptionChain("Error with query");

    filter.doFilter(request, response, exceptionChain);

    verify(response).setStatus(anyInt());
  }

  @Test
  public void testHtmlErrorEscapesSpecialCharacters() throws Exception {
    StringWriter stringWriter = setupHtmlResponse();
    when(request.getRequestURI()).thenReturn("/etendo/meta/test.html");
    when(request.getMethod()).thenReturn("GET");
    when(request.getHeader(ACCEPT_HEADER)).thenReturn(TEXT_HTML);

    FilterChain exceptionChain = createExceptionChain("<script>alert('xss')</script>");

    filter.doFilter(request, response, exceptionChain);

    String output = stringWriter.toString();
    assertFalse(output.contains("<script>"));
    assertTrue(output.contains("&lt;script&gt;"));
  }

  @Test
  public void testShouldCaptureHtml() throws Exception {
    Method method = MetadataFilter.class.getDeclaredMethod("shouldCaptureHtml", HttpServletRequest.class,
        HttpServletResponse.class);
    method.setAccessible(true);

    // Case 1: URI ends with .html
    when(request.getRequestURI()).thenReturn("/test.html");
    assertTrue((Boolean) method.invoke(filter, request, response));

    // Case 2: Accept header contains text/html
    when(request.getRequestURI()).thenReturn("/test");
    when(request.getHeader(ACCEPT_HEADER)).thenReturn("text/html,application/xhtml+xml");
    assertTrue((Boolean) method.invoke(filter, request, response));

    // Case 3: None
    when(request.getRequestURI()).thenReturn("/test");
    when(request.getHeader(ACCEPT_HEADER)).thenReturn(APPLICATION_JSON);
    assertFalse((Boolean) method.invoke(filter, request, response));

    // Case 4: Nulls
    assertFalse((Boolean) method.invoke(filter, null, response));
  }

  @Test
  public void testIsEmptySuccessfulHtml() throws Exception {
    Method method = MetadataFilter.class.getDeclaredMethod("isEmptySuccessfulHtml", byte[].class, int.class);
    method.setAccessible(true);

    assertTrue((Boolean) method.invoke(filter, new byte[0], 200));
    assertTrue((Boolean) method.invoke(filter, new byte[0], 0));
    assertFalse((Boolean) method.invoke(filter, "test".getBytes(), 200));
    assertFalse((Boolean) method.invoke(filter, new byte[0], 404));
  }

  @Test
  public void testRelayCapturedOutput() throws Exception {
    Method method = MetadataFilter.class.getDeclaredMethod("relayCapturedOutput", HttpServletResponse.class,
        byte[].class, int.class, String.class);
    method.setAccessible(true);

    ServletOutputStream mockOutput = mock(ServletOutputStream.class);
    when(response.getOutputStream()).thenReturn(mockOutput);

    byte[] body = "test content".getBytes();
    method.invoke(filter, response, body, 200, TEXT_PLAIN);

    verify(response).setContentType(TEXT_PLAIN);
    verify(response).setStatus(200);
    verify(mockOutput).write(body);
  }

  @Test
  public void testHandleEmptyHtmlResponse() throws Exception {
    Method method = MetadataFilter.class.getDeclaredMethod("handleEmptyHtmlResponse", HttpServletRequest.class,
        HttpServletResponse.class);
    method.setAccessible(true);

    StringWriter stringWriter = new StringWriter();
    when(response.getWriter()).thenReturn(new PrintWriter(stringWriter));

    method.invoke(filter, request, response);

    verify(response).setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
    verify(response).setContentType("text/html; charset=UTF-8");
    assertTrue(stringWriter.toString().contains("Empty response returned by downstream component"));
  }

  @Test
  public void testHandleCapturedResponse() throws Exception {
    Method method = MetadataFilter.class.getDeclaredMethod("handleCapturedResponse", HttpServletRequest.class,
        HttpServletResponse.class, HttpServletResponseLegacyWrapper.class);
    method.setAccessible(true);

    HttpServletResponseLegacyWrapper captureWrapper = mock(HttpServletResponseLegacyWrapper.class);

    // Case 1: Empty successful response
    when(captureWrapper.getCapturedOutput()).thenReturn(new byte[0]);
    when(captureWrapper.getStatus()).thenReturn(200);
    when(response.getWriter()).thenReturn(new PrintWriter(new StringWriter()));

    method.invoke(filter, request, response, captureWrapper);
    verify(response, atLeastOnce()).setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);

    // Case 2: Regular response
    byte[] body = "content".getBytes();
    when(captureWrapper.getCapturedOutput()).thenReturn(body);
    when(captureWrapper.getStatus()).thenReturn(200);
    when(captureWrapper.getContentType()).thenReturn(TEXT_PLAIN);
    ServletOutputStream mockOutput = mock(ServletOutputStream.class);
    when(response.getOutputStream()).thenReturn(mockOutput);

    method.invoke(filter, request, response, captureWrapper);
    verify(response).setContentType(TEXT_PLAIN);
    verify(mockOutput).write(body);
  }

  private void setupJsonRequest(String uri, String method) {
    when(request.getRequestURI()).thenReturn(uri);
    when(request.getMethod()).thenReturn(method);
    when(request.getHeader(ACCEPT_HEADER)).thenReturn(APPLICATION_JSON);
  }

  private void setupJsonResponse() throws Exception {
    when(response.isCommitted()).thenReturn(false);
    when(response.getWriter()).thenReturn(new PrintWriter(new StringWriter()));
  }

  private StringWriter setupHtmlResponse() throws Exception {
    StringWriter stringWriter = new StringWriter();
    when(response.isCommitted()).thenReturn(false);
    when(response.getWriter()).thenReturn(new PrintWriter(stringWriter));
    return stringWriter;
  }

  private void setupHtmlRequest(String path) {
    when(request.getPathInfo()).thenReturn(path);
    when(request.getRequestURI()).thenReturn("/etendo/meta" + path);
    when(request.getMethod()).thenReturn("GET");
    when(request.getSession()).thenReturn(mock(jakarta.servlet.http.HttpSession.class));
    when(request.getSession(true)).thenReturn(mock(jakarta.servlet.http.HttpSession.class));
  }

  private FilterChain createExceptionChain(String message) {
    return (ServletRequest r, ServletResponse s) -> {
      throw new RuntimeException(message);
    };
  }

  // --- SSO path tests ---

  private static final String IS_SSO_PATH = "isSSOPath";
  private static final String NORMALIZE_SSO_REQUEST = "normalizeSSORequest";
  private static final String SSO_CONFIG_PATH = "/sso/config";
  private static final String SSO_CALLBACK_PATH = "/sso/callback";

  private Method getPrivateMethod(String name,
      Class<?>... paramTypes) throws ReflectiveOperationException {
    Method method = MetadataFilter.class.getDeclaredMethod(name, paramTypes);
    method.setAccessible(true);
    return method;
  }

  @Test
  public void testIsSSOPathWithDirectPath() throws Exception {
    Method method = getPrivateMethod(IS_SSO_PATH, String.class);
    assertTrue((boolean) method.invoke(filter, SSO_CONFIG_PATH));
    assertTrue((boolean) method.invoke(filter, SSO_CALLBACK_PATH));
    assertTrue((boolean) method.invoke(filter, "/sso/link"));
  }

  @Test
  public void testIsSSOPathWithSwsPath() throws Exception {
    Method method = getPrivateMethod(IS_SSO_PATH, String.class);
    assertTrue((boolean) method.invoke(filter,
        "/com.etendoerp.metadata.meta/sso/config"));
  }

  @Test
  public void testIsSSOPathReturnsFalseForNonSSO() throws Exception {
    Method method = getPrivateMethod(IS_SSO_PATH, String.class);
    assertFalse((boolean) method.invoke(filter, "/api/test"));
    assertFalse((boolean) method.invoke(filter, "/forward/page.html"));
  }

  @Test
  public void testNormalizeSSORequestDirectPath() throws Exception {
    Method method = getPrivateMethod(NORMALIZE_SSO_REQUEST,
        HttpServletRequest.class, String.class);
    when(request.getPathInfo()).thenReturn(SSO_CONFIG_PATH);
    HttpServletRequest result = (HttpServletRequest) method.invoke(
        filter, request, SSO_CONFIG_PATH);
    assertEquals(request, result);
  }

  @Test
  public void testNormalizeSSORequestSwsPath() throws Exception {
    Method method = getPrivateMethod(NORMALIZE_SSO_REQUEST,
        HttpServletRequest.class, String.class);
    String swsPath = "/com.etendoerp.metadata.meta" + SSO_CALLBACK_PATH;
    HttpServletRequest result = (HttpServletRequest) method.invoke(
        filter, request, swsPath);
    assertNotNull(result);
    assertEquals(SSO_CALLBACK_PATH, result.getPathInfo());
  }
}
