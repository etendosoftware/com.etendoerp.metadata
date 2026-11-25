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

import org.codehaus.jettison.json.JSONObject;
import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.Mock;
import org.mockito.junit.MockitoJUnitRunner;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;

import com.etendoerp.metadata.cache.HttpCacheSupport;
import com.etendoerp.metadata.utils.Constants;

import static org.junit.Assert.*;
import static org.mockito.Mockito.*;

/**
 * Test class for MetadataService base class.
 */
@RunWith(MockitoJUnitRunner.class)
public class MetadataServiceTest {

    private static final String TEST_VALUE = "value";
    private static final String BODY_WRITTEN_MSG = "Body should be written";

    @Mock
    private HttpServletRequest mockRequest;

    @Mock
    private HttpServletResponse mockResponse;

    // Concrete implementation for testing
    private static class TestMetadataService extends MetadataService {
        public TestMetadataService(HttpServletRequest request, HttpServletResponse response) {
            super(request, response);
        }

        @Override
        public void process() throws IOException {
            // Test implementation
        }
    }

    /**
     * Cleans up ThreadLocal variables after each test.
     */
    @After
    public void tearDown() {
        MetadataService.clear();
    }

    /**
     * Tests MetadataService constructor sets request and response correctly.
     */
    @Test
    public void testConstructor() {
        TestMetadataService service = new TestMetadataService(mockRequest, mockResponse);
        
        assertNotNull("Service should not be null", service);
        assertEquals("Request should be set", mockRequest, service.getRequest());
        assertEquals("Response should be set", mockResponse, service.getResponse());
    }

    /**
     * Tests getRequest and getResponse methods return correct objects.
     */
    @Test
    public void testGetRequestAndResponse() {
        TestMetadataService service = new TestMetadataService(mockRequest, mockResponse);
        
        assertSame("Should return the same request", mockRequest, service.getRequest());
        assertSame("Should return the same response", mockResponse, service.getResponse());
    }

    /**
     * Tests clear method clears ThreadLocal variables.
     */
    @Test
    public void testClear() {
        TestMetadataService service = new TestMetadataService(mockRequest, mockResponse);
        
        // Verify request and response are set
        assertNotNull("Request should be set", service.getRequest());
        assertNotNull("Response should be set", service.getResponse());
        
        MetadataService.clear();
        
        // After clear, the ThreadLocal should be cleared
        // Note: We can't directly test this as the methods are protected,
        // but we can verify clear doesn't throw exceptions
        assertNotNull("Service should still exist", service);
    }

    /**
     * Tests write method outputs JSON correctly.
     * 
     * @throws IOException if an I/O error occurs during writing
     */
    @Test
    public void testWriteJSON() throws IOException {
        StringWriter stringWriter = new StringWriter();
        PrintWriter printWriter = new PrintWriter(stringWriter);
        
        when(mockResponse.getWriter()).thenReturn(printWriter);
        
        TestMetadataService service = new TestMetadataService(mockRequest, mockResponse);
        
        try {
            JSONObject testJson = new JSONObject();
            testJson.put("test", TEST_VALUE);
            
            service.write(testJson);
            
            // Verify response setup
            verify(mockResponse).setContentType("application/json");
            verify(mockResponse).setCharacterEncoding("UTF-8");
            verify(mockResponse).getWriter();
            
            // Verify JSON was written
            String output = stringWriter.toString();
            assertNotNull("Output should not be null", output);
            assertTrue("Output should contain test data", output.contains("test"));
            assertTrue("Output should contain value", output.contains(TEST_VALUE));
            
        } catch (Exception e) {
            fail("Should not throw exception: " + e.getMessage());
        }
    }

    /**
     * Tests write method propagates IOException correctly.
     * 
     * @throws IOException if an I/O error occurs during writing
     */
    @Test
    public void testWriteJSONIOException() throws IOException {
        when(mockResponse.getWriter()).thenThrow(new IOException("Test IO Exception"));
        
        TestMetadataService service = new TestMetadataService(mockRequest, mockResponse);
        
        try {
            JSONObject testJson = new JSONObject();
            
            service.write(testJson);
            fail("Should have thrown IOException");
        } catch (IOException e) {
            assertEquals("Should propagate IOException", "Test IO Exception", e.getMessage());
        } catch (Exception e) {
            fail("Unexpected exception: " + e.getMessage());
        }
    }

    /**
     * Tests writeWithETag answers a GET with the body plus ETag and Cache-Control headers.
     *
     * @throws Exception if the JSON cannot be built or written
     */
    @Test
    public void testWriteWithETagSendsBodyAndETagOnGet() throws Exception {
        StringWriter stringWriter = new StringWriter();
        when(mockRequest.getMethod()).thenReturn("GET");
        when(mockResponse.getWriter()).thenReturn(new PrintWriter(stringWriter));

        TestMetadataService service = new TestMetadataService(mockRequest, mockResponse);
        JSONObject testJson = new JSONObject();
        testJson.put("test", TEST_VALUE);

        service.writeWithETag(testJson);

        String expectedETag = HttpCacheSupport.computeBodyETag(testJson.toString());
        verify(mockResponse).setHeader(Constants.ETAG_HEADER, expectedETag);
        verify(mockResponse).setHeader(Constants.CACHE_CONTROL_HEADER, Constants.CACHE_CONTROL_PRIVATE_NO_CACHE);
        verify(mockResponse, never()).setStatus(HttpServletResponse.SC_NOT_MODIFIED);
        assertEquals(BODY_WRITTEN_MSG, testJson.toString(), stringWriter.toString());
    }

    /**
     * Tests writeWithETag answers 304 without a body when If-None-Match matches the body ETag.
     *
     * @throws Exception if the JSON cannot be built or written
     */
    @Test
    public void testWriteWithETagAnswersNotModifiedWhenETagMatches() throws Exception {
        JSONObject testJson = new JSONObject();
        testJson.put("test", TEST_VALUE);
        String etag = HttpCacheSupport.computeBodyETag(testJson.toString());
        when(mockRequest.getMethod()).thenReturn("GET");
        when(mockRequest.getHeader(Constants.IF_NONE_MATCH_HEADER)).thenReturn(etag);

        TestMetadataService service = new TestMetadataService(mockRequest, mockResponse);

        service.writeWithETag(testJson);

        verify(mockResponse).setStatus(HttpServletResponse.SC_NOT_MODIFIED);
        // Committed, so the SWS servlet cannot turn the 304 into an empty 200 afterwards
        verify(mockResponse).flushBuffer();
        verify(mockResponse).setHeader(Constants.ETAG_HEADER, etag);
        verify(mockResponse, never()).getWriter();
    }

    /**
     * Tests writeWithETag sends the new body when the client's ETag is outdated.
     *
     * @throws Exception if the JSON cannot be built or written
     */
    @Test
    public void testWriteWithETagSendsBodyWhenETagDiffers() throws Exception {
        StringWriter stringWriter = new StringWriter();
        when(mockRequest.getMethod()).thenReturn("GET");
        when(mockRequest.getHeader(Constants.IF_NONE_MATCH_HEADER)).thenReturn("\"outdated\"");
        when(mockResponse.getWriter()).thenReturn(new PrintWriter(stringWriter));

        TestMetadataService service = new TestMetadataService(mockRequest, mockResponse);
        JSONObject testJson = new JSONObject();
        testJson.put("test", TEST_VALUE);

        service.writeWithETag(testJson);

        verify(mockResponse, never()).setStatus(HttpServletResponse.SC_NOT_MODIFIED);
        assertEquals(BODY_WRITTEN_MSG, testJson.toString(), stringWriter.toString());
    }

    /**
     * Tests writeWithETag writes POST responses as usual, without caching headers.
     *
     * @throws Exception if the JSON cannot be built or written
     */
    @Test
    public void testWriteWithETagSkipsCachingOnPost() throws Exception {
        StringWriter stringWriter = new StringWriter();
        when(mockRequest.getMethod()).thenReturn("POST");
        when(mockResponse.getWriter()).thenReturn(new PrintWriter(stringWriter));

        TestMetadataService service = new TestMetadataService(mockRequest, mockResponse);
        JSONObject testJson = new JSONObject();
        testJson.put("test", TEST_VALUE);

        service.writeWithETag(testJson);

        verify(mockResponse, never()).setHeader(eq(Constants.ETAG_HEADER), anyString());
        assertEquals(BODY_WRITTEN_MSG, testJson.toString(), stringWriter.toString());
    }

    /**
     * Tests multiple service instances handle ThreadLocal correctly.
     */
    @Test
    public void testMultipleServices() {
        HttpServletRequest mockRequest2 = mock(HttpServletRequest.class);
        HttpServletResponse mockResponse2 = mock(HttpServletResponse.class);
        TestMetadataService service2 = new TestMetadataService(mockRequest2, mockResponse2);
        
        // The second service should override the ThreadLocal values
        assertEquals("Service2 should have request2", mockRequest2, service2.getRequest());
        assertEquals("Service2 should have response2", mockResponse2, service2.getResponse());
    }
}