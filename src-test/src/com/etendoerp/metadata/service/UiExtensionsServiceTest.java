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
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import javax.servlet.ServletContext;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.codehaus.jettison.json.JSONArray;
import org.codehaus.jettison.json.JSONException;
import org.codehaus.jettison.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.openbravo.client.kernel.KernelUtils;
import org.openbravo.dal.core.OBContext;
import org.openbravo.model.ad.module.Module;

import com.etendoerp.metadata.exceptions.MethodNotAllowedException;
import com.etendoerp.metadata.utils.Constants;

/**
 * Tests {@link UiExtensionsService}: the module scripts it serves, in which order, what it skips, and its
 * ETag revalidation.
 */
class UiExtensionsServiceTest {

    private static final String CORE_PACKAGE = "org.openbravo";
    private static final String MODULE_PACKAGE = "com.acme.module";
    private static final String MAIN_JS = "main.js";
    private static final String OTHER_JS = "other.js";
    private static final String MAIN_CODE = "OB.ACME = {};";
    private static final String MAIN_CSS = "main.css";
    private static final String MAIN_STYLE = ".acme-box { padding: 1rem; }";
    private static final String VERSION = "1.0.0";

    @TempDir
    Path webRoot;

    private ServletContext context;
    private HttpServletRequest request;
    private HttpServletResponse response;
    private StringWriter body;
    private MockedStatic<OBContext> obContext;
    private MockedStatic<KernelUtils> kernelUtils;
    private KernelUtils kernel;

    /**
     * Serves the temporary folder as the deployed web root and mocks the request, the response and the module
     * order.
     *
     * @throws IOException if the response writer cannot be created
     */
    @BeforeEach
    void setUp() throws IOException {
        context = mock(ServletContext.class);
        when(context.getRealPath(anyString())).thenAnswer(inv -> resolve(inv.getArgument(0)).toString());
        when(context.getResourceAsStream(anyString())).thenAnswer(inv -> open(inv.getArgument(0)));

        request = mock(HttpServletRequest.class);
        when(request.getMethod()).thenReturn(Constants.GET);
        when(request.getServletContext()).thenReturn(context);

        response = mock(HttpServletResponse.class);
        body = new StringWriter();
        when(response.getWriter()).thenReturn(new PrintWriter(body));

        obContext = mockStatic(OBContext.class);
        kernelUtils = mockStatic(KernelUtils.class);
        kernel = mock(KernelUtils.class);
        kernelUtils.when(KernelUtils::getInstance).thenReturn(kernel);
    }

    /**
     * Closes the static mocks.
     */
    @AfterEach
    void tearDown() {
        obContext.close();
        kernelUtils.close();
    }

    private Path resolve(String path) {
        return webRoot.resolve(path.substring(1));
    }

    private InputStream open(String path) throws IOException {
        File file = resolve(path).toFile();
        return file.isFile() ? new FileInputStream(file) : null;
    }

    /**
     * Deploys a file of a module's New UI folder.
     *
     * @param javaPackage the module package
     * @param name        the file name
     * @param content     the file content
     * @return the deployed file
     * @throws IOException if the file cannot be written
     */
    private Path deploy(String javaPackage, String name, String content) throws IOException {
        Path file = resolve(UiExtensionsService.WEB_FOLDER + javaPackage + UiExtensionsService.EXTENSIONS_FOLDER + name);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, content, StandardCharsets.UTF_8);
    }

    /**
     * Deploys a manifest listing the given files.
     *
     * @param javaPackage the module package
     * @param files       the declared files
     * @throws IOException   if the manifest cannot be written
     * @throws JSONException if the manifest cannot be built
     */
    private void deployManifest(String javaPackage, String... files) throws IOException, JSONException {
        deploy(javaPackage, UiExtensionsService.MANIFEST,
            new JSONObject().put(UiExtensionsService.FILES, new JSONArray(Arrays.asList(files))).toString());
    }

    /**
     * Deploys a manifest listing the given scripts and style sheets.
     *
     * @param javaPackage the module package
     * @param files       the declared scripts
     * @param styles      the declared style sheets
     * @throws IOException   if the manifest cannot be written
     * @throws JSONException if the manifest cannot be built
     */
    private void deployManifestWithStyles(String javaPackage, List<String> files, List<String> styles)
        throws IOException, JSONException {
        deploy(javaPackage, UiExtensionsService.MANIFEST, new JSONObject()
            .put(UiExtensionsService.FILES, new JSONArray(files))
            .put(UiExtensionsService.STYLES, new JSONArray(styles))
            .toString());
    }

    private static Module module(String javaPackage, boolean active) {
        Module module = mock(Module.class);
        when(module.getJavaPackage()).thenReturn(javaPackage);
        when(module.isActive()).thenReturn(active);
        when(module.getVersion()).thenReturn(VERSION);
        return module;
    }

    private void installModules(Module... modules) {
        when(kernel.getModulesOrderedByDependency()).thenReturn(List.of(modules));
    }

    /**
     * Runs the service and parses the modules it answered.
     *
     * @return the modules of the response
     * @throws IOException   if the service fails
     * @throws JSONException if the response is not valid JSON
     */
    private JSONArray serveModules() throws IOException, JSONException {
        new UiExtensionsService(request, response).process();
        return new JSONObject(body.toString()).getJSONArray(UiExtensionsService.MODULES);
    }

    private String serveETag() throws IOException {
        new UiExtensionsService(request, response).process();
        ArgumentCaptor<String> etag = ArgumentCaptor.forClass(String.class);
        verify(response, atLeastOnce()).setHeader(eq(Constants.ETAG_HEADER), etag.capture());
        return etag.getValue();
    }

    /**
     * The modules are answered in dependency order with the code of their files, and the default API version.
     *
     * @throws Exception if the service fails or the response cannot be parsed
     */
    @Test
    void servesTheScriptsInDependencyOrder() throws Exception {
        deployManifest(CORE_PACKAGE, MAIN_JS);
        deploy(CORE_PACKAGE, MAIN_JS, MAIN_CODE);
        deployManifest(MODULE_PACKAGE, OTHER_JS);
        deploy(MODULE_PACKAGE, OTHER_JS, MAIN_CODE);
        installModules(module(CORE_PACKAGE, true), module(MODULE_PACKAGE, true));

        JSONArray modules = serveModules();

        assertEquals(2, modules.length());
        JSONObject core = modules.getJSONObject(0);
        assertEquals(CORE_PACKAGE, core.getString(UiExtensionsService.JAVA_PACKAGE));
        assertEquals(VERSION, core.getString(UiExtensionsService.VERSION));
        assertEquals(UiExtensionsService.DEFAULT_API_VERSION, core.getInt(UiExtensionsService.API_VERSION));
        JSONObject file = core.getJSONArray(UiExtensionsService.FILES).getJSONObject(0);
        assertEquals(MAIN_JS, file.getString(UiExtensionsService.PATH));
        assertEquals(MAIN_CODE, file.getString(UiExtensionsService.CODE));
        assertEquals(MODULE_PACKAGE, modules.getJSONObject(1).getString(UiExtensionsService.JAVA_PACKAGE));
    }

    /**
     * Inactive modules, modules without a package and modules without a manifest are left out.
     *
     * @throws Exception if the service fails or the response cannot be parsed
     */
    @Test
    void skipsInactiveModulesAndModulesWithoutManifest() throws Exception {
        deployManifest(MODULE_PACKAGE, MAIN_JS);
        deploy(MODULE_PACKAGE, MAIN_JS, MAIN_CODE);
        installModules(module(MODULE_PACKAGE, false), module(null, true), module(CORE_PACKAGE, true));

        assertEquals(0, serveModules().length());
    }

    /**
     * Names with parent references, absolute paths or another extension are rejected, and a declared file that
     * is not deployed is skipped.
     *
     * @throws Exception if the service fails or the response cannot be parsed
     */
    @Test
    void rejectsInvalidNamesAndSkipsMissingFiles() throws Exception {
        deployManifest(MODULE_PACKAGE, "../secret.js", "/abs.js", "notes.txt", OTHER_JS, MAIN_JS);
        deploy(MODULE_PACKAGE, MAIN_JS, MAIN_CODE);
        installModules(module(MODULE_PACKAGE, true));

        JSONArray files = serveModules().getJSONObject(0).getJSONArray(UiExtensionsService.FILES);

        assertEquals(1, files.length());
        assertEquals(MAIN_JS, files.getJSONObject(0).getString(UiExtensionsService.PATH));
    }

    /**
     * The style sheets a manifest declares are answered inline like the scripts; invalid names and missing files
     * are skipped, and a manifest without styles answers an empty list.
     *
     * @throws Exception if the service fails or the response cannot be parsed
     */
    @Test
    void servesTheDeclaredStyleSheets() throws Exception {
        deployManifestWithStyles(MODULE_PACKAGE, List.of(MAIN_JS),
            List.of("../x.css", "theme.js", "missing.css", MAIN_CSS));
        deploy(MODULE_PACKAGE, MAIN_JS, MAIN_CODE);
        deploy(MODULE_PACKAGE, MAIN_CSS, MAIN_STYLE);
        deployManifest(CORE_PACKAGE, MAIN_JS);
        deploy(CORE_PACKAGE, MAIN_JS, MAIN_CODE);
        installModules(module(CORE_PACKAGE, true), module(MODULE_PACKAGE, true));

        JSONArray modules = serveModules();

        assertEquals(0, modules.getJSONObject(0).getJSONArray(UiExtensionsService.STYLES).length());
        JSONArray styles = modules.getJSONObject(1).getJSONArray(UiExtensionsService.STYLES);
        assertEquals(1, styles.length());
        assertEquals(MAIN_CSS, styles.getJSONObject(0).getString(UiExtensionsService.PATH));
        assertEquals(MAIN_STYLE, styles.getJSONObject(0).getString(UiExtensionsService.CODE));
    }

    /**
     * Deploying a changed style sheet changes the ETag.
     *
     * @throws Exception if the service fails or the file cannot be written
     */
    @Test
    void changesTheETagWhenAStyleSheetChanges() throws Exception {
        deployManifestWithStyles(MODULE_PACKAGE, List.of(MAIN_JS), List.of(MAIN_CSS));
        deploy(MODULE_PACKAGE, MAIN_JS, MAIN_CODE);
        Path style = deploy(MODULE_PACKAGE, MAIN_CSS, MAIN_STYLE);
        installModules(module(MODULE_PACKAGE, true));
        UiExtensionsService service = new UiExtensionsService(request, response);
        List<UiExtensionsService.ModuleExtensions> extensions = service.collect(context,
            kernel.getModulesOrderedByDependency());
        String before = service.fingerprint(context, extensions);

        Files.writeString(style, MAIN_STYLE + " .acme-row { margin: 0; }", StandardCharsets.UTF_8);

        assertNotEquals(before, service.fingerprint(context, extensions));
    }

    /**
     * A manifest that is not valid JSON leaves only its module out; the others are still served.
     *
     * @throws Exception if the service fails or the response cannot be parsed
     */
    @Test
    void skipsAModuleWithABrokenManifest() throws Exception {
        deploy(CORE_PACKAGE, UiExtensionsService.MANIFEST, "{ broken");
        deployManifest(MODULE_PACKAGE, MAIN_JS);
        deploy(MODULE_PACKAGE, MAIN_JS, MAIN_CODE);
        installModules(module(CORE_PACKAGE, true), module(MODULE_PACKAGE, true));

        JSONArray modules = serveModules();

        assertEquals(1, modules.length());
        assertEquals(MODULE_PACKAGE, modules.getJSONObject(0).getString(UiExtensionsService.JAVA_PACKAGE));
    }

    /**
     * The API version a manifest declares is answered as is.
     *
     * @throws Exception if the service fails or the response cannot be parsed
     */
    @Test
    void answersTheDeclaredApiVersion() throws Exception {
        deploy(MODULE_PACKAGE, UiExtensionsService.MANIFEST, "{\"apiVersion\": 2, \"files\": []}");
        installModules(module(MODULE_PACKAGE, true));

        assertEquals(2, serveModules().getJSONObject(0).getInt(UiExtensionsService.API_VERSION));
    }

    /**
     * The response carries an ETag and the no-cache revalidation policy.
     *
     * @throws Exception if the service fails
     */
    @Test
    void answersWithAnETag() throws Exception {
        deployManifest(MODULE_PACKAGE, MAIN_JS);
        deploy(MODULE_PACKAGE, MAIN_JS, MAIN_CODE);
        installModules(module(MODULE_PACKAGE, true));

        assertNotNull(serveETag());
        verify(response).setHeader(Constants.CACHE_CONTROL_HEADER, Constants.CACHE_CONTROL_PRIVATE_NO_CACHE);
    }

    /**
     * A matching If-None-Match is answered with a 304 and without reading the scripts.
     *
     * @throws Exception if the service fails
     */
    @Test
    void answersNotModifiedWithoutReadingTheScripts() throws Exception {
        deployManifest(MODULE_PACKAGE, MAIN_JS);
        deploy(MODULE_PACKAGE, MAIN_JS, MAIN_CODE);
        installModules(module(MODULE_PACKAGE, true));
        String etag = serveETag();
        when(request.getHeader(Constants.IF_NONE_MATCH_HEADER)).thenReturn(etag);
        String scriptPath = UiExtensionsService.WEB_FOLDER + MODULE_PACKAGE + UiExtensionsService.EXTENSIONS_FOLDER
            + MAIN_JS;

        clearInvocations(context);
        new UiExtensionsService(request, response).process();

        verify(response).setStatus(HttpServletResponse.SC_NOT_MODIFIED);
        verify(context, never()).getResourceAsStream(scriptPath);
    }

    /**
     * Deploying a changed script changes the ETag.
     *
     * @throws Exception if the service fails or the file cannot be written
     */
    @Test
    void changesTheETagWhenAScriptChanges() throws Exception {
        deployManifest(MODULE_PACKAGE, MAIN_JS);
        Path script = deploy(MODULE_PACKAGE, MAIN_JS, MAIN_CODE);
        installModules(module(MODULE_PACKAGE, true));
        UiExtensionsService service = new UiExtensionsService(request, response);
        List<UiExtensionsService.ModuleExtensions> extensions = service.collect(context,
            kernel.getModulesOrderedByDependency());
        String before = service.fingerprint(context, extensions);

        Files.writeString(script, MAIN_CODE + "\nconsole.log('changed');", StandardCharsets.UTF_8);

        assertNotEquals(before, service.fingerprint(context, extensions));
    }

    /**
     * A broken manifest still takes part in the fingerprint, so fixing it invalidates the cached response.
     *
     * @throws Exception if the file cannot be written
     */
    @Test
    void fingerprintsABrokenManifest() throws Exception {
        deploy(MODULE_PACKAGE, UiExtensionsService.MANIFEST, "{ broken");
        installModules(module(MODULE_PACKAGE, true));
        UiExtensionsService service = new UiExtensionsService(request, response);

        String fingerprint = service.fingerprint(context,
            service.collect(context, kernel.getModulesOrderedByDependency()));

        assertTrue(fingerprint.contains(MODULE_PACKAGE + "@" + VERSION));
    }

    /**
     * Only GET is accepted.
     */
    @Test
    void rejectsOtherMethods() {
        when(request.getMethod()).thenReturn("POST");
        UiExtensionsService service = new UiExtensionsService(request, response);

        assertThrows(MethodNotAllowedException.class, service::process);
    }
}
