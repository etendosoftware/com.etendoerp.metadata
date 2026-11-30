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

package com.etendoerp.metadata.http;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.openbravo.dal.core.OBContext;
import org.openbravo.service.web.WebService;

import com.etendoerp.metadata.auth.TokenRevocationStore;
import com.etendoerp.metadata.service.ServiceFactory;
import com.etendoerp.metadata.utils.Constants;
import com.etendoerp.metadata.utils.PasswordExpirationUtils;
import com.etendoerp.metadata.utils.Utils;

/**
 * Abstract base class that provides common HTTP method implementations
 * for WebService implementations. All HTTP methods delegate to the
 * abstract {@link #process(HttpServletRequest, HttpServletResponse)} method.
 *
 * <p>This class eliminates code duplication across different servlet implementations
 * by providing a single point of delegation for all HTTP verbs.</p>
 *
 * <p>Every verb goes through {@link #dispatch(HttpServletRequest, HttpServletResponse)}, which first
 * rejects the request outright if the caller's token was revoked (e.g. via {@code /logout}), then
 * rejects it when the caller's password has expired. This mirrors Etendo Classic, where a
 * user with an expired password never gets a usable session until the password is updated.</p>
 *
 * <p><b>Revocation only covers this module.</b> The check queries {@link TokenRevocationStore},
 * which only ever contains hashes of tokens revoked via this module's own {@code /logout}. A
 * token accepted here but never revoked through this module's own {@code /logout} — because the
 * client simply hasn't logged out yet, or logged out via a path outside this module — is
 * unaffected either way; other {@code /sws/*} services outside this module never consult this
 * table at all, so a revoked token still works against them.</p>
 */
public abstract class BaseWebService implements WebService {

    /**
     * Abstract method that subclasses must implement to handle the actual
     * request processing logic.
     *
     * @param request  the HTTP request
     * @param response the HTTP response
     * @throws Exception if an error occurs during processing
     */
    protected abstract void process(HttpServletRequest request, HttpServletResponse response) throws Exception;

    /**
     * Handles HTTP GET requests by delegating to the process method.
     *
     * @throws Exception if the request processing fails
     */
    @Override
    public void doGet(String path, HttpServletRequest request, HttpServletResponse response)
            throws Exception {
        dispatch(request, response);
    }

    /**
     * Handles HTTP POST requests by delegating to the process method.
     *
     * @throws Exception if the request processing fails
     */
    @Override
    public void doPost(String path, HttpServletRequest request, HttpServletResponse response)
            throws Exception {
        dispatch(request, response);
    }

    /**
     * Handles HTTP DELETE requests by delegating to the process method.
     *
     * @throws Exception if the request processing fails
     */
    @Override
    public void doDelete(String path, HttpServletRequest request, HttpServletResponse response)
            throws Exception {
        dispatch(request, response);
    }

    /**
     * Handles HTTP PUT requests by delegating to the process method.
     *
     * @throws Exception if the request processing fails
     */
    @Override
    public void doPut(String path, HttpServletRequest request, HttpServletResponse response)
            throws Exception {
        dispatch(request, response);
    }

    /**
     * Handles HTTP PATCH requests by delegating to the process method.
     *
     * @throws Exception if the request processing fails
     */
    public void doPatch(String path, HttpServletRequest request, HttpServletResponse response)
            throws Exception {
        dispatch(request, response);
    }

    /**
     * Applies the revoked-token guard, then the expired-password guard, and finally runs the
     * actual request processing.
     *
     * @param request  the HTTP request
     * @param response the HTTP response
     * @throws Exception if the request processing fails
     */
    private void dispatch(HttpServletRequest request, HttpServletResponse response) throws Exception {
        String rejection = resolveRejection(request);
        if (rejection != null) {
            Utils.writeJsonErrorResponse(response, HttpServletResponse.SC_UNAUTHORIZED, rejection);
            return;
        }
        process(request, response);
    }

    /**
     * Resolves why the request must be rejected with a 401, if it must. Both guards write the 401
     * themselves instead of throwing: an exception thrown before {@link #process} never reaches this
     * module's own exception-to-status mapping, and the Secure Web Services servlet turns it into a
     * 500 (see the design spec, "Why not throw UnauthorizedException"). A 500 would not tell the new
     * UI that the session can no longer be used.
     *
     * @param request the HTTP request
     * @return the error to answer with, or {@code null} when the request can be processed
     */
    private String resolveRejection(HttpServletRequest request) {
        if (isTokenRevoked(request)) {
            return Constants.TOKEN_REVOKED_ERROR;
        }
        if (isPasswordExpired(request)) {
            return Constants.PASSWORD_EXPIRED_ERROR;
        }
        return null;
    }

    /**
     * Checks the caller's raw token hash against {@link TokenRevocationStore}.
     * <p>
     * No JWT decode/verify happens here - that already happened upstream in
     * {@code SecureWebServiceServlet} before this request ever reached this class. Only the raw
     * token string is needed, to hash and look up.
     *
     * @param request the HTTP request
     * @return {@code true} if the request's token is revoked
     */
    private boolean isTokenRevoked(HttpServletRequest request) {
        String rawToken = com.etendoerp.metadata.auth.Utils.extractBearerToken(request);
        return TokenRevocationStore.isRevoked(rawToken);
    }

    /**
     * Tells whether the authenticated user must change an expired password before using this
     * request, which is never the case for the bootstrap endpoints the client needs to render the
     * mandatory password-change screen (see {@link Constants#PASSWORD_EXPIRED_ALLOWED_PATHS}).
     *
     * @param request the HTTP request being served
     * @return {@code true} if the password is expired and the path is not allowed
     */
    private boolean isPasswordExpired(HttpServletRequest request) {
        if (Constants.PASSWORD_EXPIRED_ALLOWED_PATHS.contains(ServiceFactory.normalizePath(request))) {
            return false;
        }

        OBContext context = OBContext.getOBContext();
        return context != null && PasswordExpirationUtils.isExpired(context.getUser());
    }
}