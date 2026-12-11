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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

import org.codehaus.jettison.json.JSONArray;
import org.codehaus.jettison.json.JSONObject;
import org.openbravo.base.exception.OBSecurityException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.openbravo.dal.service.OBCriteria;
import org.openbravo.dal.service.Restrictions;
import org.openbravo.model.ad.access.Role;
import org.openbravo.model.ad.access.WindowAccess;
import org.openbravo.model.ad.ui.Process;
import org.openbravo.model.ad.ui.ProcessRequest;
import org.openbravo.model.ad.ui.ProcessRun;

import com.etendoerp.metadata.exceptions.ForbiddenException;
import com.etendoerp.metadata.exceptions.MethodNotAllowedException;
import com.etendoerp.metadata.exceptions.NotFoundException;
import com.etendoerp.metadata.exceptions.UnprocessableContentException;
import com.etendoerp.metadata.service.ProcessMonitorService.MonitorStatus;

/**
 * Unit tests for {@link ProcessMonitorService}: parameter parsing, status mapping, access control
 * and the list / detail responses built from AD_Process_Run.
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ProcessMonitorServiceTest extends AbstractMockedContextTest {

    private static final String RUN_ID = "RUN1";
    private static final long UPDATED = 1_700_000_000_000L;
    private static final String PATH = "/process-monitor";
    private static final String SLASH = String.valueOf(PATH.charAt(0));
    private static final String PATH_RUN = PATH + SLASH + RUN_ID;
    private static final String PATH_RUN_TRAILING = PATH_RUN + SLASH;
    private static final String STATUS = "status";
    private static final String BACKGROUND = "background";
    private static final String SINCE = "since";
    private static final String EXECUTIONS = "executions";
    private static final String PROCESS_ID = "processId";
    private static final String PROCESS_NAME = "processName";
    private static final String ALERT_CHECK_PROCESS = "Alert Check Process";
    private static final String BOOM = "java.lang.IllegalStateException: boom";
    private static final String P_BACKGROUND = "p." + Process.PROPERTY_BACKGROUND;

    @Mock private Role role;

    @BeforeEach
    void setUp() {
        lenient().when(obContext.getRole()).thenReturn(role);
        lenient().when(request.getMethod()).thenReturn("GET");
    }

    @ParameterizedTest
    @CsvSource({"PRC,RUNNING", "SUC,COMPLETED", "ERR,FAILED", "KIL,OTHER", "MIS,OTHER", "SCH,OTHER"})
    void mapsStatusCodes(String code, MonitorStatus expected) {
        assertEquals(expected, MonitorStatus.fromCode(code));
    }

    @Test
    void mapsNullStatusToOther() {
        assertEquals(MonitorStatus.OTHER, MonitorStatus.fromCode(null));
    }

    @Test
    void parsesStatusFilter() {
        assertTrue(ProcessMonitorService.parseStatuses(null).isEmpty());
        assertTrue(ProcessMonitorService.parseStatuses(" ").isEmpty());
        Set<MonitorStatus> set = ProcessMonitorService.parseStatuses("failed, Running");
        assertEquals(Set.of(MonitorStatus.FAILED, MonitorStatus.RUNNING), set);
        assertThrows(UnprocessableContentException.class, () -> ProcessMonitorService.parseStatuses("bogus"));
    }

    @Test
    void parsesSinceAsMillisOrIso() {
        assertNull(ProcessMonitorService.parseSince(null));
        assertEquals(1000L, ProcessMonitorService.parseSince("1000").getTime());
        assertEquals(0L, ProcessMonitorService.parseSince("1970-01-01T00:00:00Z").getTime());
        assertThrows(UnprocessableContentException.class, () -> ProcessMonitorService.parseSince("yesterday"));
    }

    @Test
    void clampsLimit() {
        assertEquals(ProcessMonitorService.DEFAULT_LIMIT, ProcessMonitorService.parseLimit(null));
        assertEquals(1, ProcessMonitorService.parseLimit("0"));
        assertEquals(ProcessMonitorService.MAX_LIMIT, ProcessMonitorService.parseLimit("9999"));
        assertEquals(10, ProcessMonitorService.parseLimit("10"));
        assertThrows(UnprocessableContentException.class, () -> ProcessMonitorService.parseLimit("x"));
    }

    @Test
    void extractsRunId() {
        assertNull(ProcessMonitorService.extractRunId(null));
        assertNull(ProcessMonitorService.extractRunId(PATH));
        assertEquals(RUN_ID, ProcessMonitorService.extractRunId(PATH_RUN));
        assertEquals(RUN_ID, ProcessMonitorService.extractRunId(PATH_RUN_TRAILING));
    }

    @Test
    void rejectsNonGetMethods() throws Exception {
        when(request.getMethod()).thenReturn("POST");
        runWithMockedContext(() -> assertThrows(MethodNotAllowedException.class,
                () -> new ProcessMonitorService(request, response).process()));
    }

    @Test
    void rejectsRolesWithoutWindowAccess() throws Exception {
        runWithMockedContext(() -> {
            stubCriteria(WindowAccess.class, Collections.emptyList());
            assertThrows(ForbiddenException.class, () -> new ProcessMonitorService(request, response).process());
        });
    }

    @Test
    void listsExecutionsWithCursor() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH);
        runWithMockedContext(() -> {
            stubCriteria(WindowAccess.class, List.of(mock(WindowAccess.class)));
            stubCriteria(ProcessRun.class, Arrays.asList(run("A", "ERR", UPDATED + 5), run("B", "PRC", UPDATED)));

            new ProcessMonitorService(request, response).process();

            JSONObject body = new JSONObject(responseCapture.toString());
            JSONArray executions = body.getJSONArray(EXECUTIONS);
            assertEquals(2, executions.length());
            assertEquals("FAILED", executions.getJSONObject(0).getString(STATUS));
            assertTrue(executions.getJSONObject(0).getBoolean("finished"));
            assertEquals("RUNNING", executions.getJSONObject(1).getString(STATUS));
            assertFalse(executions.getJSONObject(1).getBoolean("finished"));
            assertEquals(ALERT_CHECK_PROCESS, executions.getJSONObject(0).getString(PROCESS_NAME));
            assertEquals(UPDATED + 5, body.getLong("cursor"));
            assertFalse(body.getBoolean("hasMore"));
        });
    }

    @Test
    void keepsCursorWhenNothingChanged() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH);
        when(request.getParameter(SINCE)).thenReturn(String.valueOf(UPDATED));
        runWithMockedContext(() -> {
            stubCriteria(WindowAccess.class, List.of(mock(WindowAccess.class)));
            stubCriteria(ProcessRun.class, Collections.emptyList());

            new ProcessMonitorService(request, response).process();

            JSONObject body = new JSONObject(responseCapture.toString());
            assertEquals(0, body.getJSONArray(EXECUTIONS).length());
            assertEquals(UPDATED, body.getLong("cursor"));
        });
    }

    @Test
    void flagsHasMoreWhenLimitExceeded() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH);
        when(request.getParameter("limit")).thenReturn("1");
        runWithMockedContext(() -> {
            stubCriteria(WindowAccess.class, List.of(mock(WindowAccess.class)));
            stubCriteria(ProcessRun.class, Arrays.asList(run("A", "SUC", UPDATED + 1), run("B", "SUC", UPDATED)));

            new ProcessMonitorService(request, response).process();

            JSONObject body = new JSONObject(responseCapture.toString());
            assertEquals(1, body.getJSONArray(EXECUTIONS).length());
            assertTrue(body.getBoolean("hasMore"));
        });
    }

    @Test
    void detailExposesLogAsErrorMessageForFailedRuns() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH_RUN);
        runWithMockedContext(() -> {
            stubCriteria(WindowAccess.class, List.of(mock(WindowAccess.class)));
            ProcessRun run = run(RUN_ID, "ERR", UPDATED);
            when(run.getLog()).thenReturn(BOOM);
            OBCriteria<ProcessRun> c = stubCriteria(ProcessRun.class, Collections.emptyList());
            when(c.uniqueResult()).thenReturn(run);

            new ProcessMonitorService(request, response).process();

            JSONObject body = new JSONObject(responseCapture.toString());
            assertEquals("FAILED", body.getString(STATUS));
            assertEquals(BOOM, body.getString("errorMessage"));
            assertEquals(BOOM, body.getString("log"));
        });
    }

    @Test
    void detailOfUnknownRunIsNotFound() throws Exception {
        when(request.getPathInfo()).thenReturn("/process-monitor/NOPE");
        runWithMockedContext(() -> {
            stubCriteria(WindowAccess.class, List.of(mock(WindowAccess.class)));
            OBCriteria<ProcessRun> c = stubCriteria(ProcessRun.class, Collections.emptyList());
            when(c.uniqueResult()).thenReturn(null);
            assertThrows(NotFoundException.class, () -> new ProcessMonitorService(request, response).process());
        });
    }

    /** Stubs OBDal.getReadOnlyInstance() so createCriteria(type) returns a self-returning criteria listing rows. */
    private <T extends org.openbravo.base.structure.BaseOBObject> OBCriteria<T> stubCriteria(Class<T> type,
            List<T> rows) {
        @SuppressWarnings("unchecked")
        OBCriteria<T> criteria = mock(OBCriteria.class, Mockito.RETURNS_SELF);
        when(criteria.list()).thenReturn(rows);
        when(obDal.createCriteria(type)).thenReturn(criteria);
        dalStatic.when(org.openbravo.dal.service.OBDal::getReadOnlyInstance).thenReturn(obDal);
        return criteria;
    }

    /** Runs process() for a list call and returns the criteria used for the runs. */
    private OBCriteria<ProcessRun> runList(List<ProcessRun> rows, int runningCount) throws Exception {
        stubCriteria(WindowAccess.class, List.of(mock(WindowAccess.class)));
        OBCriteria<ProcessRun> criteria = stubCriteria(ProcessRun.class, rows);
        when(criteria.count()).thenReturn(runningCount);
        new ProcessMonitorService(request, response).process();
        return criteria;
    }

    /**
     * Runs a list call while spying on the {@link Restrictions} factory, so tests can verify which
     * restrictions were built (the DAL restrictions are JPA predicates without a readable toString).
     */
    private OBCriteria<ProcessRun> runListSpyingRestrictions(int runningCount,
            RestrictionsVerification verification) throws Exception {
        try (MockedStatic<Restrictions> restrictions = mockStatic(Restrictions.class, CALLS_REAL_METHODS)) {
            OBCriteria<ProcessRun> criteria = runList(Collections.emptyList(), runningCount);
            verify(criteria, atLeastOnce()).add(any());
            verification.verify(restrictions);
            return criteria;
        }
    }

    @FunctionalInterface
    private interface RestrictionsVerification {
        void verify(MockedStatic<Restrictions> restrictions);
    }

    private static Collection<?> emptyCollection() {
        return argThat(Collection::isEmpty);
    }

    @Test
    void listAppliesBackgroundFilterOrderAndLimit() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH);
        runWithMockedContext(() -> {
            OBCriteria<ProcessRun> c = runListSpyingRestrictions(7, r -> {
                r.verify(() -> Restrictions.eq(P_BACKGROUND, true), atLeastOnce());
                r.verify(() -> Restrictions.gt(eq(ProcessRun.PROPERTY_UPDATED), any()), never());
            });
            InOrder orders = inOrder(c);
            orders.verify(c).addOrderBy(ProcessRun.PROPERTY_UPDATED, false);
            orders.verify(c).addOrderBy(ProcessRun.PROPERTY_ID, false);
            verify(c).setMaxResults(ProcessMonitorService.DEFAULT_LIMIT + 1);
            assertEquals(7, new JSONObject(responseCapture.toString()).getInt("runningCount"));
        });
    }

    @Test
    void deltaUsesStrictSinceAndAscendingOrder() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH);
        when(request.getParameter(SINCE)).thenReturn("1000");
        when(request.getParameter("limit")).thenReturn("5");
        runWithMockedContext(() -> {
            OBCriteria<ProcessRun> c = runListSpyingRestrictions(0,
                    r -> r.verify(() -> Restrictions.gt(eq(ProcessRun.PROPERTY_UPDATED), any()), atLeastOnce()));
            InOrder orders = inOrder(c);
            orders.verify(c).addOrderBy(ProcessRun.PROPERTY_UPDATED, true);
            orders.verify(c).addOrderBy(ProcessRun.PROPERTY_ID, true);
            verify(c).setMaxResults(6);
        });
    }

    @Test
    void backgroundFalseSkipsBackgroundFilterAndProcessIdFilters() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH);
        when(request.getParameter(BACKGROUND)).thenReturn("false");
        when(request.getParameter(PROCESS_ID)).thenReturn("PID9");
        runWithMockedContext(() -> {
            runListSpyingRestrictions(0, r -> {
                r.verify(() -> Restrictions.eq(eq(P_BACKGROUND), any()), never());
                r.verify(() -> Restrictions.eq("p.id", "PID9"), atLeastOnce());
            });
        });
    }

    @Test
    void backgroundFalseWithoutProcessIdHasNoJoin() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH);
        when(request.getParameter(BACKGROUND)).thenReturn("false");
        runWithMockedContext(() -> {
            OBCriteria<ProcessRun> c = runList(Collections.emptyList(), 0);
            verify(c, never()).createAlias(anyString(), anyString());
        });
    }

    @Test
    void statusFilterRestrictsCodes() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH);
        when(request.getParameter(STATUS)).thenReturn("failed");
        runWithMockedContext(() -> {
            runListSpyingRestrictions(0, r -> r.verify(
                    () -> Restrictions.in(eq(ProcessRun.PROPERTY_STATUS), eq(List.of("ERR"))), atLeastOnce()));
        });
    }

    @Test
    void otherAloneDoesNotEmitEmptyInAndMatchesNull() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH);
        when(request.getParameter(STATUS)).thenReturn("OTHER");
        runWithMockedContext(() -> {
            runListSpyingRestrictions(0, r -> {
                r.verify(() -> Restrictions.in(eq(ProcessRun.PROPERTY_STATUS), emptyCollection()), never());
                r.verify(() -> Restrictions.isNull(ProcessRun.PROPERTY_STATUS), atLeastOnce());
                r.verify(() -> Restrictions.in(eq(ProcessRun.PROPERTY_STATUS),
                        eq(ProcessMonitorService.KNOWN_CODES)), atLeastOnce());
                r.verify(() -> Restrictions.not(any()), atLeastOnce());
            });
        });
    }

    @Test
    void otherCombinedWithRunningKeepsBoth() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH);
        when(request.getParameter(STATUS)).thenReturn("RUNNING,OTHER");
        runWithMockedContext(() -> {
            runListSpyingRestrictions(0, r -> {
                r.verify(() -> Restrictions.in(eq(ProcessRun.PROPERTY_STATUS), eq(List.of("PRC"))), atLeastOnce());
                r.verify(() -> Restrictions.isNull(ProcessRun.PROPERTY_STATUS), atLeastOnce());
            });
        });
    }

    @Test
    void invalidSinceThroughProcessIsUnprocessable() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH);
        when(request.getParameter(SINCE)).thenReturn("yesterday");
        runWithMockedContext(() -> {
            stubCriteria(WindowAccess.class, List.of(mock(WindowAccess.class)));
            assertThrows(UnprocessableContentException.class,
                    () -> new ProcessMonitorService(request, response).process());
        });
    }

    /**
     * A role that can open the Process Monitor window can read an AD_Process only through its id and identifier: its
     * name and background flag are refused to it. The monitor must still show them (ETC-59), reading the process in
     * admin mode, and must leave that mode afterwards.
     */
    @Test
    void showsTheProcessToARoleThatCanOnlyReadItsIdentifier() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH);
        runWithMockedContext(() -> {
            AtomicBoolean adminMode = new AtomicBoolean(false);
            contextStatic.when(() -> org.openbravo.dal.core.OBContext.setAdminMode(anyBoolean()))
                    .thenAnswer(invocation -> {
                        adminMode.set(true);
                        return null;
                    });
            contextStatic.when(org.openbravo.dal.core.OBContext::restorePreviousMode).thenAnswer(invocation -> {
                adminMode.set(false);
                return null;
            });
            ProcessRun restricted = run("A", "SUC", UPDATED);
            Process process = restricted.getProcessRequest().getProcess();
            when(process.getName()).thenAnswer(invocation -> readableOnlyInAdminMode(adminMode, ALERT_CHECK_PROCESS));
            when(process.isBackground()).thenAnswer(invocation -> readableOnlyInAdminMode(adminMode, Boolean.TRUE));
            stubCriteria(WindowAccess.class, List.of(mock(WindowAccess.class)));
            stubCriteria(ProcessRun.class, List.of(restricted));

            new ProcessMonitorService(request, response).process();

            JSONObject execution = new JSONObject(responseCapture.toString()).getJSONArray(EXECUTIONS).getJSONObject(0);
            assertEquals(ALERT_CHECK_PROCESS, execution.getString(PROCESS_NAME));
            assertTrue(execution.getBoolean(BACKGROUND));
            assertEquals("P1", execution.getString(PROCESS_ID));
            assertFalse(adminMode.get(), "the admin mode was left on");
        });
    }

    @Test
    void leavesTheAdminModeWhenTheProcessCannotBeRead() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH);
        runWithMockedContext(() -> {
            ProcessRun broken = run("A", "SUC", UPDATED);
            when(broken.getProcessRequest().getProcess().getName()).thenThrow(new IllegalStateException("boom"));
            stubCriteria(WindowAccess.class, List.of(mock(WindowAccess.class)));
            stubCriteria(ProcessRun.class, List.of(broken));

            assertThrows(com.etendoerp.metadata.exceptions.InternalServerException.class,
                    () -> new ProcessMonitorService(request, response).process());

            // The window access check and the read of the process each set the admin mode and each leave it
            contextStatic.verify(() -> org.openbravo.dal.core.OBContext.setAdminMode(anyBoolean()), times(2));
            contextStatic.verify(org.openbravo.dal.core.OBContext::restorePreviousMode, times(2));
        });
    }

    @Test
    void anExecutionWithoutProcessIsNotABackgroundProcess() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH);
        runWithMockedContext(() -> {
            ProcessRun orphan = run("A", "SUC", UPDATED);
            when(orphan.getProcessRequest().getProcess()).thenReturn(null);
            stubCriteria(WindowAccess.class, List.of(mock(WindowAccess.class)));
            stubCriteria(ProcessRun.class, List.of(orphan));

            new ProcessMonitorService(request, response).process();

            JSONObject execution = new JSONObject(responseCapture.toString()).getJSONArray(EXECUTIONS).getJSONObject(0);
            assertTrue(execution.isNull(PROCESS_NAME));
            assertFalse(execution.getBoolean(BACKGROUND));
        });
    }

    private static <T> T readableOnlyInAdminMode(AtomicBoolean adminMode, T value) {
        if (!adminMode.get()) {
            throw new OBSecurityException("Entity ADProcess is not directly readable");
        }
        return value;
    }

    @Test
    void roleMissingIsForbidden() throws Exception {
        when(obContext.getRole()).thenReturn(null);
        runWithMockedContext(() -> assertThrows(ForbiddenException.class,
                () -> new ProcessMonitorService(request, response).process()));
    }

    @Test
    void entityAccessDeniedIsForbidden() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH);
        runWithMockedContext(() -> {
            OBCriteria<WindowAccess> c = stubCriteria(WindowAccess.class, List.of(mock(WindowAccess.class)));
            OBCriteria<ProcessRun> runs = stubCriteria(ProcessRun.class, Collections.emptyList());
            when(runs.list()).thenThrow(new OBSecurityException("no read access"));
            assertThrows(ForbiddenException.class, () -> new ProcessMonitorService(request, response).process());
        });
    }

    @Test
    void trailingSlashListPathIsTheList() throws Exception {
        when(request.getPathInfo()).thenReturn("/com.etendoerp.metadata.meta/process-monitor/");
        assertNull(ProcessMonitorService.extractRunId("/com.etendoerp.metadata.meta/process-monitor/"));
        assertEquals(RUN_ID,
                ProcessMonitorService.extractRunId("/com.etendoerp.metadata.meta/process-monitor/RUN1"));
        runWithMockedContext(() -> {
            stubCriteria(WindowAccess.class, List.of(mock(WindowAccess.class)));
            stubCriteria(ProcessRun.class, Collections.emptyList());
            new ProcessMonitorService(request, response).process();
            assertTrue(new JSONObject(responseCapture.toString()).has(EXECUTIONS));
        });
    }

    @Test
    void nullProcessRequestAndCompletedDetail() throws Exception {
        when(request.getPathInfo()).thenReturn(PATH_RUN);
        runWithMockedContext(() -> {
            stubCriteria(WindowAccess.class, List.of(mock(WindowAccess.class)));
            ProcessRun run = run(RUN_ID, "SUC", UPDATED);
            when(run.getProcessRequest()).thenReturn(null);
            when(run.getLog()).thenReturn("done");
            OBCriteria<ProcessRun> c = stubCriteria(ProcessRun.class, Collections.emptyList());
            when(c.uniqueResult()).thenReturn(run);

            new ProcessMonitorService(request, response).process();

            JSONObject body = new JSONObject(responseCapture.toString());
            assertEquals("COMPLETED", body.getString(STATUS));
            assertTrue(body.isNull("errorMessage"));
            assertTrue(body.isNull(PROCESS_ID));
            assertFalse(body.has("request"));
            assertEquals("done", body.getString("log"));
        });
    }

    private static ProcessRun run(String id, String status, long updated) {
        ProcessRun run = mock(ProcessRun.class);
        ProcessRequest req = mock(ProcessRequest.class);
        Process process = mock(Process.class);
        when(process.getId()).thenReturn("P1");
        when(process.getName()).thenReturn(ALERT_CHECK_PROCESS);
        when(process.isBackground()).thenReturn(true);
        when(req.getId()).thenReturn("REQ1");
        when(req.getProcess()).thenReturn(process);
        when(run.getId()).thenReturn(id);
        when(run.getStatus()).thenReturn(status);
        when(run.getProcessRequest()).thenReturn(req);
        when(run.getStartTime()).thenReturn(new Date(updated - 1000));
        when(run.getEndTime()).thenReturn("PRC".equals(status) ? null : new Date(updated));
        when(run.getUpdated()).thenReturn(new Date(updated));
        return run;
    }
}
