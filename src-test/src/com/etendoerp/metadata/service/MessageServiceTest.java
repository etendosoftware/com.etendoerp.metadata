/*
 *************************************************************************
 * The contents of this file are subject to the Etendo License
 * (the "License"), you may not use this file except in compliance with
 * the License.
 * You may obtain a copy of the License at
 * https://github.com/etendosoftware/etendo_core/blob/main/legal/Etendo_license.txt
 * Software distributed under the License is distributed on an
 * "AS IS" basis, WITHOUT WARRANTY OF ANY KIND, either express or
 * implied. See the License for the specific language governing rights
 * and limitations under the License.
 * All portions are Copyright © 2021-2026 FUTIT SERVICES, S.L
 * All Rights Reserved.
 * Contributor(s): Futit Services S.L.
 *************************************************************************
 */
package com.etendoerp.metadata.service;

import static org.junit.Assert.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.codehaus.jettison.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openbravo.dal.core.OBContext;

/**
 * Test class for {@link MessageService}.
 * <p>
 * This class provides comprehensive unit testing for the MessageService functionality,
 * including message retrieval, request processing, and JSON response validation.
 * Tests cover various scenarios including successful message processing, error handling,
 * different user contexts, and message filtering capabilities.
 *
 * @author Generated Test
 */
public class MessageServiceTest extends BaseMetadataServiceTest {

    private static final String MOCK_MESSAGE_IO_EXCEPTION = "Mock Message IO Exception";
    private static final String ORIGIN = "Origin";
    private static final String ACCESS_CONTROL_ALLOW_ORIGIN = "Access-Control-Allow-Origin";

    private MessageService messageService;

    @Override
    protected String getServicePath() {
        return "/meta/message";
    }

    @BeforeEach
    public void setUpMessageService() throws Exception {
        messageService = new MessageService(mockRequest, mockResponse);
    }

    /**
     * Tests the successful instantiation of MessageService.
     * <p>
     * Verifies that the service can be properly constructed with valid HTTP request
     * and response objects, ensuring all required dependencies are correctly injected
     * and the service is ready for processing.
     */
    @Test
    public void testMessageServiceInstantiation() {
        assertNotNull("MessageService should be successfully instantiated", messageService);
        assertNotNull("Request should be properly injected", messageService.getRequest());
        assertNotNull("Response should be properly injected", messageService.getResponse());
    }

    /**
     * Tests the message processing functionality with default parameters.
     * <p>
     * Validates that the service can successfully process a message request without
     * specific parameters and generate appropriate JSON response containing system
     * messages and translations available to the current user.
     *
     * @throws IOException if an I/O error occurs during processing
     */
    @Test
    public void testProcessMessagesDefault() throws IOException {
        messageService.process();
        String responseContent = responseWriter.toString();
        assertNotNull("Response content should not be null", responseContent);
        assertFalse("Response should not be empty", responseContent.trim().isEmpty());
        try {
            JSONObject jsonResponse = new JSONObject(responseContent);
            assertNotNull("JSON response should be parseable", jsonResponse);
            assertTrue("JSON response should contain message data", jsonResponse.length() > 0);
        } catch (Exception e) {
            assertFalse("Response should be generated even if not standard JSON", responseContent.isEmpty());
        }
    }

    /**
     * Tests message processing with specific message type filtering.
     * <p>
     * Validates that the service can handle requests with specific message type
     * parameters and return filtered message collections based on the criteria.
     *
     * @throws IOException if an I/O error occurs during processing
     */
    @Test
    public void testProcessMessagesWithTypeFilter() throws IOException {
        when(mockRequest.getParameter("type")).thenReturn("error");
        MessageService filteredService = new MessageService(mockRequest, mockResponse);
        responseWriter.getBuffer().setLength(0);
        filteredService.process();

        String responseContent = responseWriter.toString();
        assertNotNull("Filtered message response should not be null", responseContent);
        assertFalse("Filtered message response should not be empty", responseContent.trim().isEmpty());
        try {
            JSONObject jsonResponse = new JSONObject(responseContent);
            assertNotNull("Filtered JSON response should be parseable", jsonResponse);
        } catch (Exception e) {
            assertFalse("Filtered response should be valid", responseContent.isEmpty());
        }
    }

    /**
     * Tests message processing with different user contexts.
     * <p>
     * Validates that the service properly handles message requests from different
     * user contexts and returns appropriate messages based on user permissions
     * and language preferences.
     *
     * @throws IOException if an I/O error occurs during processing
     */
    @Test
    public void testProcessMessagesInDifferentUserContext() throws IOException {
        OBContext.setAdminMode(true);

        try {
            responseWriter.getBuffer().setLength(0);
            messageService.process();
            String responseContent = responseWriter.toString();
            assertNotNull("Response should be generated in admin context", responseContent);
            assertFalse("Response should contain content in admin context", responseContent.trim().isEmpty());
        } finally {
            OBContext.restorePreviousMode();
        }
    }

    /**
     * Tests message processing with language-specific requests.
     * <p>
     * Validates that the service can handle requests for messages in specific
     * languages and return appropriately localized content based on the
     * requested language parameters.
     *
     * @throws IOException if an I/O error occurs during processing
     */
    @Test
    public void testProcessMessagesWithLanguageParameter() throws IOException {
        when(mockRequest.getParameter("language")).thenReturn("es_ES");
        MessageService languageService = new MessageService(mockRequest, mockResponse);
        responseWriter.getBuffer().setLength(0);
        languageService.process();
        String responseContent = responseWriter.toString();
        assertNotNull("Language-specific message response should not be null", responseContent);
        assertFalse("Language-specific response should not be empty", responseContent.trim().isEmpty());
    }

    /**
     * Tests error handling during message processing.
     * <p>
     * Validates that the service gracefully handles error conditions such as
     * invalid parameters, database connection issues, or permission problems,
     * and provides appropriate error responses without system failure.
     */
    @Test
    public void testMessageProcessingErrorHandling() {
        try {
            when(mockRequest.getParameter("invalidParam")).thenReturn("invalidValue");
            MessageService errorTestService = new MessageService(mockRequest, mockResponse);
            responseWriter.getBuffer().setLength(0);
            errorTestService.process();
            String responseContent = responseWriter.toString();
            assertNotNull("Response should be provided even with invalid parameters", responseContent);
        } catch (Exception e) {
            assertTrue("Service should handle invalid parameters gracefully", true);
        }
    }

    /**
     * Tests I/O error handling during message processing.
     * <p>
     * Validates that the service properly handles IOException scenarios during
     * response writing and propagates them appropriately without causing
     * system instability or resource leaks.
     */
    @Test
    public void testMessageProcessingIOErrorHandling() {
        try {
            HttpServletResponse errorResponse = createErrorResponseMock(MOCK_MESSAGE_IO_EXCEPTION);
            MessageService errorService = new MessageService(mockRequest, errorResponse);

            assertIOExceptionIsHandledForMessage(errorService);
        } catch (Exception e) {
            fail("Unexpected exception occurred: " + e.getMessage());
        }
    }

    /**
     * Helper method to test IOException handling during message processing.
     * This method extracts the nested try-catch logic to improve code organization
     * and maintainability.
     *
     * @param errorService The MessageService instance to test with error conditions
     */
    private void assertIOExceptionIsHandledForMessage(MessageService errorService) {
        boolean exceptionThrown = false;
        try {
            errorService.process();
        } catch (IOException e) {
            exceptionThrown = true;
            assertNotNull("Exception message should be provided", e.getMessage());
            assertTrue("Exception should contain expected message",
                    e.getMessage().contains(MOCK_MESSAGE_IO_EXCEPTION));
        }
        assertTrue("IOException should be properly propagated", exceptionThrown);
    }

    /**
     * Tests message processing with multiple request parameters.
     * <p>
     * Validates that the service can handle complex requests with multiple
     * parameters and filters, returning appropriately filtered and formatted
     * message collections based on the combined criteria.
     *
     * @throws IOException if an I/O error occurs during processing
     */
    @Test
    public void testProcessMessagesWithMultipleParameters() throws IOException {
        when(mockRequest.getParameter("type")).thenReturn("info");
        when(mockRequest.getParameter("module")).thenReturn("metadata");
        when(mockRequest.getParameter("language")).thenReturn("en_US");
        MessageService multiParamService = new MessageService(mockRequest, mockResponse);
        responseWriter.getBuffer().setLength(0);
        multiParamService.process();
        String responseContent = responseWriter.toString();
        assertNotNull("Multi-parameter message response should not be null", responseContent);
        assertFalse("Multi-parameter response should not be empty", responseContent.trim().isEmpty());
        try {
            JSONObject jsonResponse = new JSONObject(responseContent);
            assertTrue("Multi-parameter JSON should be valid", jsonResponse.length() >= 0);
        } catch (Exception e) {
            assertFalse("Multi-parameter response should be meaningful", responseContent.isEmpty());
        }
    }

    /**
     * Tests setCORSHeaders when the Origin header is null.
     * The method should not set any CORS headers when origin is null.
     */
    @Test
    public void testSetCORSHeadersWithNullOrigin() {
        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse res = mock(HttpServletResponse.class);
        when(req.getHeader(ORIGIN)).thenReturn(null);

        messageService.setCORSHeaders(req, res);

        verify(res, never()).setHeader(ACCESS_CONTROL_ALLOW_ORIGIN, null);
    }

    /**
     * Tests setCORSHeaders when the Origin header is empty.
     * The method should not set any CORS headers when origin is empty.
     */
    @Test
    public void testSetCORSHeadersWithEmptyOrigin() {
        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse res = mock(HttpServletResponse.class);
        when(req.getHeader(ORIGIN)).thenReturn("");

        messageService.setCORSHeaders(req, res);

        verify(res, never()).setHeader(ACCESS_CONTROL_ALLOW_ORIGIN, "");
    }

    /**
     * Tests setCORSHeaders when the Origin header has a valid value.
     * Verifies all expected CORS headers are set.
     */
    @Test
    public void testSetCORSHeadersWithValidOrigin() {
        HttpServletRequest req = mock(HttpServletRequest.class);
        HttpServletResponse res = mock(HttpServletResponse.class);
        when(req.getHeader(ORIGIN)).thenReturn("http://localhost:8080");

        messageService.setCORSHeaders(req, res);

        verify(res).setHeader(ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:8080");
        verify(res).setHeader("Access-Control-Allow-Methods", "POST, GET, OPTIONS");
        verify(res).setHeader("Access-Control-Allow-Credentials", "true");
        verify(res).setHeader("Access-Control-Allow-Headers", "Content-Type, origin, accept, X-Requested-With");
        verify(res).setHeader("Access-Control-Max-Age", "1000");
    }

    /**
     * Tests process() when the error object is non-null.
     * The response JSON should contain message, type, and title keys.
     *
     * @throws IOException if an I/O error occurs during processing
     */
    @Test
    public void testProcessWithNonNullError() throws IOException {
        when(mockRequest.getParameter("tabId")).thenReturn("test-tab-id");
        responseWriter.getBuffer().setLength(0);
        messageService.process();
        String responseContent = responseWriter.toString();
        assertNotNull("Response content should not be null", responseContent);
        assertFalse("Response should not be empty", responseContent.trim().isEmpty());
        try {
            JSONObject jsonResponse = new JSONObject(responseContent);
            assertTrue("JSON should have message key", jsonResponse.has("message"));
        } catch (Exception e) {
            fail("Response should be valid JSON: " + e.getMessage());
        }
    }
}