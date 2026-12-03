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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.IOException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.codehaus.jettison.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.etendoerp.metadata.utils.Constants;
import org.openbravo.dal.core.OBContext;

/**
 * Test class for {@link MenuService}.
 * <p>
 * This class provides comprehensive unit testing for the MenuService functionality,
 * including proper initialization, request processing, and JSON response generation.
 *
 * @author Generated Test
 */
public class MenuServiceTest extends BaseMetadataServiceTest {

    private static final String MOCK_MENU_IO_EXCEPTION_MESSAGE = "Mock IO Exception";

    private MenuService menuService;

    @Override
    protected String getServicePath() {
        return "/meta/menu";
    }

    @BeforeEach
    public void setUpMenuService() {
        menuService = new MenuService(mockRequest, mockResponse);
    }

    /**
     * Tests the successful instantiation of MenuService.
     * <p>
     * Verifies that the service can be properly constructed with valid HTTP request
     * and response objects, ensuring all required dependencies are correctly injected.
     */
    @Test
    public void testMenuServiceInstantiation() {
        assertNotNull("MenuService should be successfully instantiated", menuService);
        assertNotNull("Request should be properly injected", menuService.getRequest());
        assertNotNull("Response should be properly injected", menuService.getResponse());
    }

    /**
     * Tests the menu processing functionality.
     * <p>
     * Validates that the service can successfully process a menu request and generate
     * appropriate JSON response containing menu data. Ensures proper error handling
     * and response formatting.
     *
     * @throws IOException if an I/O error occurs during processing
     */
    @Test
    public void testProcessMenu() throws IOException {
        menuService.process();

        String responseContent = responseWriter.toString();
        assertNotNull("Response content should not be null", responseContent);
        assertFalse("Response should not be empty", responseContent.trim().isEmpty());

        try {
            JSONObject jsonResponse = new JSONObject(responseContent);
            assertNotNull("JSON response should be parseable", jsonResponse);
            assertTrue("JSON response should contain 'menu' key", jsonResponse.has("menu"));
            assertNotNull("'menu' should not be null", jsonResponse.get("menu"));

        } catch (Exception e) {
            fail("JSON response should be valid and contain 'menu' key: " + e.getMessage());
        }
    }

    /**
     * Tests the menu processing with different request contexts.
     * <p>
     * Validates that the service properly handles various request scenarios and
     * maintains consistent behavior across different execution contexts.
     *
     * @throws IOException if an I/O error occurs during processing
     */
    @Test
    public void testProcessMenuWithDifferentContext() throws IOException {
        OBContext.setAdminMode(true);

        try {
            menuService.process();

            String responseContent = responseWriter.toString();
            assertNotNull("Response should be generated in admin context", responseContent);
            assertFalse("Response should contain content", responseContent.trim().isEmpty());

        } finally {
            OBContext.restorePreviousMode();
        }
    }

    /**
     * Tests error handling during menu processing.
     * <p>
     * Validates that the service gracefully handles error conditions and provides
     * appropriate error responses without causing system failures.
     */
    @Test
    public void testMenuProcessingErrorHandling() {
        try {
            HttpServletRequest invalidRequest = mock(HttpServletRequest.class);
            HttpServletResponse invalidResponse = createErrorResponseMock(MOCK_MENU_IO_EXCEPTION_MESSAGE);
            when(invalidRequest.getPathInfo()).thenReturn("/meta/menu");

            MenuService errorTestService = new MenuService(invalidRequest, invalidResponse);

            assertIOExceptionIsHandledForMenu(errorTestService);
        } catch (Exception e) {
            fail("Unexpected exception occurred: " + e.getMessage());
        }
    }

    /**
     * Helper method to test IOException handling during menu processing.
     * This method extracts the nested try-catch logic to improve code organization
     * and maintainability.
     *
     * @param errorTestService The MenuService instance to test with error conditions
     */
    private void assertIOExceptionIsHandledForMenu(MenuService errorTestService) {
        boolean exceptionThrown = false;
        try {
            errorTestService.process();
        } catch (IOException e) {
            exceptionThrown = true;
            assertNotNull("Exception message should be provided", e.getMessage());
        }
        assertTrue("IOException should be properly handled", exceptionThrown);
    }

    /**
     * A GET answers with the body ETag, and a later GET that sends it back gets 304 without a body,
     * so the UI revalidates the menu on every load instead of downloading it again.
     */
    @Test
    public void testMenuAnswers304WhenTheETagMatches() throws IOException {
        menuService.process();

        ArgumentCaptor<String> etag = ArgumentCaptor.forClass(String.class);
        verify(mockResponse).setHeader(eq(Constants.ETAG_HEADER), etag.capture());
        verify(mockResponse).setHeader(Constants.CACHE_CONTROL_HEADER, Constants.CACHE_CONTROL_PRIVATE_NO_CACHE);

        HttpServletRequest revalidation = mock(HttpServletRequest.class);
        HttpServletResponse notModified = mock(HttpServletResponse.class);
        when(revalidation.getMethod()).thenReturn(Constants.GET);
        when(revalidation.getHeader(Constants.IF_NONE_MATCH_HEADER)).thenReturn(etag.getValue());

        new MenuService(revalidation, notModified).process();

        verify(notModified).setStatus(HttpServletResponse.SC_NOT_MODIFIED);
        verify(notModified).flushBuffer();
        verify(notModified, never()).getWriter();
    }
}
