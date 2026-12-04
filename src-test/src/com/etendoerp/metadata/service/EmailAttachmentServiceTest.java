/*
 *************************************************************************
 * The contents of this file are subject to the Etendo License
 * (the "License"), you may not use this file except in compliance
 * with the License.
 * You may obtain a copy of the License at
 * https://github.com/etendosoftware/etendo_core/blob/main/legal/Etendo_license.txt
 * Software distributed under the License is distributed on an
 * "AS IS" basis, WITHOUT WARRANTY OF ANY KIND, either express or
 * implied. See the License for the specific language governing rights
 * and limitations under the License.
 * All portions are Copyright (C) 2021-2026 FUTIT SERVICES, S.L
 * All Rights Reserved.
 * Contributor(s): Futit Services S.L.
 *************************************************************************
 */

package com.etendoerp.metadata.service;

import static com.etendoerp.metadata.MetadataTestConstants.KEY_SUCCESS;
import static com.etendoerp.metadata.MetadataTestConstants.PARAM_RECORD_ID;
import static com.etendoerp.metadata.MetadataTestConstants.PARAM_TAB_ID;
import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

import java.io.IOException;
import java.util.List;

import jakarta.servlet.ServletException;

import org.codehaus.jettison.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openbravo.dal.service.OBDal;
import org.openbravo.model.ad.ui.Tab;

import com.etendoerp.metadata.MetadataTestConstants;

/**
 * Tests for {@link EmailAttachmentService}.
 */
public class EmailAttachmentServiceTest extends BaseMetadataServiceTest {

    private EmailAttachmentService emailAttachmentService;

    @Override
    protected String getServicePath() {
        return MetadataTestConstants.EMAIL_CONFIG_PATH + "/attachments";
    }

    @BeforeEach
    public void setUpService() {
        emailAttachmentService = new EmailAttachmentService(mockRequest, mockResponse);
    }

    @Test
    public void testInstantiation() {
        assertNotNull("EmailAttachmentService should be instantiated", emailAttachmentService);
    }

    @Test
    public void testProcessMissingParameters() throws Exception {
        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn(null);
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn(null);

        emailAttachmentService.process();
        JSONObject json = parseJsonResponse(responseWriter.toString());

        assertFalse("Success should be false for missing parameters", json.getBoolean(KEY_SUCCESS));
        assertTrue("Should contain error message", json.has("message"));
    }

    @Test
    public void testProcessTabNotFound() throws Exception {
        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn("some-record-id");
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn("non-existent-tab-id");

        emailAttachmentService.process();
        JSONObject json = parseJsonResponse(responseWriter.toString());

        assertFalse("Success should be false for non-existent tab", json.getBoolean(KEY_SUCCESS));
        assertEquals("Tab not found.", json.getString("message"));
    }

    @Test
    public void testProcessMissingRecordIdOnly() throws Exception {
        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn(null);
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn("some-tab-id");

        emailAttachmentService.process();
        JSONObject json = parseJsonResponse(responseWriter.toString());

        assertFalse(json.getBoolean(KEY_SUCCESS));
    }

    @Test
    public void testProcessWithRealTab_returnsAttachments() throws Exception {
        @SuppressWarnings("unchecked")
        List<Tab> tabs = OBDal.getInstance().createCriteria(Tab.class).setMaxResults(1).list();
        if (tabs.isEmpty()) {
            return;
        }
        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn("some-record-id");
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn(tabs.get(0).getId());

        emailAttachmentService.process();
        JSONObject json = parseJsonResponse(responseWriter.toString());

        assertTrue("Success should be true when tab exists", json.getBoolean(KEY_SUCCESS));
        assertTrue("Should have attachments key", json.has("attachments"));
    }

    @Test
    public void testGetFallbackErrorMessage_returnsExpected() {
        assertEquals("Failed to load attachments.", emailAttachmentService.getFallbackErrorMessage());
    }

    /**
     * Covers lines 61-64 of EmailAttachmentService.executeEmailAction (success path)
     * by mocking OBDal.get() so the method proceeds past the tab lookup without a real DB.
     */
    @SuppressWarnings("rawtypes")
    @Test
    public void testExecuteEmailAction_successPath_withMockedTab() throws Exception {
        // RETURNS_DEEP_STUBS so mockTab.getTable() is non-null and .getId() can be stubbed
        Tab mockTab = mock(Tab.class, RETURNS_DEEP_STUBS);
        when(mockTab.getTable().getId()).thenReturn("table-1");

        when(mockRequest.getParameter("recordId")).thenReturn("rec-1");
        when(mockRequest.getParameter("tabId")).thenReturn("tab-1");

        try (org.mockito.MockedStatic<OBDal> obdal = mockStatic(OBDal.class)) {
            OBDal mockDal = mock(OBDal.class);
            obdal.when(OBDal::getInstance).thenReturn(mockDal);
            when(mockDal.get(Tab.class, "tab-1")).thenReturn(mockTab);

            org.hibernate.Session mockSession = mock(org.hibernate.Session.class);
            org.hibernate.query.NativeQuery mockQuery = mock(org.hibernate.query.NativeQuery.class);
            when(mockDal.getSession()).thenReturn(mockSession);
            when(mockSession.createNativeQuery(anyString())).thenReturn(mockQuery);
            when(mockQuery.setParameter(anyString(), any())).thenReturn(mockQuery);
            when(mockQuery.list()).thenReturn(java.util.Collections.emptyList());

            emailAttachmentService.process();
        }

        JSONObject json = parseJsonResponse(responseWriter.toString());
        assertTrue("Success should be true when tab and record lookup succeed", json.getBoolean(KEY_SUCCESS));
        assertTrue("Response should contain attachments key", json.has("attachments"));
    }
}
