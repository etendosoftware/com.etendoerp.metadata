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

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.apache.http.entity.ContentType;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.codehaus.jettison.json.JSONObject;

import com.etendoerp.metadata.cache.HttpCacheSupport;
import com.etendoerp.metadata.utils.Constants;

/** Base class for all metadata endpoint services. */
public abstract class MetadataService {
    private static final ThreadLocal<HttpServletRequest> requestThreadLocal = new ThreadLocal<>();
    private static final ThreadLocal<HttpServletResponse> responseThreadLocal = new ThreadLocal<>();
    protected final Logger logger = LogManager.getLogger(this.getClass());

    /**
     * Creates a new MetadataService binding the given request and response to the current thread.
     *
     * @param request  the HTTP request
     * @param response the HTTP response
     */
    protected MetadataService(HttpServletRequest request, HttpServletResponse response) {
        requestThreadLocal.set(request);
        responseThreadLocal.set(response);
    }

    /** Removes the request and response references from the current thread. */
    public static void clear() {
        requestThreadLocal.remove();
        responseThreadLocal.remove();
    }

    protected HttpServletRequest getRequest() {
        return requestThreadLocal.get();
    }

    protected HttpServletResponse getResponse() {
        return responseThreadLocal.get();
    }

    protected void write(JSONObject data) throws IOException {
        write(data.toString());
    }

    /**
     * Writes the response with an ETag computed from the body. On GET/HEAD requests whose
     * {@code If-None-Match} matches, answers {@code 304 Not Modified} without a body, so the client
     * reuses its cached copy. Other methods are written as usual, without caching headers.
     *
     * @param data the response payload
     * @throws IOException if writing to the response stream fails
     */
    protected void writeWithETag(JSONObject data) throws IOException {
        String body = data.toString();
        HttpServletRequest request = getRequest();

        if (!HttpCacheSupport.isConditionalMethod(request)) {
            write(body);

            return;
        }

        String etag = HttpCacheSupport.computeBodyETag(body);

        if (etag != null) {
            HttpServletResponse response = getResponse();
            response.setHeader(Constants.CACHE_CONTROL_HEADER, Constants.CACHE_CONTROL_PRIVATE_NO_CACHE);
            response.setHeader(Constants.ETAG_HEADER, etag);

            if (HttpCacheSupport.matches(request.getHeader(Constants.IF_NONE_MATCH_HEADER), etag)) {
                HttpCacheSupport.sendNotModified(response);

                return;
            }
        }

        write(body);
    }

    private void write(String body) throws IOException {
        HttpServletResponse response = getResponse();
        response.setContentType(ContentType.APPLICATION_JSON.getMimeType());
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());

        try (Writer writer = response.getWriter()) {
            writer.write(body);
        } catch (IOException e) {
            logger.warn(e.getMessage(), e);

            throw e;
        }
    }

    /**
     * Main processing method to be implemented by subclasses.
     *
     * @throws IOException      if an I/O error occurs
     * @throws ServletException if a servlet-specific error occurs
     */
    public abstract void process() throws IOException, ServletException;
}
