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
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import com.etendoerp.metadata.MetadataTestConstants;

/**
 * Test class for the report generation, access control and document status checks that
 * {@link EmailSendService} applies before sending an email.
 */
public class EmailSendServiceReportTest extends BaseMetadataServiceTest {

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
            Files.write(target.toPath(), SAMPLE_PDF_CONTENT.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            if (failGeneration) {
                throw new OBException(SIMULATED_REPORT_FAILURE);
            }
        }
    }

    private static final String PARAM_SUBJECT             = "subject";
    private static final String PARAM_TO                  = "to";
    private static final String KEY_MESSAGE               = "message";
    private static final String SAMPLE_RECORD             = "some-record";
    private static final String SAMPLE_SUBJECT            = "Test Subject";
    private static final String TEMP_DIR_PREFIX           = "test_email_send_";
    private static final String POSIX_OWNER_RWX           = "rwx------";
    private static final String DEST_EMAIL                = "dest@test.com";
    private static final String SENDER_TEST_EMAIL         = "sender@test.com";
    private static final String PARAM_ARCHIVE             = "archive";
    private static final String PARAM_TEMPLATE_ID         = "templateId";
    private static final String TABLE_INVOICE             = "C_INVOICE";
    private static final String TABLE_ORDER               = "C_Order";
    private static final String DOCUMENT_NO               = "documentNo";
    private static final String SAMPLE_DOCUMENT_NO        = "1000010";
    private static final String EXPECTED_REPORT_NAME      = "ReportInvoice_1000010.pdf";
    private static final String SAMPLE_PDF_CONTENT        = "%PDF-stub";
    private static final String SIMULATED_REPORT_FAILURE  = "Simulated report failure";
    private static final String TABLE_NAME_INVOICE        = "Invoice";
    private static final String SAMPLE_TAB_ID             = "tab-1";
    private static final String SAMPLE_RECORD_ID          = "rec-1";
    private static final String PROP_ORGANIZATION         = "organization";

    private EmailSendService emailSendService;

    @Override
    protected String getServicePath() {
        return MetadataTestConstants.EMAIL_SEND_PATH;
    }

    @Before
    public void setUpEmailSendService() {
        emailSendService = new EmailSendService(mockRequest, mockResponse);
    }

    // ── Report generation (attachGeneratedReport / resolveReportDocumentType) ────

    private Tab mockTabForTable(String dbTableName, String tableName) {
        Tab tab = mock(Tab.class, RETURNS_DEEP_STUBS);
        when(tab.getTable().getDBTableName()).thenReturn(dbTableName);
        when(tab.getTable().getName()).thenReturn(tableName);
        return tab;
    }

    private BaseOBObject mockRecordWithDocumentNo(String documentNo) {
        BaseOBObject dataRecord = mock(BaseOBObject.class);
        Entity entity = mock(Entity.class);
        when(entity.hasProperty(DOCUMENT_NO)).thenReturn(true);
        when(dataRecord.getEntity()).thenReturn(entity);
        when(dataRecord.get(DOCUMENT_NO)).thenReturn(documentNo);
        return dataRecord;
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
        Tab tab = mockTabForTable(TABLE_INVOICE, TABLE_NAME_INVOICE);
        BaseOBObject dataRecord = mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO);
        Map<String, String> params = new HashMap<>();
        params.put(PARAM_RECORD_ID, SAMPLE_RECORD);
        params.put(PARAM_TEMPLATE_ID, "tpl-1");
        params.put(PARAM_ARCHIVE, "Y");
        List<File> tempFiles = new ArrayList<>();
        Path tempDir = createOwnerOnlyTempDir();
        try {
            service.attachGeneratedReport(DocumentType.SALESINVOICE, tab, dataRecord, params, tempFiles, tempDir);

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
            service.attachGeneratedReport(DocumentType.SALESINVOICE, mockTabForTable(TABLE_INVOICE, TABLE_NAME_INVOICE),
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
            service.attachGeneratedReport(DocumentType.SALESINVOICE, mockTabForTable(TABLE_INVOICE, TABLE_NAME_INVOICE),
                    mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO), new HashMap<>(), tempFiles, tempDir);
            fail("A failed report generation must not be swallowed");
        } catch (OBException e) {
            assertTrue("The message should say why: " + e.getMessage(),
                    e.getMessage().contains(SIMULATED_REPORT_FAILURE));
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
        private final BaseOBObject dataRecord;
        private final EmailServerConfiguration smtp;
        private boolean readable = true;
        private boolean failGeneration;
        private int generationCalls;
        private int sendCalls;
        private final List<File> sentFiles = new ArrayList<>();

        ProcessProbe(BaseOBObject dataRecord) {
            super(mockRequest, mockResponse);
            this.dataRecord = dataRecord;
            this.smtp = mock(EmailServerConfiguration.class);
            when(smtp.getSmtpServerSenderAddress()).thenReturn(SENDER_TEST_EMAIL);
        }

        @Override
        protected BaseOBObject resolveRecord(Tab tab, String recordId) {
            return dataRecord;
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
            Files.write(target.toPath(), SAMPLE_PDF_CONTENT.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            if (failGeneration) {
                throw new OBException(SIMULATED_REPORT_FAILURE);
            }
        }
        @Override
        protected void sendEmail(Map<String, String> params, List<String> recordAttachmentIds,
                List<File> tempFiles, EmailServerConfiguration emailConfig) {
            sendCalls++;
            sentFiles.addAll(tempFiles);
        }

        JSONObject run(Tab tab) throws Exception {
            when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn(SAMPLE_RECORD_ID);
            when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn(SAMPLE_TAB_ID);
            when(mockRequest.getParameter(PARAM_TO)).thenReturn(DEST_EMAIL);
            when(mockRequest.getParameter(PARAM_SUBJECT)).thenReturn(SAMPLE_SUBJECT);
            when(mockRequest.getContentType()).thenReturn("application/x-www-form-urlencoded");
            try (org.mockito.MockedStatic<OBDal> obdal = mockStatic(OBDal.class)) {
                OBDal mockDal = mock(OBDal.class);
                obdal.when(OBDal::getInstance).thenReturn(mockDal);
                when(mockDal.get(Tab.class, SAMPLE_TAB_ID)).thenReturn(tab);
                process();
            }
            return parseJsonResponse(responseWriter.toString());
        }
    }

    private BaseOBObject mockInvoiceRecord(String docStatus) {
        BaseOBObject dataRecord = mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO);
        when(dataRecord.get(PROP_ORGANIZATION)).thenReturn(mock(Organization.class));
        when(dataRecord.get("documentStatus")).thenReturn(docStatus);
        return dataRecord;
    }

    @Test
    public void testProcess_draftDocument_failsWithoutGeneratingOrSending() throws Exception {
        ProcessProbe probe = new ProcessProbe(mockInvoiceRecord("DR"));

        JSONObject json = probe.run(mockTabForTable(TABLE_INVOICE, TABLE_NAME_INVOICE));

        assertFalse(json.getBoolean(KEY_SUCCESS));
        assertEquals("Only completed or closed documents can be sent via email.", json.getString(KEY_MESSAGE));
        assertEquals("No report should be generated", 0, probe.generationCalls);
        assertEquals("No email should be sent", 0, probe.sendCalls);
    }

    @Test
    public void testProcess_closedDocument_isAllowed() throws Exception {
        ProcessProbe probe = new ProcessProbe(mockInvoiceRecord("CL"));

        JSONObject json = probe.run(mockTabForTable(TABLE_INVOICE, TABLE_NAME_INVOICE));

        assertTrue(json.getBoolean(KEY_SUCCESS));
        assertEquals(1, probe.sendCalls);
    }

    @Test
    public void testProcess_accessDenied_failsWithoutGeneratingOrSending() throws Exception {
        ProcessProbe probe = new ProcessProbe(mockInvoiceRecord("CO"));
        probe.readable = false;

        JSONObject json = probe.run(mockTabForTable(TABLE_INVOICE, TABLE_NAME_INVOICE));

        assertFalse(json.getBoolean(KEY_SUCCESS));
        assertEquals("You are not authorized to access this record.", json.getString(KEY_MESSAGE));
        assertEquals(0, probe.generationCalls);
        assertEquals(0, probe.sendCalls);
    }

    @Test
    public void testProcess_reportGenerationFails_failsWithoutSendingAndCleansUp() throws Exception {
        ProcessProbe probe = new ProcessProbe(mockInvoiceRecord("CO"));
        probe.failGeneration = true;

        JSONObject json = probe.run(mockTabForTable(TABLE_INVOICE, TABLE_NAME_INVOICE));

        assertFalse("A failed report must fail the request", json.getBoolean(KEY_SUCCESS));
        assertTrue("The reason should reach the user: " + json.getString(KEY_MESSAGE),
                json.getString(KEY_MESSAGE).contains(SIMULATED_REPORT_FAILURE));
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
        BaseOBObject dataRecord = mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO);
        when(dataRecord.getEntity()).thenReturn(mock(Entity.class));

        assertFalse("An entity the role cannot read must be denied, even in admin mode",
                emailSendService.isReadableByCurrentUser(dataRecord));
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
        BaseOBObject dataRecord = mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO);
        assertEquals(DocumentType.SALESINVOICE,
                emailSendService.resolveReportDocumentType(mockTabForTable(TABLE_INVOICE, TABLE_NAME_INVOICE), dataRecord));
        assertEquals(DocumentType.SHIPMENT,
                emailSendService.resolveReportDocumentType(mockTabForTable("M_InOut", "Shipment"), dataRecord));
        assertEquals(DocumentType.PAYMENT,
                emailSendService.resolveReportDocumentType(mockTabForTable("FIN_Payment", "Payment"), dataRecord));
        assertEquals(DocumentType.SALESORDER,
                emailSendService.resolveReportDocumentType(mockTabForTable(TABLE_ORDER, "Order"), dataRecord));
    }

    @Test
    public void testResolveReportDocumentType_quotationOrder_returnsQuotation() {
        org.openbravo.model.common.enterprise.DocumentType transactionDoc =
                mock(org.openbravo.model.common.enterprise.DocumentType.class);
        when(transactionDoc.getSOSubType()).thenReturn("OB");
        BaseOBObject dataRecord = mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO);
        when(dataRecord.get("transactionDocument")).thenReturn(transactionDoc);

        assertEquals(DocumentType.QUOTATION,
                emailSendService.resolveReportDocumentType(mockTabForTable(TABLE_ORDER, "Order"), dataRecord));
    }

    @Test
    public void testResolveReportDocumentType_noTableOrUnknown_returnsNull() {
        Tab noTable = mock(Tab.class);
        when(noTable.getTable()).thenReturn(null);
        BaseOBObject dataRecord = mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO);

        assertNull(emailSendService.resolveReportDocumentType(noTable, dataRecord));
        assertNull(emailSendService.resolveReportDocumentType(mockTabForTable("AD_User", "User"), dataRecord));
    }

    /**
     * Full {@code process()} run: the generated report must reach {@code sendEmail} among the
     * files to attach, even though the request is urlencoded (no temp dir created up front), and
     * be removed afterwards.
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    @Test
    public void testProcess_urlencodedRequest_attachesGeneratedReportAndCleansUp() throws Exception {
        when(mockRequest.getParameter(PARAM_RECORD_ID)).thenReturn(SAMPLE_RECORD_ID);
        when(mockRequest.getParameter(PARAM_TAB_ID)).thenReturn(SAMPLE_TAB_ID);
        when(mockRequest.getParameter(PARAM_TO)).thenReturn(DEST_EMAIL);
        when(mockRequest.getParameter(PARAM_SUBJECT)).thenReturn(SAMPLE_SUBJECT);
        when(mockRequest.getContentType()).thenReturn("application/x-www-form-urlencoded");

        Tab mockTab = mockTabForTable(TABLE_INVOICE, TABLE_NAME_INVOICE);
        BaseOBObject mockRecord = mockRecordWithDocumentNo(SAMPLE_DOCUMENT_NO);
        when(mockRecord.get(PROP_ORGANIZATION)).thenReturn(mock(Organization.class));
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
                Files.write(target.toPath(), SAMPLE_PDF_CONTENT.getBytes(java.nio.charset.StandardCharsets.UTF_8));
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
            when(mockDal.get(Tab.class, SAMPLE_TAB_ID)).thenReturn(mockTab);

            testService.process();
        }

        assertTrue("Success should be true", parseJsonResponse(responseWriter.toString()).getBoolean(KEY_SUCCESS));
        assertEquals("Only the generated report should be attached", 1, sentWith.size());
        assertEquals(EXPECTED_REPORT_NAME, sentWith.get(0).getName());
        assertFalse("The report should be cleaned up", sentWith.get(0).exists());
        assertFalse("The temp dir should be cleaned up", sentWith.get(0).getParentFile().exists());
    }
}
