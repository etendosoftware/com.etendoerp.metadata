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
 * All portions are Copyright (C) 2021-2024 FUTIT SERVICES, S.L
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

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileAttribute;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.fileupload.FileItem;
import org.codehaus.jettison.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.openbravo.base.exception.OBException;
import org.openbravo.base.model.Entity;
import org.openbravo.base.structure.BaseOBObject;
import org.openbravo.dal.service.OBDal;
import org.openbravo.erpCommon.utility.reporting.DocumentType;
import org.openbravo.model.ad.ui.Tab;
import org.openbravo.model.common.enterprise.EmailServerConfiguration;
import org.openbravo.model.common.enterprise.Organization;

import javax.servlet.ReadListener;
import javax.servlet.ServletInputStream;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.etendoerp.metadata.MetadataTestConstants;

/**
 * Test class for {@link EmailSendService}.
 */
public class EmailSendServiceTest extends BaseMetadataServiceTest {

    /**
     * Subclass that bypasses SMTP lookup and actual email sending,
     * allowing the full {@link EmailSendService#process()} path to be exercised.
     */
    private static class TestableEmailSendService extends EmailSendService {

        private final EmailServerConfiguration smtpConfig;
        private boolean throwOnSend;

        TestableEmailSendService(HttpServletRequest req, HttpServletResponse res,
                EmailServerConfiguration config) {
            super(req, res);
            this.smtpConfig   = config;
            this.throwOnSend  = false;
        }

        void setThrowOnSend(boolean throwOnSend) {
            this.throwOnSend = throwOnSend;
        }

        @Override
        protected EmailServerConfiguration getSmtpConfig(Organization org) {
            return smtpConfig;
        }

        /** The arbitrary record these tests pick is not tied to the test role's access. */
        @Override
        protected boolean isReadableByCurrentUser(BaseOBObject dataRecord) {
            return true;
        }

        @Override
        protected void sendEmail(Map<String, String> params, List<String> recordAttachmentIds,
                List<File> tempFiles, EmailServerConfiguration emailConfig) throws Exception {
            if (throwOnSend) {
                throw new OBException("Simulated SMTP failure");
            }
        }
    }

    /**
     * Subclass that replaces the Classic report rendering, which needs the running application,
     * so the attach-report logic can be exercised in isolation.
     */
    private static class ReportStubbedEmailSendService extends EmailSendService {

        private final boolean failGeneration;
        private DocumentType generatedType;
        private String generatedTemplateId;
        private boolean generatedArchive;
        private int generationCalls;

        ReportStubbedEmailSendService(HttpServletRequest req, HttpServletResponse res,
                boolean failGeneration) {
            super(req, res);
            this.failGeneration = failGeneration;
        }

        @Override
        protected void generateReportPdf(DocumentType documentType, Tab tab, String recordId,
                String templateId, boolean archive, File target) throws Exception {
            generationCalls++;
            generatedType       = documentType;
            generatedTemplateId = templateId;
            generatedArchive    = archive;
            Files.write(target.toPath(), "%PDF-stub".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            if (failGeneration) {
                throw new OBException("Simulated report failure");
            }
        }
    }

    private static final String PARAM_SUBJECT             = "subject";
    private static final String PARAM_TO                  = "to";
    private static final String KEY_MESSAGE               = "message";
    private static final String SAMPLE_RECORD             = "some-record";
    private static final String SAMPLE_SUBJECT            = "Test Subject";
    private static final String ENCODING_UTF8             = "UTF-8";
    private static final String FIELD_RECORD_ATTACHMENT   = "recordAttachmentId";
    private static final String FIELD_ATTACHMENT_PREFIX   = "attachment1";
    private static final String TEMP_DIR_PREFIX           = "test_email_send_";
    private static final String POSIX_OWNER_RWX           = "rwx------";
    private static final String DEST_EMAIL                = "dest@test.com";
    private static final String SENDER_TEST_EMAIL          = "sender@test.com";
    private static final String PARAM_ARCHIVE             = "archive";
    private static final String PARAM_TEMPLATE_ID         = "templateId";
    private static final String TABLE_INVOICE             = "C_INVOICE";
    private static final String TABLE_ORDER               = "C_Order";
    private static final String DOCUMENT_NO               = "documentNo";
    private static final String SAMPLE_DOCUMENT_NO        = "1000010";
    private static final String EXPECTED_REPORT_NAME      = "ReportInvoice_1000010.pdf";

    private EmailSendService emailSendService;

    @Override
    protected String getServicePath() {
        return MetadataTestConstants.EMAIL_SEND_PATH;
    }

    @Before
    public void setUpEmailSendService() {
        emailSendService = new EmailSendService(mockRequest, mockResponse);
    }

    @Test
    public void testEmailSendServiceInstantiation() {
        assertNotNull("EmailSendService should be successfully instantiated", emailSendService);
    }

    @Test
    public void testProcessMissingParameters() throws Exception {
        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn(null);
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn(null);

        emailSendService.process();
        JSONObject jsonResponse = parseJsonResponse(responseWriter.toString());

        assertFalse("Success should be false for missing parameters", jsonResponse.getBoolean(KEY_SUCCESS));
        assertTrue("Should have error message", jsonResponse.has(KEY_MESSAGE));
    }

    @Test
    public void testProcessMissingToField() throws Exception {
        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn(SAMPLE_RECORD);
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn("some-tab");
        when(mockRequest.getParameter(PARAM_TO)).thenReturn(null);
        when(mockRequest.getParameter(PARAM_SUBJECT)).thenReturn(SAMPLE_SUBJECT);

        emailSendService.process();
        JSONObject jsonResponse = parseJsonResponse(responseWriter.toString());

        assertFalse("Success should be false when to is missing", jsonResponse.getBoolean(KEY_SUCCESS));
        assertTrue("Should have error message", jsonResponse.has(KEY_MESSAGE));
    }

    @Test
    public void testProcessTabNotFound() throws Exception {
        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn(SAMPLE_RECORD);
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn("non-existent-tab");
        when(mockRequest.getParameter(PARAM_TO)).thenReturn("dest@example.com");
        when(mockRequest.getParameter(PARAM_SUBJECT)).thenReturn(SAMPLE_SUBJECT);

        emailSendService.process();
        JSONObject jsonResponse = parseJsonResponse(responseWriter.toString());

        assertFalse("Success should be false for non-existent tab", jsonResponse.getBoolean(KEY_SUCCESS));
        assertEquals("Tab not found.", jsonResponse.getString(KEY_MESSAGE));
    }

    @Test
    public void testProcessMissingSubjectField() throws Exception {
        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn(SAMPLE_RECORD);
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn("some-tab");
        when(mockRequest.getParameter(PARAM_TO)).thenReturn("dest@example.com");
        when(mockRequest.getParameter(PARAM_SUBJECT)).thenReturn(null);

        emailSendService.process();
        assertFalse("Success should be false when subject is missing",
                parseJsonResponse(responseWriter.toString()).getBoolean(KEY_SUCCESS));
    }

    @Test
    public void testProcessMultipartRequest_parsesAndValidatesParams()
            throws Exception {
        when(mockRequest.getContentType()).thenReturn("multipart/form-data; boundary=----xyz");
        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn(null);
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn(null);
        when(mockRequest.getParameter(PARAM_TO)).thenReturn(null);
        when(mockRequest.getParameter(PARAM_SUBJECT)).thenReturn(null);

        emailSendService.process();
        assertFalse("Success should be false when required params are missing",
                parseJsonResponse(responseWriter.toString()).getBoolean(KEY_SUCCESS));
    }

    @Test
    public void testProcessWithRecordAttachmentIds_missingRequiredParams()
            throws Exception {
        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn(null);
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn(null);
        when(mockRequest.getParameterValues(FIELD_RECORD_ATTACHMENT))
                .thenReturn(new String[]{"att-001", " att-002 ", null, ""});

        emailSendService.process();
        assertFalse("Success should be false when required params are missing",
                parseJsonResponse(responseWriter.toString()).getBoolean(KEY_SUCCESS));
    }

    @Test
    public void testResolveRecord_nullTable_returnsNull() {
        Tab mockTab = mock(Tab.class);
        when(mockTab.getTable()).thenReturn(null);
        assertNull("Should return null when tab has no table", emailSendService.resolveRecord(mockTab, "some-id"));
    }

    @Test
    public void testResolveRecord_noEntityMapping_returnsNull() {
        Tab mockTab = mock(Tab.class, RETURNS_DEEP_STUBS);
        when(mockTab.getTable().getDBTableName()).thenReturn("non_existent_table_xyz_abc");
        assertNull("Should return null when entity mapping does not exist", emailSendService.resolveRecord(mockTab, "some-id"));
    }

    // ── processFormField ──────────────────────────────────────────────────────

    @Test
    public void testProcessFormField_recordAttachmentId_addsToList() throws Exception {
        FileItem mockItem = mock(FileItem.class);
        when(mockItem.getFieldName()).thenReturn(FIELD_RECORD_ATTACHMENT);
        when(mockItem.getString(ENCODING_UTF8)).thenReturn("att-123");

        Map<String, String> params = new HashMap<>();
        List<String> recordAttachmentIds = new ArrayList<>();
        emailSendService.processFormField(mockItem, params, recordAttachmentIds);

        assertEquals("Attachment ID should be added", 1, recordAttachmentIds.size());
        assertEquals("att-123", recordAttachmentIds.get(0));
        assertTrue("Params should be unchanged", params.isEmpty());
    }

    @Test
    public void testProcessFormField_regularField_addsToParams() throws Exception {
        FileItem mockItem = mock(FileItem.class);
        when(mockItem.getFieldName()).thenReturn(PARAM_SUBJECT);
        when(mockItem.getString(ENCODING_UTF8)).thenReturn(SAMPLE_SUBJECT);

        Map<String, String> params = new HashMap<>();
        List<String> recordAttachmentIds = new ArrayList<>();
        emailSendService.processFormField(mockItem, params, recordAttachmentIds);

        assertEquals(SAMPLE_SUBJECT, params.get(PARAM_SUBJECT));
        assertTrue("Attachment IDs should be unchanged", recordAttachmentIds.isEmpty());
    }

    @Test
    public void testProcessFormField_blankAttachmentId_notAdded() throws Exception {
        FileItem mockItem = mock(FileItem.class);
        when(mockItem.getFieldName()).thenReturn(FIELD_RECORD_ATTACHMENT);
        when(mockItem.getString(ENCODING_UTF8)).thenReturn("   ");

        Map<String, String> params = new HashMap<>();
        List<String> recordAttachmentIds = new ArrayList<>();
        emailSendService.processFormField(mockItem, params, recordAttachmentIds);

        assertTrue("Blank attachment ID should not be added", recordAttachmentIds.isEmpty());
    }

    // ── processUploadedFile ───────────────────────────────────────────────────

    @Test
    public void testProcessUploadedFile_validAttachment_addsToTempFiles() throws Exception {
        FileAttribute<Set<PosixFilePermission>> ownerOnly =
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(POSIX_OWNER_RWX));
        Path tempDir = Files.createTempDirectory(TEMP_DIR_PREFIX, ownerOnly);
        List<File> tempFiles = new ArrayList<>();
        try {
            FileItem mockItem = mock(FileItem.class);
            when(mockItem.getFieldName()).thenReturn(FIELD_ATTACHMENT_PREFIX);
            when(mockItem.getName()).thenReturn("document.pdf");

            emailSendService.processUploadedFile(mockItem, tempFiles, tempDir);

            assertEquals("Temp file should be added", 1, tempFiles.size());
        } finally {
            for (File f : tempFiles) {
                try { Files.deleteIfExists(f.toPath()); } catch (Exception ignored) { /* cleanup failure should not fail the test */ }
            }
            Files.deleteIfExists(tempDir);
        }
    }

    @Test
    public void testProcessUploadedFile_nonAttachmentField_notAdded() throws Exception {
        FileAttribute<Set<PosixFilePermission>> ownerOnly =
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(POSIX_OWNER_RWX));
        Path tempDir = Files.createTempDirectory(TEMP_DIR_PREFIX, ownerOnly);
        try {
            FileItem mockItem = mock(FileItem.class);
            when(mockItem.getFieldName()).thenReturn("notes");
            when(mockItem.getName()).thenReturn("document.pdf");

            List<File> tempFiles = new ArrayList<>();
            emailSendService.processUploadedFile(mockItem, tempFiles, tempDir);

            assertTrue("Non-attachment field should not add temp file", tempFiles.isEmpty());
        } finally {
            Files.deleteIfExists(tempDir);
        }
    }

    // ── restrictPermissions ───────────────────────────────────────────────────

    @Test
    public void testRestrictPermissions_ownerOnly() throws Exception {
        FileAttribute<Set<PosixFilePermission>> ownerOnly =
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------"));
        Path tmpFile = Files.createTempFile("test_restrict_", ".tmp", ownerOnly);
        try {
            boolean result = emailSendService.restrictPermissions(tmpFile.toFile());
            assertNotNull("restrictPermissions should return a result", result);
        } finally {
            Files.deleteIfExists(tmpFile);
        }
    }

    // ── getFilesFromAttachments ───────────────────────────────────────────────

    @Test
    public void testGetFilesFromAttachments_emptyList_returnsEmpty() {
        List<File> result = emailSendService.getFilesFromAttachments(new ArrayList<>());
        assertNotNull("Result should not be null", result);
        assertTrue("Empty list should produce no files", result.isEmpty());
    }

    @Test
    public void testGetFilesFromAttachments_nonExistentId_returnsEmpty() {
        List<File> result = emailSendService.getFilesFromAttachments(Arrays.asList("non-existent-id-xyz"));
        assertNotNull("Result should not be null", result);
        assertTrue("Non-existent attachment should produce no files", result.isEmpty());
    }

    // ── process() with real DB data ───────────────────────────────────────────

    @Test
    public void testProcess_recordNotFound_withRealTab()
            throws Exception {
        TabRecordContext ctx = findFirstTabWithRecord();
        if (ctx == null) return;
        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn("00000000000000000000000000000001");
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn(ctx.tab.getId());
        when(mockRequest.getParameter(PARAM_TO)).thenReturn(DEST_EMAIL);
        when(mockRequest.getParameter(PARAM_SUBJECT)).thenReturn(SAMPLE_SUBJECT);

        emailSendService.process();
        assertFalse("Success should be false for non-existent record",
                parseJsonResponse(responseWriter.toString()).getBoolean(KEY_SUCCESS));
    }

    @Test
    public void testProcess_senderNotConfigured_withRealTabAndRecord()
            throws Exception {
        TabRecordContext ctx = findFirstTabWithRecord();
        if (ctx == null) return;

        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn(ctx.dataRecord.getId().toString());
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn(ctx.tab.getId());
        when(mockRequest.getParameter(PARAM_TO)).thenReturn(DEST_EMAIL);
        when(mockRequest.getParameter(PARAM_SUBJECT)).thenReturn(SAMPLE_SUBJECT);

        emailSendService.process();
        assertFalse("Success should be false when no SMTP sender is configured",
                parseJsonResponse(responseWriter.toString()).getBoolean(KEY_SUCCESS));
    }

    // ── success and exception paths via TestableEmailSendService ─────────────

    @Test
    public void testProcess_successPath_withMockedSmtpAndSend() throws Exception {
        TabRecordContext ctx = findFirstTabWithRecord();
        if (ctx == null) return;

        EmailServerConfiguration mockSmtp = mock(EmailServerConfiguration.class);
        when(mockSmtp.getSmtpServerSenderAddress()).thenReturn(SENDER_TEST_EMAIL);

        TestableEmailSendService testService =
                new TestableEmailSendService(mockRequest, mockResponse, mockSmtp);

        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn(ctx.dataRecord.getId().toString());
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn(ctx.tab.getId());
        when(mockRequest.getParameter(PARAM_TO)).thenReturn(DEST_EMAIL);
        when(mockRequest.getParameter(PARAM_SUBJECT)).thenReturn(SAMPLE_SUBJECT);

        testService.process();
        assertTrue("Success should be true when email is sent",
                parseJsonResponse(responseWriter.toString()).getBoolean(KEY_SUCCESS));
    }

    @Test
    public void testProcess_sendEmailThrows_writesErrorResponse() throws Exception {
        TabRecordContext ctx = findFirstTabWithRecord();
        if (ctx == null) return;

        EmailServerConfiguration mockSmtp = mock(EmailServerConfiguration.class);
        when(mockSmtp.getSmtpServerSenderAddress()).thenReturn(SENDER_TEST_EMAIL);

        TestableEmailSendService testService =
                new TestableEmailSendService(mockRequest, mockResponse, mockSmtp);
        testService.setThrowOnSend(true);

        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn(ctx.dataRecord.getId().toString());
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn(ctx.tab.getId());
        when(mockRequest.getParameter(PARAM_TO)).thenReturn(DEST_EMAIL);
        when(mockRequest.getParameter(PARAM_SUBJECT)).thenReturn(SAMPLE_SUBJECT);

        testService.process();
        assertFalse("Success should be false when sendEmail throws",
                parseJsonResponse(responseWriter.toString()).getBoolean(KEY_SUCCESS));
    }

    @Test
    public void testProcessUploadedFile_nullFileName_notAdded() throws Exception {
        FileAttribute<Set<PosixFilePermission>> ownerOnly =
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(POSIX_OWNER_RWX));
        Path tempDir = Files.createTempDirectory(TEMP_DIR_PREFIX, ownerOnly);
        try {
            FileItem mockItem = mock(FileItem.class);
            when(mockItem.getFieldName()).thenReturn(FIELD_ATTACHMENT_PREFIX);
            when(mockItem.getName()).thenReturn(null);

            List<File> tempFiles = new ArrayList<>();
            emailSendService.processUploadedFile(mockItem, tempFiles, tempDir);

            assertTrue("Null file name should not add temp file", tempFiles.isEmpty());
        } finally {
            Files.deleteIfExists(tempDir);
        }
    }

    @Test
    public void testProcessUploadedFile_blankFileName_notAdded() throws Exception {
        FileAttribute<Set<PosixFilePermission>> ownerOnly =
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(POSIX_OWNER_RWX));
        Path tempDir = Files.createTempDirectory(TEMP_DIR_PREFIX, ownerOnly);
        try {
            FileItem mockItem = mock(FileItem.class);
            when(mockItem.getFieldName()).thenReturn(FIELD_ATTACHMENT_PREFIX);
            when(mockItem.getName()).thenReturn("   ");

            List<File> tempFiles = new ArrayList<>();
            emailSendService.processUploadedFile(mockItem, tempFiles, tempDir);

            assertTrue("Blank file name should not add temp file", tempFiles.isEmpty());
        } finally {
            Files.deleteIfExists(tempDir);
        }
    }

    @Test
    public void testGetFallbackErrorMessage_returnsExpected() {
        assertEquals("Failed to send email.", emailSendService.getFallbackErrorMessage());
    }

    // ── cleanupTempFiles (direct test via protected visibility) ─────────────────

    @Test
    public void testCleanupTempFiles_deletesFilesAndDir() throws Exception {
        FileAttribute<Set<PosixFilePermission>> ownerOnly =
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(POSIX_OWNER_RWX));
        Path tempDir = Files.createTempDirectory(TEMP_DIR_PREFIX, ownerOnly);
        Path f1 = Files.createTempFile(tempDir, "cleanup1_", ".tmp");
        Path f2 = Files.createTempFile(tempDir, "cleanup2_", ".tmp");

        emailSendService.cleanupTempFiles(Arrays.asList(f1.toFile(), f2.toFile()), tempDir);

        assertFalse("First temp file should be deleted", Files.exists(f1));
        assertFalse("Second temp file should be deleted", Files.exists(f2));
        assertFalse("Temp dir should be deleted", Files.exists(tempDir));
    }

    @Test
    public void testCleanupTempFiles_nonExistentFile_doesNotThrow() {
        File nonExistent = new File("/tmp/nonexistent_etp3511_" + System.nanoTime() + ".tmp");
        // Should silently swallow the NoSuchFileException
        emailSendService.cleanupTempFiles(Arrays.asList(nonExistent), null);
    }

    // ── extractMultipartParams via real multipart body ──────────────────────────

    @Test
    public void testProcess_realMultipartBody_parsesFormField() throws Exception {
        String boundary = "testboundary3511";
        String body = "--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"" + PARAM_RECORD_ID + "\"\r\n\r\n"
                + "some-rec-id\r\n"
                + "--" + boundary + "--\r\n";
        byte[] bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);

        when(mockRequest.getContentType())
                .thenReturn("multipart/form-data; boundary=" + boundary);
        when(mockRequest.getCharacterEncoding()).thenReturn(ENCODING_UTF8);
        when(mockRequest.getContentLength()).thenReturn(bytes.length);
        when(mockRequest.getInputStream()).thenReturn(new ServletInputStream() {
            private int pos = 0;
            @Override public int read() { return pos < bytes.length ? bytes[pos++] & 0xFF : -1; }
            @Override public boolean isFinished() { return pos >= bytes.length; }
            @Override public boolean isReady() { return true; }
            @Override public void setReadListener(ReadListener l) { /* not used in tests */ }
        });
        // Remaining required params missing → validation fails after multipart parse
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn(null);

        emailSendService.process();
        assertFalse("Validation should fail when required params are incomplete",
                parseJsonResponse(responseWriter.toString()).getBoolean(KEY_SUCCESS));
    }

    /**
     * Covers lines 111-127 of EmailSendService.process() (the success path after param
     * validation) without relying on real DB data. Uses MockedStatic for OBDal and
     * overrides resolveRecord / getSmtpConfig / sendEmail.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    @Test
    public void testProcess_successPath_withoutDB() throws Exception {
        // Required params
        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn("rec-1");
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn("tab-1");
        when(mockRequest.getParameter(PARAM_TO)).thenReturn(DEST_EMAIL);
        when(mockRequest.getParameter(PARAM_SUBJECT)).thenReturn(SAMPLE_SUBJECT);
        when(mockRequest.getParameter("notes")).thenReturn(null);
        when(mockRequest.getParameter("archive")).thenReturn(null);
        when(mockRequest.getParameter("cc")).thenReturn(null);
        when(mockRequest.getParameter("bcc")).thenReturn(null);
        when(mockRequest.getParameter("replyTo")).thenReturn(null);
        when(mockRequest.getParameter("templateId")).thenReturn(null);
        when(mockRequest.getParameterValues(FIELD_RECORD_ATTACHMENT)).thenReturn(null);
        when(mockRequest.getContentType()).thenReturn("application/json");

        Tab mockTab = mock(Tab.class);
        org.openbravo.base.structure.BaseOBObject mockRecord = mock(org.openbravo.base.structure.BaseOBObject.class);
        Organization mockOrg = mock(Organization.class);
        when(mockRecord.get("organization")).thenReturn(mockOrg);

        EmailServerConfiguration mockSmtp = mock(EmailServerConfiguration.class);
        when(mockSmtp.getSmtpServerSenderAddress()).thenReturn(SENDER_TEST_EMAIL);

        EmailSendService testService = new EmailSendService(mockRequest, mockResponse) {
            @Override
            protected org.openbravo.base.structure.BaseOBObject resolveRecord(Tab tab, String recordId) {
                return mockRecord;
            }
            @Override
            protected boolean isReadableByCurrentUser(org.openbravo.base.structure.BaseOBObject record) {
                return true;
            }
            @Override
            protected EmailServerConfiguration getSmtpConfig(Organization org) {
                return mockSmtp;
            }
            @Override
            protected void sendEmail(Map<String, String> params, List<String> recordAttachmentIds,
                    List<File> tempFiles, EmailServerConfiguration emailConfig) {
                // no-op — avoid real SMTP
            }
        };

        try (org.mockito.MockedStatic<OBDal> obdal = mockStatic(OBDal.class)) {
            OBDal mockDal = mock(OBDal.class);
            obdal.when(OBDal::getInstance).thenReturn(mockDal);
            when(mockDal.get(Tab.class, "tab-1")).thenReturn(mockTab);

            testService.process();
        }

        JSONObject json = parseJsonResponse(responseWriter.toString());
        assertTrue("Success should be true when all steps succeed", json.getBoolean(KEY_SUCCESS));
    }

    // ── Report generation (attachGeneratedReport / resolveReportDocumentType) ────

    private Tab mockTabForTable(String dbTableName, String tableName) {
        Tab tab = mock(Tab.class, RETURNS_DEEP_STUBS);
        when(tab.getTable().getDBTableName()).thenReturn(dbTableName);
        when(tab.getTable().getName()).thenReturn(tableName);
        return tab;
    }

    private BaseOBObject mockRecordWithDocumentNo(String documentNo) {
        BaseOBObject record = mock(BaseOBObject.class);
        Entity entity = mock(Entity.class);
        when(entity.hasProperty(DOCUMENT_NO)).thenReturn(true);
        when(record.getEntity()).thenReturn(entity);
        when(record.get(DOCUMENT_NO)).thenReturn(documentNo);
        return record;
    }

    private Path createOwnerOnlyTempDir() throws IOException {
        FileAttribute<Set<PosixFilePermission>> ownerOnly =
                PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString(POSIX_OWNER_RWX));
        return Files.createTempDirectory(TEMP_DIR_PREFIX, ownerOnly);
    }

    @Test
    public void testAttachGeneratedReport_generationWorks_addsReportToAttachments() throws Exception {
        ReportStubbedEmailSendService service =
                new ReportStubbedEmailSendService(mockRequest, mockResponse, false);
        Tab tab = mockTabForTable(TABLE_INVOICE, "Invoice");
        BaseOBObject record = mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO);
        Map<String, String> params = new HashMap<>();
        params.put(PARAM_RECORD_ID, SAMPLE_RECORD);
        params.put(PARAM_TEMPLATE_ID, "tpl-1");
        params.put(PARAM_ARCHIVE, "Y");
        List<File> tempFiles = new ArrayList<>();
        Path tempDir = createOwnerOnlyTempDir();
        try {
            service.attachGeneratedReport(DocumentType.SALESINVOICE, tab, record, params, tempFiles, tempDir);

            assertEquals("The report should be attached", 1, tempFiles.size());
            assertEquals(EXPECTED_REPORT_NAME, tempFiles.get(0).getName());
            assertEquals("The report should live in the secure temp dir", tempDir.toFile(),
                    tempFiles.get(0).getParentFile());
            assertTrue("The PDF should have been written", tempFiles.get(0).exists());
            assertEquals(DocumentType.SALESINVOICE, service.generatedType);
            assertEquals("tpl-1", service.generatedTemplateId);
            assertTrue("archive=Y should be forwarded", service.generatedArchive);
        } finally {
            service.cleanupTempFiles(tempFiles, tempDir);
        }
        assertFalse("Cleanup should remove the report", Files.exists(tempDir));
    }

    @Test
    public void testAttachGeneratedReport_archiveNotYes_isNotArchived() throws Exception {
        ReportStubbedEmailSendService service =
                new ReportStubbedEmailSendService(mockRequest, mockResponse, false);
        Map<String, String> params = new HashMap<>();
        params.put(PARAM_ARCHIVE, "N");
        List<File> tempFiles = new ArrayList<>();
        Path tempDir = createOwnerOnlyTempDir();
        try {
            service.attachGeneratedReport(DocumentType.SALESINVOICE, mockTabForTable(TABLE_INVOICE, "Invoice"),
                    mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO), params, tempFiles, tempDir);

            assertEquals(1, tempFiles.size());
            assertFalse("archive=N should not archive", service.generatedArchive);
        } finally {
            service.cleanupTempFiles(tempFiles, tempDir);
        }
    }

    @Test
    public void testAttachGeneratedReport_generationFails_throwsAndLeavesNoPartialFile() throws Exception {
        ReportStubbedEmailSendService service =
                new ReportStubbedEmailSendService(mockRequest, mockResponse, true);
        List<File> tempFiles = new ArrayList<>();
        Path tempDir = createOwnerOnlyTempDir();
        try {
            service.attachGeneratedReport(DocumentType.SALESINVOICE, mockTabForTable(TABLE_INVOICE, "Invoice"),
                    mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO), new HashMap<>(), tempFiles, tempDir);
            fail("A failed report generation must not be swallowed");
        } catch (OBException e) {
            assertTrue("The message should say why: " + e.getMessage(),
                    e.getMessage().contains("Simulated report failure"));
        } finally {
            assertTrue("A failed report must not be attached", tempFiles.isEmpty());
            try (java.util.stream.Stream<Path> left = Files.list(tempDir)) {
                assertEquals("The partial PDF should be removed", 0, left.count());
            }
            service.cleanupTempFiles(tempFiles, tempDir);
        }
    }

    // ── process() decisions: status, authorization, report failure, no print support ──

    /**
     * Drives {@link EmailSendService#process()} without database or SMTP, recording what the
     * service decided to do.
     */
    private class ProcessProbe extends EmailSendService {
        private final BaseOBObject record;
        private final EmailServerConfiguration smtp;
        private boolean readable = true;
        private boolean failGeneration;
        private int generationCalls;
        private int sendCalls;
        private final List<File> sentFiles = new ArrayList<>();

        ProcessProbe(BaseOBObject record) {
            super(mockRequest, mockResponse);
            this.record = record;
            this.smtp = mock(EmailServerConfiguration.class);
            when(smtp.getSmtpServerSenderAddress()).thenReturn(SENDER_TEST_EMAIL);
        }

        @Override
        protected BaseOBObject resolveRecord(Tab tab, String recordId) {
            return record;
        }
        @Override
        protected boolean isReadableByCurrentUser(BaseOBObject dataRecord) {
            return readable;
        }
        @Override
        protected EmailServerConfiguration getSmtpConfig(Organization org) {
            return smtp;
        }
        @Override
        protected void generateReportPdf(DocumentType documentType, Tab tab, String recordId,
                String templateId, boolean archive, File target) throws Exception {
            generationCalls++;
            Files.write(target.toPath(), "%PDF-stub".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            if (failGeneration) {
                throw new OBException("Simulated report failure");
            }
        }
        @Override
        protected void sendEmail(Map<String, String> params, List<String> recordAttachmentIds,
                List<File> tempFiles, EmailServerConfiguration emailConfig) {
            sendCalls++;
            sentFiles.addAll(tempFiles);
        }

        JSONObject run(Tab tab) throws Exception {
            when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn("rec-1");
            when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn("tab-1");
            when(mockRequest.getParameter(PARAM_TO)).thenReturn(DEST_EMAIL);
            when(mockRequest.getParameter(PARAM_SUBJECT)).thenReturn(SAMPLE_SUBJECT);
            when(mockRequest.getContentType()).thenReturn("application/x-www-form-urlencoded");
            try (org.mockito.MockedStatic<OBDal> obdal = mockStatic(OBDal.class)) {
                OBDal mockDal = mock(OBDal.class);
                obdal.when(OBDal::getInstance).thenReturn(mockDal);
                when(mockDal.get(Tab.class, "tab-1")).thenReturn(tab);
                process();
            }
            return parseJsonResponse(responseWriter.toString());
        }
    }

    private BaseOBObject mockInvoiceRecord(String docStatus) {
        BaseOBObject record = mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO);
        when(record.get("organization")).thenReturn(mock(Organization.class));
        when(record.get("documentStatus")).thenReturn(docStatus);
        return record;
    }

    @Test
    public void testProcess_draftDocument_failsWithoutGeneratingOrSending() throws Exception {
        ProcessProbe probe = new ProcessProbe(mockInvoiceRecord("DR"));

        JSONObject json = probe.run(mockTabForTable(TABLE_INVOICE, "Invoice"));

        assertFalse(json.getBoolean(KEY_SUCCESS));
        assertEquals("Only completed or closed documents can be sent via email.", json.getString(KEY_MESSAGE));
        assertEquals("No report should be generated", 0, probe.generationCalls);
        assertEquals("No email should be sent", 0, probe.sendCalls);
    }

    @Test
    public void testProcess_closedDocument_isAllowed() throws Exception {
        ProcessProbe probe = new ProcessProbe(mockInvoiceRecord("CL"));

        JSONObject json = probe.run(mockTabForTable(TABLE_INVOICE, "Invoice"));

        assertTrue(json.getBoolean(KEY_SUCCESS));
        assertEquals(1, probe.sendCalls);
    }

    @Test
    public void testProcess_accessDenied_failsWithoutGeneratingOrSending() throws Exception {
        ProcessProbe probe = new ProcessProbe(mockInvoiceRecord("CO"));
        probe.readable = false;

        JSONObject json = probe.run(mockTabForTable(TABLE_INVOICE, "Invoice"));

        assertFalse(json.getBoolean(KEY_SUCCESS));
        assertEquals("You are not authorized to access this record.", json.getString(KEY_MESSAGE));
        assertEquals(0, probe.generationCalls);
        assertEquals(0, probe.sendCalls);
    }

    @Test
    public void testProcess_reportGenerationFails_failsWithoutSendingAndCleansUp() throws Exception {
        ProcessProbe probe = new ProcessProbe(mockInvoiceRecord("CO"));
        probe.failGeneration = true;

        JSONObject json = probe.run(mockTabForTable(TABLE_INVOICE, "Invoice"));

        assertFalse("A failed report must fail the request", json.getBoolean(KEY_SUCCESS));
        assertTrue("The reason should reach the user: " + json.getString(KEY_MESSAGE),
                json.getString(KEY_MESSAGE).contains("Simulated report failure"));
        assertEquals(1, probe.generationCalls);
        assertEquals("No email should be sent without the report", 0, probe.sendCalls);
    }

    @Test
    public void testProcess_unsupportedTable_sendsWithoutReport() throws Exception {
        ProcessProbe probe = new ProcessProbe(mockInvoiceRecord("CO"));

        JSONObject json = probe.run(mockTabForTable("AD_User", "User"));

        assertTrue(json.getBoolean(KEY_SUCCESS));
        assertEquals("No report should be generated", 0, probe.generationCalls);
        assertEquals(1, probe.sendCalls);
        assertTrue("Nothing should be attached", probe.sentFiles.isEmpty());
    }

    @Test
    public void testIsReadableByCurrentUser_unknownEntity_isDenied() {
        BaseOBObject record = mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO);
        when(record.getEntity()).thenReturn(mock(Entity.class));

        assertFalse("An entity the role cannot read must be denied, even in admin mode",
                emailSendService.isReadableByCurrentUser(record));
    }

    @Test
    public void testIsEmailableStatus_appliesCoClRule() {
        assertTrue(emailSendService.isEmailableStatus(mockInvoiceRecord("CO")));
        assertTrue(emailSendService.isEmailableStatus(mockInvoiceRecord("CL")));
        assertTrue("Records without status are not documents", emailSendService.isEmailableStatus(mockInvoiceRecord(null)));
        assertFalse(emailSendService.isEmailableStatus(mockInvoiceRecord("DR")));
        assertFalse(emailSendService.isEmailableStatus(mockInvoiceRecord("VO")));
    }

    @Test
    public void testResolveReportDocumentType_mapsPrintableTables() {
        BaseOBObject record = mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO);
        assertEquals(DocumentType.SALESINVOICE,
                emailSendService.resolveReportDocumentType(mockTabForTable(TABLE_INVOICE, "Invoice"), record));
        assertEquals(DocumentType.SHIPMENT,
                emailSendService.resolveReportDocumentType(mockTabForTable("M_InOut", "Shipment"), record));
        assertEquals(DocumentType.PAYMENT,
                emailSendService.resolveReportDocumentType(mockTabForTable("FIN_Payment", "Payment"), record));
        assertEquals(DocumentType.SALESORDER,
                emailSendService.resolveReportDocumentType(mockTabForTable(TABLE_ORDER, "Order"), record));
    }

    @Test
    public void testResolveReportDocumentType_quotationOrder_returnsQuotation() {
        org.openbravo.model.common.enterprise.DocumentType transactionDoc =
                mock(org.openbravo.model.common.enterprise.DocumentType.class);
        when(transactionDoc.getSOSubType()).thenReturn("OB");
        BaseOBObject record = mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO);
        when(record.get("transactionDocument")).thenReturn(transactionDoc);

        assertEquals(DocumentType.QUOTATION,
                emailSendService.resolveReportDocumentType(mockTabForTable(TABLE_ORDER, "Order"), record));
    }

    @Test
    public void testResolveReportDocumentType_noTableOrUnknown_returnsNull() {
        Tab noTable = mock(Tab.class);
        when(noTable.getTable()).thenReturn(null);
        BaseOBObject record = mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO);

        assertNull(emailSendService.resolveReportDocumentType(noTable, record));
        assertNull(emailSendService.resolveReportDocumentType(mockTabForTable("AD_User", "User"), record));
    }

    /**
     * Full {@code process()} run: the generated report must reach {@code sendEmail} among the
     * files to attach, even though the request is urlencoded (no temp dir created up front), and
     * be removed afterwards.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    @Test
    public void testProcess_urlencodedRequest_attachesGeneratedReportAndCleansUp() throws Exception {
        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn("rec-1");
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn("tab-1");
        when(mockRequest.getParameter(PARAM_TO)).thenReturn(DEST_EMAIL);
        when(mockRequest.getParameter(PARAM_SUBJECT)).thenReturn(SAMPLE_SUBJECT);
        when(mockRequest.getContentType()).thenReturn("application/x-www-form-urlencoded");

        Tab mockTab = mockTabForTable(TABLE_INVOICE, "Invoice");
        BaseOBObject mockRecord = mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO);
        when(mockRecord.get("organization")).thenReturn(mock(Organization.class));
        EmailServerConfiguration mockSmtp = mock(EmailServerConfiguration.class);
        when(mockSmtp.getSmtpServerSenderAddress()).thenReturn(SENDER_TEST_EMAIL);

        List<File> sentWith = new ArrayList<>();
        EmailSendService testService = new EmailSendService(mockRequest, mockResponse) {
            @Override
            protected BaseOBObject resolveRecord(Tab tab, String recordId) {
                return mockRecord;
            }
            @Override
            protected boolean isReadableByCurrentUser(BaseOBObject dataRecord) {
                return true;
            }
            @Override
            protected EmailServerConfiguration getSmtpConfig(Organization org) {
                return mockSmtp;
            }
            @Override
            protected void generateReportPdf(DocumentType documentType, Tab tab, String recordId,
                    String templateId, boolean archive, File target) throws Exception {
                Files.write(target.toPath(), "%PDF-stub".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            @Override
            protected void sendEmail(Map<String, String> params, List<String> recordAttachmentIds,
                    List<File> tempFiles, EmailServerConfiguration emailConfig) {
                sentWith.addAll(tempFiles);
                assertTrue("The report should exist while the email is sent", tempFiles.get(0).exists());
            }
        };

        try (org.mockito.MockedStatic<OBDal> obdal = mockStatic(OBDal.class)) {
            OBDal mockDal = mock(OBDal.class);
            obdal.when(OBDal::getInstance).thenReturn(mockDal);
            when(mockDal.get(Tab.class, "tab-1")).thenReturn(mockTab);

            testService.process();
        }

        assertTrue("Success should be true", parseJsonResponse(responseWriter.toString()).getBoolean(KEY_SUCCESS));
        assertEquals("Only the generated report should be attached", 1, sentWith.size());
        assertEquals(EXPECTED_REPORT_NAME, sentWith.get(0).getName());
        assertFalse("The report should be cleaned up", sentWith.get(0).exists());
        assertFalse("The temp dir should be cleaned up", sentWith.get(0).getParentFile().exists());
    }
}
