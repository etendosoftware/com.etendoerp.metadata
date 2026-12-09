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

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

import javax.servlet.ServletContext;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.apache.commons.io.IOUtils;
import org.codehaus.jettison.json.JSONArray;
import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.openbravo.client.kernel.KernelUtils;
import org.openbravo.dal.core.OBContext;
import org.openbravo.model.ad.module.Module;

import com.etendoerp.metadata.cache.HttpCacheSupport;
import com.etendoerp.metadata.exceptions.InternalServerException;
import com.etendoerp.metadata.exceptions.MethodNotAllowedException;
import com.etendoerp.metadata.utils.Constants;

/**
 * Serves the New UI extension scripts that each module delivers in its own {@code web} folder.
 *
 * <p>A module opts in with {@code web/<javaPackage>/newui/manifest.json}:
 * <pre>{"apiVersion": 1, "files": ["my-process.js"], "styles": ["my-process.css"]}</pre>
 * The listed files live next to the manifest: {@code files} are scripts, {@code styles} the style sheets their
 * components need (optional). They are deployed with the module like any other Classic web
 * resource, so the New UI receives them without a rebuild of its own image.
 *
 * <p>The response lists the active modules that have a valid manifest, in the same dependency order Classic uses
 * to load its global JavaScript (core first), so a module can extend what the modules it depends on define. Each
 * file is returned inline with its code. An invalid manifest, an invalid file name or a missing file is logged and
 * skipped: one broken module never breaks the response.
 *
 * <p>The response carries an ETag built from the deployed files (module version, path, size and modification
 * time of every manifest, script and style sheet), without reading them. A page reload revalidates it and gets a
 * {@code 304} while nothing changed; deploying a changed file (e.g. with {@code smartbuild}) changes the ETag, so
 * the next reload downloads the new code.
 */
public class UiExtensionsService extends MetadataService {

    static final String MANIFEST = "manifest.json";
    static final String WEB_FOLDER = "/web/";
    static final String EXTENSIONS_FOLDER = "/newui/";
    static final String API_VERSION = "apiVersion";
    static final String FILES = "files";
    static final String STYLES = "styles";
    static final String MODULES = "modules";
    static final String JAVA_PACKAGE = "javaPackage";
    static final String VERSION = "version";
    static final String PATH = "path";
    static final String CODE = "code";
    /** Extension API version assumed when a manifest does not declare one. */
    static final int DEFAULT_API_VERSION = 1;

    /** Relative file names only: no parent references, no absolute paths, no backslashes. */
    private static final Pattern SAFE_FILE = Pattern.compile("^(?!.*\\.\\.)[A-Za-z0-9_\\-][A-Za-z0-9_\\-./]*\\.js$");
    /** The same rule for the style sheets a manifest declares ({@code styles}). */
    private static final Pattern SAFE_STYLE = Pattern.compile("^(?!.*\\.\\.)[A-Za-z0-9_\\-][A-Za-z0-9_\\-./]*\\.css$");

    /**
     * A module with a manifest: what is needed to fingerprint it and, if required, to build its response. The
     * manifest is null when it could not be read or parsed: the module is then left out of the response, but its
     * manifest still takes part in the ETag, so fixing it invalidates the cached response.
     */
    static final class ModuleExtensions {
        final Module module;
        final String base;
        final JSONObject manifest;
        final List<String> files;
        final List<String> styles;

        ModuleExtensions(Module module, String base, JSONObject manifest, List<String> files, List<String> styles) {
            this.module = module;
            this.base = base;
            this.manifest = manifest;
            this.files = files;
            this.styles = styles;
        }
    }

    /**
     * Creates the service.
     *
     * @param request  the incoming HTTP request
     * @param response the HTTP response to write to
     */
    public UiExtensionsService(HttpServletRequest request, HttpServletResponse response) {
        super(request, response);
    }

    @Override
    public void process() throws IOException {
        if (!Constants.GET.equals(getRequest().getMethod())) {
            throw new MethodNotAllowedException();
        }
        OBContext.setAdminMode(true);
        try {
            ServletContext context = getRequest().getServletContext();
            List<ModuleExtensions> extensions = collect(context,
                KernelUtils.getInstance().getModulesOrderedByDependency());
            if (answeredNotModified(fingerprint(context, extensions))) {
                return;
            }
            write(buildResponse(context, extensions));
        } catch (JSONException e) {
            throw new InternalServerException(e.getMessage(), e);
        } finally {
            OBContext.restorePreviousMode();
        }
    }

    /**
     * Sets the ETag and cache headers, and answers {@code 304 Not Modified} when the client already has this
     * version.
     *
     * @param fingerprint the description of the deployed files
     * @return true when a 304 was sent, so the body must not be written
     * @throws IOException if the 304 cannot be sent
     */
    private boolean answeredNotModified(String fingerprint) throws IOException {
        String etag = HttpCacheSupport.computeBodyETag(fingerprint);
        if (etag == null) {
            return false;
        }
        HttpServletResponse response = getResponse();
        response.setHeader(Constants.CACHE_CONTROL_HEADER, Constants.CACHE_CONTROL_PRIVATE_NO_CACHE);
        response.setHeader(Constants.ETAG_HEADER, etag);
        if (HttpCacheSupport.matches(getRequest().getHeader(Constants.IF_NONE_MATCH_HEADER), etag)) {
            HttpCacheSupport.sendNotModified(response);
            return true;
        }
        return false;
    }

    /**
     * Reads the manifests of the given modules. Only the (small) manifests are read: the scripts are not.
     *
     * @param context the servlet context the module web folders are deployed in
     * @param modules the modules, in load order
     * @return the active modules that have a manifest, in load order
     */
    List<ModuleExtensions> collect(ServletContext context, List<Module> modules) {
        List<ModuleExtensions> result = new ArrayList<>();
        for (Module module : modules) {
            if (!Boolean.TRUE.equals(module.isActive()) || module.getJavaPackage() == null) {
                continue;
            }
            String base = WEB_FOLDER + module.getJavaPackage() + EXTENSIONS_FOLDER;
            String manifestText = readResource(context, base + MANIFEST, module);
            if (manifestText != null) {
                result.add(toModuleExtensions(module, base, manifestText));
            }
        }
        return result;
    }

    private ModuleExtensions toModuleExtensions(Module module, String base, String manifestText) {
        try {
            JSONObject manifest = new JSONObject(manifestText);
            return new ModuleExtensions(module, base, manifest, declared(module, manifest, FILES, SAFE_FILE),
                declared(module, manifest, STYLES, SAFE_STYLE));
        } catch (JSONException e) {
            logger.warn("Ignoring the New UI extensions of module {}: invalid {} ({})", module.getJavaPackage(),
                MANIFEST, e.getMessage());
            return new ModuleExtensions(module, base, null, Collections.emptyList(), Collections.emptyList());
        }
    }

    /**
     * The file names a manifest declares under a key ({@code files} for scripts, {@code styles} for style sheets),
     * keeping only the safe ones.
     *
     * @param module   the module, for the log
     * @param manifest the parsed manifest
     * @param key      the manifest key
     * @param safeName the rule a valid name matches
     * @return the valid names, in declaration order
     * @throws JSONException if an entry is not a string
     */
    private List<String> declared(Module module, JSONObject manifest, String key, Pattern safeName)
        throws JSONException {
        List<String> files = new ArrayList<>();
        JSONArray declared = manifest.optJSONArray(key);
        for (int i = 0; declared != null && i < declared.length(); i++) {
            String file = declared.getString(i);
            if (safeName.matcher(file).matches()) {
                files.add(file);
            } else {
                logger.warn("Ignoring New UI extension file '{}' of module {}: invalid name", file,
                    module.getJavaPackage());
            }
        }
        return files;
    }

    /**
     * Describes the deployed files without reading the scripts: module, version, and path, size and modification
     * time of each manifest, script and style sheet. Any deployment that changes a file changes this text.
     *
     * @param context    the servlet context the module web folders are deployed in
     * @param extensions the modules that have a manifest
     * @return the fingerprint text
     */
    String fingerprint(ServletContext context, List<ModuleExtensions> extensions) {
        StringBuilder sb = new StringBuilder();
        for (ModuleExtensions ext : extensions) {
            sb.append(ext.module.getJavaPackage()).append('@').append(ext.module.getVersion()).append('|');
            appendFileStamp(sb, context, ext.base + MANIFEST);
            for (String file : ext.files) {
                appendFileStamp(sb, context, ext.base + file);
            }
            for (String style : ext.styles) {
                appendFileStamp(sb, context, ext.base + style);
            }
            sb.append('\n');
        }
        return sb.toString();
    }

    private static void appendFileStamp(StringBuilder sb, ServletContext context, String path) {
        String realPath = context.getRealPath(path);
        File file = realPath == null ? null : new File(realPath);
        sb.append(path).append(':');
        if (file != null && file.isFile()) {
            sb.append(file.length()).append(':').append(file.lastModified());
        } else {
            sb.append('-');
        }
        sb.append(';');
    }

    /**
     * Builds the response with the code of every declared script and style sheet of the modules whose manifest is
     * valid.
     *
     * @param context    the servlet context the module web folders are deployed in
     * @param extensions the modules that have a manifest, in load order
     * @return the response body
     * @throws JSONException if the response cannot be built
     */
    JSONObject buildResponse(ServletContext context, List<ModuleExtensions> extensions) throws JSONException {
        JSONArray result = new JSONArray();
        for (ModuleExtensions ext : extensions) {
            if (ext.manifest != null) {
                result.put(new JSONObject()
                    .put(JAVA_PACKAGE, ext.module.getJavaPackage())
                    .put(VERSION, ext.module.getVersion())
                    .put(API_VERSION, ext.manifest.optInt(API_VERSION, DEFAULT_API_VERSION))
                    .put(FILES, buildFiles(context, ext, ext.files))
                    .put(STYLES, buildFiles(context, ext, ext.styles)));
            }
        }
        return new JSONObject().put(MODULES, result);
    }

    private JSONArray buildFiles(ServletContext context, ModuleExtensions ext, List<String> names)
        throws JSONException {
        JSONArray files = new JSONArray();
        for (String file : names) {
            String code = readResource(context, ext.base + file, ext.module);
            if (code == null) {
                logger.warn("New UI extension file '{}' of module {} not found", file, ext.module.getJavaPackage());
            } else {
                files.put(new JSONObject().put(PATH, file).put(CODE, code));
            }
        }
        return files;
    }

    /**
     * Reads a deployed web resource.
     *
     * @return its text, or null when it does not exist or cannot be read (logged)
     */
    private String readResource(ServletContext context, String path, Module module) {
        try (InputStream in = context.getResourceAsStream(path)) {
            return in == null ? null : IOUtils.toString(in, StandardCharsets.UTF_8);
        } catch (IOException e) {
            logger.warn("Cannot read New UI extension resource {} of module {}: {}", path, module.getJavaPackage(),
                e.getMessage());
            return null;
        }
    }
}
